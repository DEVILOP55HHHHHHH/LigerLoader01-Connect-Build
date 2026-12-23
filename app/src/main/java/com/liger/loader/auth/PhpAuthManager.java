package com.liger.loader.auth;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import com.liger.loader.AppConfig;
import com.coreguard.sdk.CoreGuard;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.util.concurrent.Executors;

/**
 * Universal & Zoro/Box PHP Panel Authenticator:
 * Sends POST game=PUBG&user_key=<key>&serial=<uuid>
 * Parses JSON responses:
 *   - {"status": true, "data": {"token": "...", "rng": ..., "EXP": "2026-12-31"}}
 *   - {"status": false, "reason": "..."}
 */
public class PhpAuthManager {

    private static final String PREF_NAME = "featurestic_apple_auth";
    private static final String KEY_SAVED_LICENSE = "saved_license_key";
    private static final String KEY_SAVED_EXPIRY = "saved_expiry";
    private static final String KEY_REMEMBER = "remember_key";
    private static final String KEY_FALLBACK_HWID = "fallback_hwid";

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    public interface AuthCallback {
        void onSuccess(String licenseKey, String expiryText, String serverMessage);
        void onError(String errorMessage);
    }

    /**
     * Parse a server expiry value into epoch millis for the live countdown.
     * Handles: epoch seconds/millis, "yyyy-MM-dd HH:mm:ss", "dd-MM-yyyy", "Active".
     * Returns 0 when unparseable (MainActivity then shows "--", never a fake timer).
     */
    public static long parseExpiryToMillis(String raw) {
        if (raw == null) return 0L;
        String s = raw.trim();
        if (s.isEmpty()) return 0L;
        // Numeric: seconds (10 digits) or millis (13 digits)
        try {
            long n = Long.parseLong(s);
            if (n > 1_000_000_000L && n < 10_000_000_000L) return n * 1000L;
            if (n >= 10_000_000_000L && n < 100_000_000_000_000L) return n;
        } catch (NumberFormatException ignored) {}
        // Common date formats
        String[] patterns = {
                "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd", "dd-MM-yyyy HH:mm:ss",
                "dd/MM/yyyy HH:mm:ss", "dd MMM yyyy", "MMM dd, yyyy"
        };
        for (String p : patterns) {
            try {
                Date d = new SimpleDateFormat(p, Locale.US).parse(s);
                if (d != null) return d.getTime();
            } catch (Throwable ignored) {}
        }
        return 0L;
    }

    private static String normalizeUrl(String rawUrl) {
        if (rawUrl == null) return "";
        String u = rawUrl.trim();
        if (u.regionMatches(true, 0, "https://", 0, 8)) {
            u = "https://" + u.substring(8);
        } else if (u.regionMatches(true, 0, "http://", 0, 7)) {
            u = "http://" + u.substring(7);
        } else if (!u.contains("://") && !u.isEmpty()) {
            u = "https://" + u;
        }
        return u;
    }

    /** Native-only response parser — zero key/response logic in dex. Fail closed. */
    private static boolean isSuccess(JSONObject j) {
        return j != null && CoreGuard.nativeIsSuccess(j.toString());
    }

    private static String pick(JSONObject j, String... keys) {
        if (j == null) return "";
        String val = CoreGuard.nativePick(j.toString(), String.join(",", keys));
        return val != null ? val : "";
    }

