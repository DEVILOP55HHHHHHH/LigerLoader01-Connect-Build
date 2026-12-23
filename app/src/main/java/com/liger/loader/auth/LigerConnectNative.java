package com.liger.loader.auth;

/**
 * JNI bridge to the native C++ connect panel & runtime configuration
 * (libligerconnect.so). The /connect panel and its endpoints live in C++
 * source instead of depending on a remote server.
 */
public final class LigerConnectNative {

    static {
        System.loadLibrary("ligerconnect");
    }

    private LigerConnectNative() {}

    public static native String getConnectPanelUrl();

    public static native String getLoginPanelUrl();

    public static native String getModSoUrl();

    public static native String getModSoSha256();

    public static native String getSdkKey();

    public static native String getConnectSecret();

    public static native String getEmbeddedConnectPanelHtml();

    public static native String getConnectConfigJson();

    public static native boolean verifyLicenseKey(String key, String serial);
}
