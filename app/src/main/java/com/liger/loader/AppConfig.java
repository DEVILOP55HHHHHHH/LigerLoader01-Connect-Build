package com.liger.loader;

/**
 * ============================================================================
 * Liger Loader — LOADER V2 CONFIGURATION & BRANDING
 * ============================================================================
 */
public final class AppConfig {

    private AppConfig() {}

    // ------------------------------------------------------------------------
    // 1. BRANDING & UI TEXT (Matches Screenshot 1 & 2)
    // ------------------------------------------------------------------------
    public static final String BRAND_NAME          = "Liger Loader";
    public static final String BRAND_TAGLINE       = "POWERFUL FAST SECURE";
    public static final String LOGIN_SUBTITLE      = "Welcome back! Please authenticate to continue.";
    public static final String COPYRIGHT_LABEL     = "Copyright @2026 - Liger Loader";
    public static final String VERSION_LABEL       = "Loader (v" + BuildConfig.VERSION_NAME + ")";
    public static final int VERSION_CODE           = BuildConfig.VERSION_CODE;
    public static final String INSTALLED_LABEL     = "Installed: " + BuildConfig.VERSION_NAME;

    // Game Info
    public static final String TARGET_GAME_NAME    = "Battlegrounds India";
    public static final String TARGET_PACKAGE_NAME = "com.pubg.imobile";
    public static final String SUPPORTED_VERSION   = "4.7.0";

    public static final String PKG_BGMI   = "com.pubg.imobile";
    public static final String PKG_GLOBAL = "com.tencent.ig";
    public static final String PKG_KR     = "com.pubg.krmobile";
    public static final String PKG_VN     = "com.vng.pubgmobile";
    public static final String PKG_TW     = "com.rekoo.pubgm";

    // ------------------------------------------------------------------------
    // 2. BACKEND & PANEL AUTHENTICATION SETTINGS (C++ /connect panel)
    // ------------------------------------------------------------------------
    public static final String CONNECT_PANEL_URL   = com.liger.loader.auth.LigerConnectNative.getConnectPanelUrl();
    public static final String LOGIN_PANEL_URL     = com.liger.loader.auth.LigerConnectNative.getLoginPanelUrl();
    public static final String PHP_PANEL_URL       = com.liger.loader.auth.LigerSecurityGuard.getShieldLogsUrl();
    public static final String PHP_UPDATE_URL      = com.liger.loader.auth.LigerSecurityGuard.getShieldConfigUrl();
    public static final String LOADER_WORKSPACE_SLUG = "liger-loader";
    public static final String PHP_GAME_TAG        = "PUBG";

    // Set to true so LoginActivity shows up and accepts keys from the buyer panel
    public static final boolean ENABLE_PANEL_AUTH  = true;

    public static final boolean ALLOW_DEMO_FALLBACK_WHEN_UNCONFIGURED = false;

    // ------------------------------------------------------------------------
    // 3. VIRTUAL CONTAINER ENGINE SETTINGS
    // ------------------------------------------------------------------------
    public static final boolean ENABLE_AUTO_120_FPS   = true;
    public static final boolean ENABLE_HIDE_ROOT      = true;
    public static final boolean ENABLE_HIDE_XPOSED    = true;
    public static final boolean ENABLE_LOW_LATENCY    = true;

    public static final String PLUGIN_SO_URL_OR_PATH = com.liger.loader.auth.LigerConnectNative.getModSoUrl();
    public static final String MOD_SO_URL            = com.liger.loader.auth.LigerConnectNative.getModSoUrl();
    public static final String MOD_SO_SHA256         = com.liger.loader.auth.LigerConnectNative.getModSoSha256();
    public static final String OFFSET_SO_URL         = "";

    // Support Telegram Link
    public static final String TELEGRAM_CHANNEL_URL  = com.liger.loader.auth.LigerSecurityGuard.getOwnerTelegramUrl();
}