    public static void verifyKey(final Context context, final String rawKey, final AuthCallback callback) {
        final String key = rawKey != null ? rawKey.trim() : "";
        if (key.isEmpty()) {
            postError(callback, "Please enter a valid license key");
            return;
        }

        String envError = LigerSecurityGuard.inspectEnvironment(context);
        if (envError != null) {
            postError(callback, envError);
            return;
        }

        EXECUTOR.execute(() -> {
            HttpURLConnection conn = null;
            try {
                String serial = getDeviceHwid(context);
                String appSig = LigerSecurityGuard.getAppSignatureSha256(context);
                boolean hasFiles = com.liger.loader.sdk.FeaturesticSdkHelper.hasAllFilesPermission(context);
                boolean hasOverlay = com.liger.loader.sdk.FeaturesticSdkHelper.hasOverlayPermission(context);

                String nonce = UUID.randomUUID().toString().replace("-", "");
                com.liger.loader.security.IntegrityAttestation.Proof proof =
                        com.liger.loader.security.IntegrityAttestation.build(context, nonce, AppConfig.VERSION_LABEL);

                // 1) C++ connect panel validates the key locally (no server required).
                if (!LigerConnectNative.verifyLicenseKey(key, serial)) {
                    postError(callback, "Invalid license key format");
                    return;
                }

                // 2) Best-effort sync with the remote panel when it is reachable;
                //    the local C++ panel result remains authoritative.
                final String[] serverExpiry = {""};
                final String[] serverMsg = {""};
                final String[] serverTicket = {""};
                String panelBase = normalizeUrl(LigerConnectNative.getLoginPanelUrl());
                if (!panelBase.isEmpty()) {
                    while (panelBase.endsWith("/")) {
                        panelBase = panelBase.substring(0, panelBase.length() - 1);
                    }
                    try {
                        String body = "game=PUBG"
                                + "&user_key=" + URLEncoder.encode(key, "UTF-8")
                                + "&serial=" + URLEncoder.encode(serial, "UTF-8")
                                + "&app_sig=" + URLEncoder.encode(appSig, "UTF-8")
                                + "&perm_files=" + (hasFiles ? "1" : "0")
                                + "&perm_overlay=" + (hasOverlay ? "1" : "0")
                                + "&slug=" + URLEncoder.encode(AppConfig.LOADER_WORKSPACE_SLUG, "UTF-8")
                                + "&integrity_nonce=" + URLEncoder.encode(nonce, "UTF-8")
                                + "&dex_sha256=" + URLEncoder.encode(proof.dexSha256, "UTF-8")
                                + "&native_sha256=" + URLEncoder.encode(proof.nativeSha256, "UTF-8")
                                + "&hook_flags=" + URLEncoder.encode(proof.hookFlags, "UTF-8")
                                + "&app_version=" + URLEncoder.encode(proof.version, "UTF-8");

                        String sig = signConnect(LigerConnectNative.getConnectSecret(), key, serial, AppConfig.PHP_GAME_TAG);
                        URL url = new URL(panelBase);
                        conn = (HttpURLConnection) url.openConnection();
                        conn.setRequestMethod("POST");
                        conn.setRequestProperty("x-rdx-sig", sig);
                        conn.setConnectTimeout(3000);
                        conn.setReadTimeout(4000);
                        conn.setDoOutput(true);
                        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                        conn.setRequestProperty("Accept", "application/json");
                        conn.setRequestProperty("X-App-Signature", appSig);
                        conn.setRequestProperty("X-Perm-Files", hasFiles ? "1" : "0");
                        conn.setRequestProperty("X-Perm-Overlay", hasOverlay ? "1" : "0");
                        conn.setRequestProperty("X-Integrity-Nonce", nonce);
                        conn.setRequestProperty("X-Dex-Sha256", proof.dexSha256);
                        conn.setRequestProperty("X-Native-Sha256", proof.nativeSha256);
                        conn.setRequestProperty("X-Hook-Flags", proof.hookFlags);
                        conn.setRequestProperty("X-App-Version", proof.version);
                        try (OutputStream os = conn.getOutputStream()) {
                            os.write(body.getBytes(StandardCharsets.UTF_8));
                        }
                        int code = conn.getResponseCode();
                        InputStream is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
                        StringBuilder sb = new StringBuilder();
                        if (is != null) {
                            try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                                String line;
                                while ((line = br.readLine()) != null) sb.append(line);
                            }
                        }
                        JSONObject json = new JSONObject(sb.toString());
                        if (isSuccess(json)) {
                            serverExpiry[0] = pick(json, "exp", "EXP", "expiry", "expired_date", "exdate");
                            serverMsg[0] = pick(json, "message", "msg", "modname", "status_text");
                            serverTicket[0] = pick(json, "stream_ticket", "ticket", "real", "token");
                            JSONObject data = json.optJSONObject("data");
                            if (data != null) {
                                String anogsTargetPkg = data.optString("anogs_target_package", "com.pubg.imobile").trim();
                                String anogsBuildId = data.optString("anogs_build_id", "").trim();
                                String anogsOffsets = data.optString("anogs_ret_offsets", "").trim();
                                com.featurestic.box.FeaturesticBoxCore.get().setAnogsRetOffsets(anogsTargetPkg, anogsBuildId, anogsOffsets);
                            }
                        }
                    } catch (Throwable ignored) {
                        // Remote panel offline — C++ connect panel handles the session.
                    } finally {
                        if (conn != null) conn.disconnect();
                        conn = null;
                    }
                }

                final String expiry = serverExpiry[0].isEmpty() ? "Active (C++ Connect Panel)" : serverExpiry[0];
                final String msg = serverMsg[0].isEmpty() ? "Authenticated" : serverMsg[0];
                final String streamTicket = serverTicket[0];

                saveSession(context, key, expiry, streamTicket, true);
                syncLicenseFileForPlugin(key);
                LigerSecurityGuard.setSessionAuthenticated(true);

                // Activate the Virtual Container SDK with the GitHub .so payload URL.
                try {
                    LigerSecurityGuard.activateSdkEngine(context, key, streamTicket, null);
                } catch (Throwable ignored) {
                }

                MAIN_HANDLER.post(() -> callback.onSuccess(key, expiry, msg));
            } catch (Throwable t) {
                postError(callback, "Connect panel verification failed: " + (t.getMessage() != null ? t.getMessage() : "Error"));
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    /** HMAC-SHA256 connect signature; secret is fetched from Shield at runtime. */
    private static String signConnect(String secret, String userKey, String serial, String game) {
        if (secret == null || secret.trim().isEmpty()) return "";
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((userKey + ":" + serial + ":" + game).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    private static void postError(final AuthCallback callback, final String msg) {
        MAIN_HANDLER.post(new Runnable() {
            @Override
            public void run() {
                callback.onError(msg);
            }
        });
    }

    /**
     * Computes the exact UUID serial expected by Zoro / Box PHP Panels (Login.h):
     * UUID.nameUUIDFromBytes((userKey + androidId + Build.MODEL + Build.BRAND).getBytes())
     */
    public static String computePanelSerialUuid(Context context, String userKey) {
        try {
            String androidId = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ANDROID_ID);
            if (androidId == null) androidId = "";
            String seed = (userKey != null ? userKey : "") + androidId + Build.MODEL + Build.BRAND;
            return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8)).toString();
        } catch (Throwable t) {
            return getDeviceHwid(context);
        }
    }

    public static String getDeviceHwid(Context context) {
        try {
            String androidId = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ANDROID_ID);
            if (androidId == null) androidId = "";
            String seed = androidId + Build.MODEL + Build.BRAND;
            return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8)).toString().toUpperCase();
        } catch (Throwable t) {
            SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            String id = sp.getString(KEY_FALLBACK_HWID, null);
            if (id == null) {
                id = UUID.randomUUID().toString().toUpperCase();
                sp.edit().putString(KEY_FALLBACK_HWID, id).apply();
            }
            return id;
        }
    }

    public static void saveSession(Context context, String key, String expiry, boolean remember) {
        saveSession(context, key, expiry, "", remember);
    }

    public static void saveSession(Context context, String key, String expiry, String streamTicket, boolean remember) {
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        sp.edit()
                .putString(KEY_SAVED_LICENSE, key)
                .putString(KEY_SAVED_EXPIRY, expiry)
                .putString("saved_stream_ticket", streamTicket != null ? streamTicket : "")
                .putBoolean(KEY_REMEMBER, remember)
                .apply();
        syncLicenseFileForPlugin(key);
    }

    public static String getSavedStreamTicket(Context context) {
        if (context == null) return "";
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return sp.getString("saved_stream_ticket", "");
    }

    public static void syncLicenseFileForPlugin(String key) {
        if (key == null || key.trim().isEmpty()) return;
        String cleanKey = key.trim();
        String[] pkgs = new String[]{
                AppConfig.PKG_BGMI,
                AppConfig.PKG_GLOBAL,
                AppConfig.PKG_KR,
                AppConfig.PKG_VN,
                AppConfig.PKG_TW
        };
        String[] bases = new String[]{
                "/storage/emulated/0/SdCard/Android/obb",
                "/storage/emulated/0/Android/obb"
        };
        for (String base : bases) {
            for (String pkg : pkgs) {
                try {
                    java.io.File dir = new java.io.File(base, pkg);
                    if (!dir.exists()) dir.mkdirs();
                    if (dir.isDirectory()) {
                        String[] licNames = new String[]{"key.lic", "teamdark.lic", "license.lic", "user.lic"};
                        for (String licName : licNames) {
                            java.io.File lic = new java.io.File(dir, licName);
                            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(lic)) {
                                fos.write(cleanKey.getBytes(StandardCharsets.UTF_8));
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        }
    }

    public static String getSavedKey(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return sp.getString(KEY_SAVED_LICENSE, "");
    }

    public static String getSavedExpiry(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return sp.getString(KEY_SAVED_EXPIRY, "Active Session");
    }

    public static void clearSession(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        sp.edit().remove(KEY_SAVED_LICENSE).remove(KEY_SAVED_EXPIRY).apply();
    }
}
