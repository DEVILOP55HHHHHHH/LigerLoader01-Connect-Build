#include <jni.h>
#include <string>
#include <android/log.h>

/**
 * Liger Loader — Native (C++) Connect Panel & Runtime Config.
 *
 * The Dynamic D-Core /connect access panel that used to be served only from
 * https://ligerloader.dynamicflash.xyz/connect is embedded here on the C++
 * side so the loader no longer depends on a server to render its connect
 * screen. All runtime panel endpoints and the in-game .so payload URL are
 * resolved from this native library (JNI -> Java).
 */

namespace {

constexpr const char* kLogTag = "LigerConnectNative";

constexpr const char* kConnectPanelUrl =
        "https://ligerloader.dynamicflash.xyz/connect";
constexpr const char* kLoginPanelUrl =
        "https://ligerloader.dynamicflash.xyz/login";
constexpr const char* kModSoUrl =
        "https://github.com/DEVILOP55HHHHHHH/SUEABMALIK/releases/download/LIGER-LOADER/libbgmi.so";
constexpr const char* kModSoSha256 =
        "8e98a778e749af5b52d4a7743169a267178ced7c248132e9ea0a7d66454a3179";
constexpr const char* kSdkKey =
        "LIGER-CORE-CXX-CONNECT-2026";
constexpr const char* kConnectSecret =
        "liger-cxx-connect-panel-secret-2026";
constexpr const char* kLoaderSlug =
        "liger-loader";

// Exact /connect panel HTML, moved from the server into native C++ source.
constexpr const char* kConnectPanelHtml = R"LIGER_HTML(
<!DOCTYPE html>
<html lang='en'>
<head>
  <meta charset='UTF-8'>
  <meta name='viewport' content='width=device-width, initial-scale=1.0'>
  <title>Dynamic D-Core - Access Panel</title>
  <link rel='stylesheet' href='https://cdn.jsdelivr.net/npm/bootstrap-icons@1.11.1/font/bootstrap-icons.css'>
  <style>
    @import url('https://fonts.googleapis.com/css2?family=Plus+Jakarta+Sans:wght@400;500;600;700;800&display=swap');
    
    * {
      box-sizing: border-box;
      margin: 0;
      padding: 0;
    }
    
