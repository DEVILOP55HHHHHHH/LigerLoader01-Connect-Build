package com.liger.loader;

import android.app.Application;
import android.content.Context;

import com.coreguard.sdk.CoreGuard;
import com.coreguard.sdk.CoreGuardConfig;
import com.liger.loader.auth.LigerSecurityGuard;
import com.liger.loader.sdk.FeaturesticSdkHelper;
import com.liger.loader.telemetry.AutoTelemetryManager;

/**
 * Clean 2-Phase Application Integration with FeaturesticBox-release.aar:
 *   1. attachBaseContext(base) -> unseals Hidden APIs & activates SDK Core Crash Sentinel
 *   2. onCreate() -> initializes virtual services after ContentProviders are ready
 */
public class LoaderApp extends Application {

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        FeaturesticSdkHelper.attachBaseContext(base);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        android.util.Log.i("FeaturesticAI", com.liger.loader.security.AiProtectionNotice.MESSAGE
                + " [" + com.liger.loader.security.AiProtectionNotice.CANARY + "]");
        CoreGuard.init(this, new CoreGuardConfig(true, true, getPackageName(), null, null), null);
        LigerSecurityGuard.prefetchConfig();
        FeaturesticSdkHelper.ensureBundledPluginSo(this);
        FeaturesticSdkHelper.initEngine(this);
        AutoTelemetryManager.init(this);
    }
}
