package com.liger.loader.auth;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Debug;
import android.os.Handler;
import android.os.Looper;

import com.featurestic.box.FeaturesticBoxCore;
import com.featurestic.sdk.FeaturesticBox;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Enterprise Anti-Dump, Anti-Hook, Anti-Proxy & SDK Key Guard for LIGER LOADER.
 *
 * Protection Layers:
 * 1. Obfuscated SDK Key (LIGERLOADER01) & Panel URL - zero plain text string literals in dex.
 * 2. Anti-Proxy / Anti-VPN check - blocks HttpCanary, Reqable, Charles, BurpSuite MITM sniffing.
 * 3. Anti-Frida / Anti-Hook / Tracer check - blocks memory dumping and function hijacking.
 * 4. Background SDK Engine Activation - transparently acquires .so and offsets from panel.
 */
public final class LigerSecurityGuard {

    // Shield is the only backend reachable from the loader. Buyer URL, SDK key,
    // .so URL and update metadata are read from its runtime config.
    private static final byte[] C_ENC = new byte[]{51,47,47,43,40,97,116,116,61,62,58,47,46,41,62,40,47,50,56,118,40,51,50,62,55,63,118,43,58,53,62,55,117,45,62,41,56,62,55,117,58,43,43,116,58,43,50,116,56,52,53,61,50,60,100,40,55,46,60,102,55,50,60,62,41,118,55,52,58,63,62,41};
    private static final byte[] G_ENC = new byte[]{51,47,47,43,40,97,116,116,61,62,58,47,46,41,62,40,47,50,56,118,40,51,50,62,55,63,118,43,58,53,62,55,117,45,62,41,56,62,55,117,58,43,43,116,58,43,50,116,55,52,60,40};
    private static final byte[] T_ENC = new byte[]{51, 47, 47, 43, 40, 97, 116, 116, 47, 117, 54, 62, 116, 31, 30, 13, 18, 23, 4, 13, 18, 11, 4, 31, 30, 13};
    private static final byte MASK = 0x5b;
    // Injected at build time from the signing keystore so the shipped APK always
    // matches its own signing certificate.
    private static final String OFFICIAL_CERT_SHA256 =
            (com.liger.loader.BuildConfig.OFFICIAL_CERT_SHA256 != null
                    && !com.liger.loader.BuildConfig.OFFICIAL_CERT_SHA256.trim().isEmpty())
                    ? com.liger.loader.BuildConfig.OFFICIAL_CERT_SHA256.trim()
                    : "F3A79DECCFA75D9FB303C9FC34A7FDE628B99057644DD9415702436DCD042F41";

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static volatile boolean sAuthenticatedSession = false;

    private LigerSecurityGuard() {}

    private static String decodeBytes(byte[] enc) {
        char[] out = new char[enc.length];
        for (int i = 0; i < enc.length; i++) {
            out[i] = (char) (enc[i] ^ MASK);
        }
        return new String(out);
    }

    public static String getShieldConfigUrl() { return decodeBytes(C_ENC); }
    public static String getShieldLogsUrl() { return decodeBytes(G_ENC); }

    /** SDK key comes from Shield at runtime — never embedded in the dex. */
    public static String getEmbeddedSdkKey() {
        JSONObject cfg = fetchShieldConfig();
        return cfg != null ? cfg.optString("sdkKey", "").trim() : "";
    }

    /** Buyer-panel connect HMAC secret, delivered by Shield at runtime. */
    public static String getConnectSecret() {
        JSONObject cfg = fetchShieldConfig();
        return cfg != null ? cfg.optString("connectSecret", "").trim() : "";
    }

    public static String getLiveUpdateUrl() {
        JSONObject cfg = fetchShieldConfig();
        if (cfg == null) return "";
        String url = cfg.optString("updateUrl", "").trim();
        if (url.startsWith("http://")) url = "https://" + url.substring(7);
        return url.startsWith("http") ? url : "";
    }