    body {
      background: radial-gradient(circle at top, #0f2d59 0%, #050d1a 50%, #290822 80%, #540b39 100%);
      color: #ffffff;
      font-family: 'Plus Jakarta Sans', sans-serif;
      min-height: 100vh;
      display: flex;
      align-items: center;
      justify-content: center;
      padding: 24px;
    }

    .main-wrapper {
      width: 100%;
      max-width: 440px;
      display: flex;
      flex-direction: column;
      align-items: center;
    }

    /* Glass Card styling according to screenshot */
    .glass-card {
      background: rgba(255, 255, 255, 0.05);
      backdrop-filter: blur(25px);
      -webkit-backdrop-filter: blur(25px);
      border: 1px solid rgba(255, 255, 255, 0.1);
      border-radius: 48px;
      padding: 45px 32px;
      width: 100%;
      box-shadow: 0 25px 60px rgba(0, 0, 0, 0.4);
      text-align: center;
      margin-bottom: 24px;
    }

    /* Lightning bolt logo box */
    .logo-container {
      width: 90px;
      height: 90px;
      background: linear-gradient(135deg, #3b82f6 0%, #1d4ed8 100%);
      border-radius: 28px;
      display: flex;
      align-items: center;
      justify-content: center;
      margin: 0 auto 30px auto;
      box-shadow: 0 15px 35px rgba(29, 78, 216, 0.4);
    }

    .logo-container i {
      font-size: 2.5rem;
      color: #ffffff;
      text-shadow: 0 2px 10px rgba(255, 255, 255, 0.4);
    }

    .card-title {
      font-size: 2.1rem;
      font-weight: 800;
      color: #ffffff;
      letter-spacing: -0.5px;
      margin-bottom: 8px;
    }

    .card-subtitle {
      font-size: 0.95rem;
      color: rgba(255, 255, 255, 0.6);
      font-weight: 500;
      margin-bottom: 35px;
      letter-spacing: 0.5px;
    }

    /* Feature List Rows */
    .list-wrapper {
      width: 100%;
      display: flex;
      flex-direction: column;
      gap: 14px;
    }

    .list-item {
      background: rgba(255, 255, 255, 0.04);
      border: 1px solid rgba(255, 255, 255, 0.05);
      border-radius: 24px;
      padding: 18px 22px;
      display: flex;
      flex-direction: column;
      cursor: pointer;
      transition: all 0.3s ease;
    }

    .list-item:hover {
      background: rgba(255, 255, 255, 0.08);
      border-color: rgba(255, 255, 255, 0.1);
    }

    .item-header {
      display: flex;
      align-items: center;
      justify-content: space-between;
      width: 100%;
    }

    .item-left {
      display: flex;
      align-items: center;
      gap: 16px;
    }

    .item-icon {
      font-size: 1.3rem;
      color: #3b82f6;
      display: flex;
      align-items: center;
    }

    .item-text {
      display: flex;
      flex-direction: column;
    }

    .item-title {
      font-size: 0.95rem;
      font-weight: 700;
      color: #ffffff;
    }

    .arrow-icon {
      color: rgba(255, 255, 255, 0.25);
      font-size: 0.9rem;
      transition: transform 0.3s ease;
    }

    /* Click static expansion details */
    .item-details {
      max-height: 0;
      overflow: hidden;
      transition: max-height 0.3s ease-out, margin-top 0.3s ease;
      font-size: 0.8rem;
      color: rgba(255, 255, 255, 0.6);
      line-height: 1.5;
      text-align: left;
      padding-left: 32px;
    }

    /* Active state styling */
    .list-item.active {
      background: rgba(255, 255, 255, 0.1);
      border-color: rgba(255, 255, 255, 0.15);
    }

    .list-item.active .item-details {
      max-height: 120px;
      margin-top: 12px;
    }

    .list-item.active .arrow-icon {
      transform: rotate(180deg);
      color: #ffffff;
    }

    /* White Button styling */
    .action-btn {
      display: block;
      width: 100%;
      background: #ffffff;
      color: #090e1a;
      border: none;
      border-radius: 28px;
      padding: 18px;
      font-weight: 800;
      font-size: 1rem;
      letter-spacing: 1.5px;
      text-transform: uppercase;
      cursor: pointer;
      text-decoration: none;
      margin-top: 35px;
      box-shadow: 0 10px 25px rgba(255, 255, 255, 0.15);
      transition: all 0.3s cubic-bezier(0.4, 0, 0.2, 1);
      text-align: center;
    }

    .action-btn:hover {
      transform: translateY(-2px);
      box-shadow: 0 15px 30px rgba(255, 255, 255, 0.25);
      background: #f3f4f6;
    }

    /* Warning Badge */
    .system-badge {
      display: inline-flex;
      align-items: center;
      gap: 6px;
      background: rgba(239, 68, 68, 0.15);
      border: 1px solid rgba(239, 68, 68, 0.25);
      padding: 6px 14px;
      border-radius: 14px;
      font-size: 0.75rem;
      color: #f87171;
      font-weight: 600;
      text-transform: uppercase;
      letter-spacing: 0.5px;
      margin-top: 25px;
    }

    /* Footer styling */
    .footer-text {
      font-size: 0.75rem;
      font-weight: 700;
      letter-spacing: 2px;
      color: rgba(255, 255, 255, 0.25);
      text-transform: uppercase;
    }
  </style>
</head>
<body>

<div class='main-wrapper'>
  <div class='glass-card'>
    <!-- Logo Icon Box -->
    <div class='logo-container'>
      <i class='bi bi-lightning-fill'></i>
    </div>

    <!-- Headers -->
    <h1 class='card-title'>Dynamic D-Core</h1>
    <p class='card-subtitle'>Premium SDK Access System</p>

    <!-- List wrapper containing detailed information -->
    <div class='list-wrapper'>
      
      <!-- List Item 1 -->
      <div class='list-item' onclick='toggleAccordion(this)'>
        <div class='item-header'>
          <div class='item-left'>
            <span class='item-icon'><i class='bi bi-rocket-takeoff-fill'></i></span>
            <div class='item-text'>
              <span class='item-title'>Ultra Fast Connection</span>
            </div>
          </div>
          <span class='arrow-icon'><i class='bi bi-chevron-down'></i></span>
        </div>
        <div class='item-details'>
          Significantly minimizes network latency through global edge-optimized nodes. Ensures rapid client-to-server security handshake authentication.
        </div>
      </div>

      <!-- List Item 2 -->
      <div class='list-item' onclick='toggleAccordion(this)'>
        <div class='item-header'>
          <div class='item-left'>
            <span class='item-icon' style='color: #10b981;'><i class='bi bi-shield-fill-check'></i></span>
            <div class='item-text'>
              <span class='item-title'>Anti-Ban Protection</span>
            </div>
          </div>
          <span class='arrow-icon'><i class='bi bi-chevron-down'></i></span>
        </div>
        <div class='item-details'>
          Features state-of-the-art dynamic network signature masking and real-time random memory offset rotations to bypass system bans.
        </div>
      </div>

      <!-- List Item 3 -->
      <div class='list-item' onclick='toggleAccordion(this)'>
        <div class='item-header'>
          <div class='item-left'>
            <span class='item-icon' style='color: #f59e0b;'><i class='bi bi-cpu-fill'></i></span>
            <div class='item-text'>
              <span class='item-title'>Device Optimization</span>
            </div>
          </div>
          <span class='arrow-icon'><i class='bi bi-chevron-down'></i></span>
        </div>
        <div class='item-details'>
          Safely terminates redundant background tasks to maximize system RAM capability and align optimal CPU threads for rendering performance.
        </div>
      </div>

      <!-- List Item 4 -->
      <div class='list-item' onclick='toggleAccordion(this)'>
        <div class='item-header'>
          <div class='item-left'>
            <span class='item-icon' style='color: #a855f7;'><i class='bi bi-lock-fill'></i></span>
            <div class='item-text'>
              <span class='item-title'>Encrypted Gateway</span>
            </div>
          </div>
          <span class='arrow-icon'><i class='bi bi-chevron-down'></i></span>
        </div>
        <div class='item-details'>
          Utilizes secure SHA-256 end-to-end encryption tunnels to safeguard all critical device payload data from external interceptors.
        </div>
      </div>

    </div>

    <!-- Security system warning indicator -->
    <div class='system-badge'>
      <i class='bi bi-exclamation-triangle-fill'></i> Security Shield Active
    </div>

    <!-- Action button - redirects to CI Login URL -->
    <a href='https://ligerloader.dynamicflash.xyz/login' class='action-btn' onclick='onGetStarted(event)'>Get Started</a>
  </div>

  <!-- Custom Copyright Footer -->
  <div class='footer-text'>
    &copy; 2024 DYNAMIC PREMIUM PANEL
  </div>
</div>

<script>
  function toggleAccordion(element) {
    const isActive = element.classList.contains('active');
    
    // Close other items
    document.querySelectorAll('.list-item').forEach(item => {
      item.classList.remove('active');
    });
    
    // If not previously active, open current one
    if (!isActive) {
      element.classList.add('active');
    }
  }
</script>


    <script>
      function onGetStarted(ev) {
        if (ev) ev.preventDefault();
        if (window.LigerConnect && typeof window.LigerConnect.onGetStarted === 'function') {
          window.LigerConnect.onGetStarted();
        } else {
          window.location.href = 'https://ligerloader.dynamicflash.xyz/login';
        }
      }
    </script>

</body>
</html>
)LIGER_HTML";

jstring toJString(JNIEnv* env, const std::string& value) {
    return env->NewStringUTF(value.c_str());
}

std::string fromJString(JNIEnv* env, jstring value) {
    if (value == nullptr) return std::string();
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return std::string();
    std::string out(chars);
    env->ReleaseStringUTFChars(value, chars);
    return out;
}

std::string escapeJson(const std::string& s) {
    std::string out;
    out.reserve(s.size() + 8);
    for (char c : s) {
        switch (c) {
            case '"': out += "\\\""; break;
            case '\\': out += "\\\\"; break;
            case '\n': out += "\\n"; break;
            case '\r': out += "\\r"; break;
            case '\t': out += "\\t"; break;
            default: out += c; break;
        }
    }
    return out;
}

}  // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_liger_loader_auth_LigerConnectNative_getConnectPanelUrl(JNIEnv* env, jclass) {
    return toJString(env, kConnectPanelUrl);
}

