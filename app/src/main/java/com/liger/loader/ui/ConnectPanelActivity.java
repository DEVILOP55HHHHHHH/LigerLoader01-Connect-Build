package com.liger.loader.ui;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.appcompat.app.AppCompatActivity;

import com.liger.loader.auth.LigerConnectNative;

/**
 * Client-side /connect access panel.
 *
 * The exact Dynamic D-Core connect screen that used to be served from
 * https://ligerloader.dynamicflash.xyz/connect is now embedded in native C++
 * (libligerconnect.so) and rendered locally, with zero server dependency.
 */
public class ConnectPanelActivity extends AppCompatActivity {

    public static final class Bridge {
        private final ConnectPanelActivity activity;

        Bridge(ConnectPanelActivity activity) {
            this.activity = activity;
        }

        @JavascriptInterface
        public void onGetStarted() {
            activity.runOnUiThread(() -> activity.openLogin());
        }

        @JavascriptInterface
        public String getModSoUrl() {
            return LigerConnectNative.getModSoUrl();
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.parseColor("#050D1A"));
        getWindow().setNavigationBarColor(Color.parseColor("#050D1A"));

        WebView web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#050D1A"));
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);

        web.addJavascriptInterface(new Bridge(this), "LigerConnect");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, android.net.Uri uri) {
                String url = uri.toString();
                if (url.startsWith("https://ligerloader.dynamicflash.xyz/login")) {
                    openLogin();
                    return true;
                }
                return false;
            }
        });

        String html;
        try {
            html = LigerConnectNative.getEmbeddedConnectPanelHtml();
        } catch (Throwable t) {
            html = readAssetFallback();
        }
        web.loadDataWithBaseURL("https://ligerloader.dynamicflash.xyz/", html,
                "text/html", "UTF-8", null);
        setContentView(web);
    }

    private String readAssetFallback() {
        try (java.io.InputStream is = getAssets().open("connect_panel.html")) {
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            return "<html><body style='background:#050d1a;color:#fff'>Connect panel unavailable</body></html>";
        }
    }

    private void openLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        startActivity(intent);
        finish();
    }

    @Override
    public void onBackPressed() {
        super.onBackPressed();
        finishAffinity();
    }
}