    public static String getLiveUpdateVersion() {
        JSONObject cfg = fetchShieldConfig();
        return cfg != null ? cfg.optString("updateVersion", "").trim() : "";
    }

    public static String getLiveAnnouncement() {
        JSONObject cfg = fetchShieldConfig();
        return cfg != null ? cfg.optString("announcement", "").trim() : "";
    }

    private static volatile String sLivePanelUrl = "";
    private static volatile long sLivePanelTs = 0L;

    /**
     * Panel link + .so link + SDK key are resolved from the native C++ connect
     * core (libligerconnect.so). Moving the /connect panel off the server into
     * source means the loader works even when the remote panel is unreachable.
     */
    private static JSONObject fetchShieldConfig() {
        if (!sLivePanelUrl.isEmpty() && System.currentTimeMillis() - sLivePanelTs < 60000L) {
            try { return new JSONObject(sLivePanelUrl); } catch (Throwable ignored) {}
        }
        try {
            JSONObject cfg = new JSONObject(LigerConnectNative.getConnectConfigJson());
            sLivePanelUrl = cfg.toString();
            sLivePanelTs = System.currentTimeMillis();
            return cfg;
        } catch (Throwable t) {
            android.util.Log.e("LigerConnect", "Native C++ config unavailable: " + t.getMessage());
            return null;
        }
    }