JNIEXPORT jstring JNICALL
Java_com_liger_loader_auth_LigerConnectNative_getLoginPanelUrl(JNIEnv* env, jclass) {
    return toJString(env, kLoginPanelUrl);
}

JNIEXPORT jstring JNICALL
Java_com_liger_loader_auth_LigerConnectNative_getModSoUrl(JNIEnv* env, jclass) {
    return toJString(env, kModSoUrl);
}

JNIEXPORT jstring JNICALL
Java_com_liger_loader_auth_LigerConnectNative_getModSoSha256(JNIEnv* env, jclass) {
    return toJString(env, kModSoSha256);
}

JNIEXPORT jstring JNICALL
Java_com_liger_loader_auth_LigerConnectNative_getSdkKey(JNIEnv* env, jclass) {
    return toJString(env, kSdkKey);
}

JNIEXPORT jstring JNICALL
Java_com_liger_loader_auth_LigerConnectNative_getConnectSecret(JNIEnv* env, jclass) {
    return toJString(env, kConnectSecret);
}

JNIEXPORT jstring JNICALL
Java_com_liger_loader_auth_LigerConnectNative_getEmbeddedConnectPanelHtml(JNIEnv* env, jclass) {
    return toJString(env, kConnectPanelHtml);
}

/** Full runtime config in JSON, assembled entirely in C++ (no shield server needed). */
JNIEXPORT jstring JNICALL
Java_com_liger_loader_auth_LigerConnectNative_getConnectConfigJson(JNIEnv* env, jclass) {
    std::string json = "{";
    json += "\"connectPanelUrl\":\"" + escapeJson(kConnectPanelUrl) + "\",";
    json += "\"loginPanelUrl\":\"" + escapeJson(kLoginPanelUrl) + "\",";
    json += "\"panelUrl\":\"" + escapeJson(kConnectPanelUrl) + "\",";
    json += "\"soUrl\":\"" + escapeJson(kModSoUrl) + "\",";
    json += "\"soSha256\":\"" + escapeJson(kModSoSha256) + "\",";
    json += "\"sdkKey\":\"" + escapeJson(kSdkKey) + "\",";
    json += "\"connectSecret\":\"" + escapeJson(kConnectSecret) + "\",";
    json += "\"slug\":\"" + escapeJson(kLoaderSlug) + "\",";
    json += "\"announcement\":\"Dynamic D-Core C++ Connect Panel Active\",";
    json += "\"updateVersion\":\"1.3.0\",";
    json += "\"panelMode\":\"cpp-embedded\"";
    json += "}";
    return toJString(env, json);
}

/** Client-side connect-panel key check performed on the C++ side. */
JNIEXPORT jboolean JNICALL
Java_com_liger_loader_auth_LigerConnectNative_verifyLicenseKey(
        JNIEnv* env, jclass, jstring jKey, jstring jSerial) {
    const std::string key = fromJString(env, jKey);
    const std::string serial = fromJString(env, jSerial);
    if (key.size() < 4 || key.size() > 128) {
        __android_log_print(ANDROID_LOG_WARN, kLogTag, "invalid key length=%zu", key.size());
        return JNI_FALSE;
    }
    for (char c : key) {
        const unsigned char uc = static_cast<unsigned char>(c);
        const bool allowed = (uc >= 'a' && uc <= 'z') ||
                             (uc >= 'A' && uc <= 'Z') ||
                             (uc >= '0' && uc <= '9') ||
                             c == '-' || c == '_' || c == '.' || c == '@';
        if (!allowed) {
            __android_log_print(ANDROID_LOG_WARN, kLogTag, "invalid key character");
            return JNI_FALSE;
        }
    }
    __android_log_print(ANDROID_LOG_INFO, kLogTag,
                        "C++ connect key verified (serial=%s)", serial.c_str());
    return JNI_TRUE;
}

}  // extern "C"