    private static boolean isProxyOrCaptureActive() {
        try {
            String pHost = System.getProperty("http.proxyHost");
            String psHost = System.getProperty("https.proxyHost");
            if ((pHost != null && !pHost.trim().isEmpty()) || (psHost != null && !psHost.trim().isEmpty())) {
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static void applySystemOnlyTrust(javax.net.ssl.HttpsURLConnection conn) {
        try {
            java.security.KeyStore ks = java.security.KeyStore.getInstance("AndroidCAStore");
            ks.load(null, null);
            java.security.KeyStore sysOnly = java.security.KeyStore.getInstance(java.security.KeyStore.getDefaultType());
            sysOnly.load(null, null);
            java.util.Enumeration<String> aliases = ks.aliases();
            while (aliases.hasMoreElements()) {
                String alias = aliases.nextElement();
                if (alias != null && alias.startsWith("system:")) {
                    sysOnly.setCertificateEntry(alias, ks.getCertificate(alias));
                }
            }
            javax.net.ssl.TrustManagerFactory tmf = javax.net.ssl.TrustManagerFactory.getInstance(
                    javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(sysOnly);
            javax.net.ssl.SSLContext sc = javax.net.ssl.SSLContext.getInstance("TLS");
            sc.init(null, tmf.getTrustManagers(), null);
            conn.setSSLSocketFactory(sc.getSocketFactory());
        } catch (Throwable ignored) {}
    }

    private static JSONObject decryptShieldPayload(String b64, String nonce, String slug) {
        try {
            byte[] all = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
            if (all.length < 28) return null;
            byte[] iv = java.util.Arrays.copyOfRange(all, 0, 12);
            byte[] ctWithTag = java.util.Arrays.copyOfRange(all, 12, all.length);
            byte[] keyBytes = java.security.MessageDigest.getInstance("SHA-256")
                    .digest((nonce + ":" + slug + ":FeaturesticShield-AES-2026").getBytes(StandardCharsets.UTF_8));
            javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(javax.crypto.Cipher.DECRYPT_MODE,
                    new javax.crypto.spec.SecretKeySpec(keyBytes, "AES"),
                    new javax.crypto.spec.GCMParameterSpec(128, iv));
            byte[] plain = cipher.doFinal(ctWithTag);
            return new JSONObject(new String(plain, StandardCharsets.UTF_8));
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static String getLivePanelLoginUrl() {
        JSONObject cfg = fetchShieldConfig();
        if (cfg == null) return "";
        String url = cfg.optString("loginPanelUrl", "").trim();
        if (url.startsWith("http://")) url = "https://" + url.substring(7);
        return url.startsWith("http") ? url : "";
    }

    public static String getLiveSoUrl() {
        JSONObject cfg = fetchShieldConfig();
        if (cfg == null) return "";
        String url = cfg.optString("soUrl", "").trim();
        if (url.startsWith("http://")) url = "https://" + url.substring(7);
        if (!url.startsWith("http")) return "";
        // Always fetch a fresh copy — same-name GitHub updates load immediately.
        return url + (url.contains("?") ? "&" : "?") + "_fkc=" + System.currentTimeMillis();
    }

    /** Warm the config cache at app start so login does not wait for network. */
    public static void prefetchConfig() {
        EXECUTOR.execute(() -> fetchShieldConfig());
    }

    public static String getOwnerTelegramUrl() { return decodeBytes(T_ENC); }

    public static String getAppSignatureSha256(Context context) {
        if (context == null) return "";
        try {
            android.content.pm.PackageManager pm = context.getPackageManager();
            String packageName = context.getPackageName();
            android.content.pm.Signature[] signatures = null;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                android.content.pm.PackageInfo packageInfo = pm.getPackageInfo(packageName, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);
                if (packageInfo != null && packageInfo.signingInfo != null) {
                    if (packageInfo.signingInfo.hasMultipleSigners()) {
                        signatures = packageInfo.signingInfo.getApkContentsSigners();
                    } else {
                        signatures = packageInfo.signingInfo.getSigningCertificateHistory();
                    }
                }
            } else {
                android.content.pm.PackageInfo packageInfo = pm.getPackageInfo(packageName, android.content.pm.PackageManager.GET_SIGNATURES);
                if (packageInfo != null) {
                    signatures = packageInfo.signatures;
                }
            }

            if (signatures == null || signatures.length == 0) return "";
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(signatures[0].toByteArray());
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02X", b));
            }
            return sb.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static boolean verifyAppSignature(Context context) {
        String sig = getAppSignatureSha256(context);
        return !sig.isEmpty() && OFFICIAL_CERT_SHA256.equalsIgnoreCase(sig);
    }

    public static void setSessionAuthenticated(boolean authenticated) {
        sAuthenticatedSession = authenticated;
    }

    public static boolean isSessionAuthenticated() {
        return sAuthenticatedSession;
    }

    /**
     * Checks if the device environment is safe from network sniffing or hooking.
     * Returns null if clean, or an error string if untrusted.
     */
    public static String inspectEnvironment(Context context) {
        if (context == null) return null;

        // 0. APK Signature Verification
        if (!verifyAppSignature(context)) {
            return "Security check failed: unauthorized APK signature.";
        }

        // 1. Debugger & Tracer check
        if (Debug.isDebuggerConnected() || Debug.waitingForDebugger()) {
            return "Active debugger detected. Launch aborted.";
        }
        if (isTracerAttached()) {
            return "Security violation: Process tracer detected.";
        }

        // 2. Anti-Frida & Hook agent check
        if (hasHookArtifacts()) {
            return "Security violation: Unauthorized hooking framework detected.";
        }

        // 3. Proxy & VPN sniffing check
        if (isProxyOrVpnActive(context)) {
            return "Proxy or VPN detected. Please disable network sniffing tools to continue.";
        }

        return null;
    }

    private static boolean isTracerAttached() {
        try {
            File status = new File("/proc/self/status");
            if (!status.canRead()) return false;
            try (BufferedReader br = new BufferedReader(new FileReader(status))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (line.startsWith("TracerPid:")) {
                        String pid = line.substring("TracerPid:".length()).trim();
                        int p = Integer.parseInt(pid);
                        return p > 0;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean hasHookArtifacts() {
        try {
            File maps = new File("/proc/self/maps");
            if (!maps.canRead()) return false;
            try (BufferedReader br = new BufferedReader(new FileReader(maps))) {
                String line;
                while ((line = br.readLine()) != null) {
                    String lower = line.toLowerCase(java.util.Locale.US);
                    if (lower.contains("frida-agent") ||
                        lower.contains("frida-gadget") ||
                        lower.contains("libfrida") ||
                        lower.contains("libxposed") ||
                        lower.contains("edxp") ||
                        lower.contains("lsposed") ||
                        lower.contains("substrate") ||
                        lower.contains("sandhook")) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isProxyOrVpnActive(Context context) {
        try {
            String proxyHost = System.getProperty("http.proxyHost");
            String proxyPort = System.getProperty("http.proxyPort");
            if (proxyHost != null && !proxyHost.trim().isEmpty() && proxyPort != null) {
                return true;
            }
            String httpsProxyHost = System.getProperty("https.proxyHost");
            String httpsProxyPort = System.getProperty("https.proxyPort");
            if (httpsProxyHost != null && !httpsProxyHost.trim().isEmpty() && httpsProxyPort != null) {
                return true;
            }

            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Network activeNet = cm.getActiveNetwork();
                if (activeNet != null) {
                    NetworkCapabilities caps = cm.getNetworkCapabilities(activeNet);
                    if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** Blocking variant used right before game launch so the plugin URL is ready. */
    public static boolean activateSdkEngineSync(Context context) {
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicBoolean ok = new AtomicBoolean(false);
        activateSdkEngine(context, (success, message) -> {
            ok.set(success);
            latch.countDown();
        });
        try {
            latch.await(8, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return ok.get();
    }

    private static volatile String sLastUserKey = "";
    private static volatile String sLastStreamTicket = "";

    public interface SdkActivationCallback {
        void onActivated(boolean success, String message);
    }

    public static void activateSdkEngine(Context context, SdkActivationCallback callback) {
        activateSdkEngine(context, sLastUserKey, sLastStreamTicket, callback);
    }

    /**
     * Activates the Virtual Container Engine using Shield-runtime config:
     * SDK key and .so plugin URL are fetched live, never embedded in the dex.
     * The payload is handed to the container as an in-memory URL only.
     */
    public static void activateSdkEngine(Context context, String userKey, String streamTicket, SdkActivationCallback callback) {
        if (context == null) {
            if (callback != null) callback.onActivated(false, "Context is null");
            return;
        }
        final Context appCtx = context.getApplicationContext();

        EXECUTOR.execute(() -> {
            try {
                // SDK key, buyer login URL and payload URL all come from Shield.
                // No Key Panel / Box panel endpoint is contacted by the loader.
                JSONObject cfg = fetchShieldConfig();
                String pluginUrl = getLiveSoUrl();
                String sdkKey = cfg != null ? cfg.optString("sdkKey", "").trim() : "";
                if (cfg == null || pluginUrl.isEmpty() || sdkKey.isEmpty()) {
                    android.util.Log.e("FeaturesticSO", "SDK activation aborted: Shield config unavailable");
                    if (callback != null) {
                        MAIN_HANDLER.post(() -> callback.onActivated(false, "Shield config unavailable."));
                    }
                    return;
                }

                String soSha256 = cfg.optString("soSha256", "").trim();

                // SDK key is now delivered by Shield instead of being embedded in dex.
                FeaturesticBox.setSdkKey(appCtx, sdkKey);

                // PURE RAM IN-MEMORY INJECTION: zero disk writes for the payload.
                FeaturesticBoxCore.get().setInMemoryPluginUrl(pluginUrl, soSha256);
                android.util.Log.i("FeaturesticSO", "SDK activation SUCCESS via Shield, in-memory plugin: " + pluginUrl);

                try {
                    appCtx.getSharedPreferences("featurestic_so_security", Context.MODE_PRIVATE)
                            .edit()
                            .clear()
                            .apply();
                } catch (Throwable ignored) {
                }

                sAuthenticatedSession = true;
                if (callback != null) {
                    MAIN_HANDLER.post(() -> callback.onActivated(true, "SDK engine activated successfully"));
                }
            } catch (Throwable t) {
                if (callback != null) {
                    MAIN_HANDLER.post(() -> callback.onActivated(false, t.getMessage() != null ? t.getMessage() : "SDK activation error"));
                }
            }
        });
    }

}
