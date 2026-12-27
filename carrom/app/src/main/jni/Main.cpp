// Created By @GoToHellxD | @HwMods
// Base64: Q3JlYXRlZCBCeSBAR29Ub0hlbGx4RA==
#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstring>
#include <dlfcn.h>
#include <EGL/egl.h>
#include <GLES3/gl3.h>
#include <jni.h>
#include <mutex>
#include <pthread.h>
#include <string>
#include <unistd.h>
#include <vector>

#include "Includes/Logger.h"
#include "Includes/obfuscate.h"
#include "Includes/Utils.h"
#include <And64InlineHook/And64InlineHook.hpp>

#include "name.h"
#include "HwModsApi.h"
#include "Menu.h"
#include "MazKeyLoader.h"
#include "FxThumbs.h"
#include "FxSprites.h"
#include "ImGui/stb_image.h"

#include "ImGui/imgui.h"
#include "ImGui/backends/imgui_impl_android.h"
#include "ImGui/backends/imgui_impl_opengl3.h"

namespace {

static std::mutex g_CoreMutex;
static CrmCoreCallbacks g_Core{};
static bool g_CoreLoaded = false;

// 1 = cheaper lines/shapes (no anti-aliasing, fewer circle segments). Set to 0 for smooth edges.
// 1 = while the line drawing is on screen and the screen is not touched, the core runs every 2nd frame
// (the previous frame is shown again in between). Set to 0 to run the core every frame.
#ifndef MOD_CORE_FRAME_SKIP
#define MOD_CORE_FRAME_SKIP 1
#endif

#ifndef MOD_FAST_LINES
#define MOD_FAST_LINES 1
#endif

// Foreground draw list of the frame that is being built (avoids a lookup for every single line the core draws)
static ImDrawList* g_FgDraw = nullptr;
static inline ImDrawList* FgDraw() {
    return g_FgDraw ? g_FgDraw : ImGui::GetForegroundDrawList();
}

static double HostGetTime() {
    return ImGui::GetTime();
}
static int HostIsMouseClicked(int button) {
    return (ImGui::GetCurrentContext() && ImGui::IsMouseClicked(button)) ? 1 : 0;
}
static int HostWantCaptureMouse() {
    return (ImGui::GetCurrentContext() && ImGui::GetIO().WantCaptureMouse) ? 1 : 0;
}
// ---- settings owned by the mod menu (feature ids 28-35). They are never forwarded to the core.
#define MOD_FEAT_THICKNESS 28
#define MOD_FEAT_SIDE      29
#define MOD_FEAT_STRIKER   30
#define MOD_FEAT_MINE      31
#define MOD_FEAT_OPP       32
#define MOD_FEAT_QUEEN     33
#define MOD_FEAT_REFRESH   34
#define MOD_FEAT_SMART     35
#define MOD_FEAT_TRAIL_COLOR  38
#define MOD_FEAT_TRAIL_LEN    39
#define MOD_FEAT_POCKET_COLOR 40
#define MOD_FEAT_POCKET_LEVEL 41
#define MOD_FEAT_TRAIL_STYLE  44
#define MOD_FEAT_POCKET_STYLE 45
#define MOD_LINE_THICKNESS_DEFAULT 3

static std::atomic<int> g_LineThickness{MOD_LINE_THICKNESS_DEFAULT};
static std::atomic<int> g_MySide{1};          // 1 = my pucks are black, 2 = my pucks are white
static std::atomic<int> g_ColStriker{1};      // palette index, see PaletteCol()
static std::atomic<int> g_ColMine{2};
static std::atomic<int> g_ColOpp{3};
static std::atomic<int> g_ColQueen{4};
static std::atomic<int> g_Refresh{1};         // core runs every Nth frame while lines are visible (1 = every frame)
static std::atomic<int> g_SmartColors{1};
static std::atomic<int> g_TrailRgb{0};        // 0 = off, else 0xRRGGBB
static std::atomic<int> g_TrailLen{5};
static std::atomic<int> g_PocketRgb{0};       // 0 = off, else 0xRRGGBB
static std::atomic<int> g_PocketLevel{5};
static std::atomic<int> g_TrailStyle{0};      // 0 = custom colour, 1 Verdant, 2 Burst, 3 Wanderlust
static std::atomic<int> g_PocketStyle{0};     // 0 = custom colour, 1 Jade Echo, 2 Mystic, 3 Spectral

static inline bool ModOwnsFeature(int id) { return (id >= MOD_FEAT_THICKNESS && id <= MOD_FEAT_SMART) || (id >= MOD_FEAT_TRAIL_COLOR && id <= MOD_FEAT_POCKET_STYLE); }

static void ModSetFeature(int id, int value, bool b) {
    switch (id) {
        case MOD_FEAT_THICKNESS: g_LineThickness.store(value < 1 ? 1 : (value > 10 ? 10 : value)); break;
        case MOD_FEAT_SIDE:      g_MySide.store(value == 2 ? 2 : 1); break;
        case MOD_FEAT_STRIKER:   g_ColStriker.store(value); break;
        case MOD_FEAT_MINE:      g_ColMine.store(value); break;
        case MOD_FEAT_OPP:       g_ColOpp.store(value); break;
        case MOD_FEAT_QUEEN:     g_ColQueen.store(value); break;
        case MOD_FEAT_REFRESH:   g_Refresh.store(value < 1 ? 1 : (value > 4 ? 4 : value)); break;
        case MOD_FEAT_SMART:     g_SmartColors.store(b ? 1 : 0); break;
        case MOD_FEAT_TRAIL_COLOR:  g_TrailRgb.store(value & 0xFFFFFF); break;
        case MOD_FEAT_TRAIL_LEN:    g_TrailLen.store(value < 1 ? 1 : (value > 10 ? 10 : value)); break;
        case MOD_FEAT_POCKET_COLOR: g_PocketRgb.store(value & 0xFFFFFF); break;
        case MOD_FEAT_POCKET_LEVEL: g_PocketLevel.store(value < 1 ? 1 : (value > 10 ? 10 : value)); break;
        case MOD_FEAT_TRAIL_STYLE:  g_TrailStyle.store(value < 0 ? 0 : (value > 3 ? 3 : value)); break;
        case MOD_FEAT_POCKET_STYLE: g_PocketStyle.store(value < 0 ? 0 : (value > 3 ? 3 : value)); break;
    }
}

static int ModGetFeature(int id) {
    switch (id) {
        case MOD_FEAT_THICKNESS: return g_LineThickness.load();
        case MOD_FEAT_SIDE:      return g_MySide.load();
        case MOD_FEAT_STRIKER:   return g_ColStriker.load();
        case MOD_FEAT_MINE:      return g_ColMine.load();
        case MOD_FEAT_OPP:       return g_ColOpp.load();
        case MOD_FEAT_QUEEN:     return g_ColQueen.load();
        case MOD_FEAT_REFRESH:   return g_Refresh.load();
        case MOD_FEAT_SMART:     return g_SmartColors.load();
        case MOD_FEAT_TRAIL_COLOR:  return g_TrailRgb.load();
        case MOD_FEAT_TRAIL_LEN:    return g_TrailLen.load();
        case MOD_FEAT_POCKET_COLOR: return g_PocketRgb.load();
        case MOD_FEAT_POCKET_LEVEL: return g_PocketLevel.load();
        case MOD_FEAT_TRAIL_STYLE:  return g_TrailStyle.load();
        case MOD_FEAT_POCKET_STYLE: return g_PocketStyle.load();
    }
    return 0;
}

// Palette used by the Customisation tab (index 1..10, same order as the menu buttons)
static uint32_t PaletteCol(int idx) {
    static const uint32_t pal[] = {
        IM_COL32(255, 255, 255, 255),
        IM_COL32(255, 255, 255, 255), IM_COL32(0, 0, 0, 255),     IM_COL32(255, 212, 0, 255),
        IM_COL32(255, 34, 34, 255),   IM_COL32(0, 229, 255, 255), IM_COL32(34, 221, 85, 255),
        IM_COL32(47, 107, 255, 255),  IM_COL32(255, 138, 0, 255), IM_COL32(255, 95, 181, 255),
        IM_COL32(162, 75, 255, 255)};
    if (idx < 1 || idx > 10) idx = 1;
    return pal[idx];
}

static inline float ScaleThickness(float t) {
    float v = t * ((float)g_LineThickness.load(std::memory_order_relaxed) / (float)MOD_LINE_THICKNESS_DEFAULT);
    return v < 1.0f ? 1.0f : v;
}

// ---- every shape the core draws in a frame is remembered, so it can be recoloured and, on skipped
// ---- frames, shown again without running the core's (heavy) prediction code
enum RecType : unsigned char { REC_LINE, REC_CIRCLE, REC_CIRCLE_FILLED, REC_RECT_FILLED, REC_RECT, REC_TEXT };
struct RecCmd {
    RecType type;
    float a, b, c, d, e;
    uint32_t col;
    int seg;
    std::string text;
};
static std::vector<RecCmd> g_Rec;
static bool g_Recording = false;

static void EmitLine(float x1, float y1, float x2, float y2, uint32_t col, float thickness) {
    if (ImDrawList* draw = FgDraw()) draw->AddLine(ImVec2(x1, y1), ImVec2(x2, y2), col, ScaleThickness(thickness));
}
static void EmitCircle(float cx, float cy, float radius, uint32_t col, int segments, float thickness) {
    if (ImDrawList* draw = FgDraw()) draw->AddCircle(ImVec2(cx, cy), radius, col, segments, thickness);
}
static void EmitCircleFilled(float cx, float cy, float radius, uint32_t col, int segments) {
    if (ImDrawList* draw = FgDraw()) draw->AddCircleFilled(ImVec2(cx, cy), radius, col, segments);
}
static void EmitRectFilled(float x1, float y1, float x2, float y2, uint32_t col, float rounding) {
    if (ImDrawList* draw = FgDraw()) draw->AddRectFilled(ImVec2(x1, y1), ImVec2(x2, y2), col, rounding);
}
static void EmitRect(float x1, float y1, float x2, float y2, uint32_t col, float rounding, float thickness) {
    if (ImDrawList* draw = FgDraw()) draw->AddRect(ImVec2(x1, y1), ImVec2(x2, y2), col, rounding, 0, thickness);
}
static void EmitText(float x, float y, uint32_t col, const char* text) {
    if (ImDrawList* draw = FgDraw()) draw->AddText(ImVec2(x, y), col, text);
}

static void HostAddLine(float x1, float y1, float x2, float y2, uint32_t col, float thickness) {
    if (g_Recording) { g_Rec.push_back({REC_LINE, x1, y1, x2, y2, thickness, col, 0, std::string()}); return; }
    EmitLine(x1, y1, x2, y2, col, thickness);
}
static void HostAddCircle(float cx, float cy, float radius, uint32_t col, int segments, float thickness) {
    if (g_Recording) { g_Rec.push_back({REC_CIRCLE, cx, cy, radius, thickness, 0, col, segments, std::string()}); return; }
    EmitCircle(cx, cy, radius, col, segments, thickness);
}
static void HostAddCircleFilled(float cx, float cy, float radius, uint32_t col, int segments) {
    if (g_Recording) { g_Rec.push_back({REC_CIRCLE_FILLED, cx, cy, radius, 0, 0, col, segments, std::string()}); return; }
    EmitCircleFilled(cx, cy, radius, col, segments);
}
static void HostAddRectFilled(float x1, float y1, float x2, float y2, uint32_t col, float rounding) {
    if (g_Recording) { g_Rec.push_back({REC_RECT_FILLED, x1, y1, x2, y2, rounding, col, 0, std::string()}); return; }
    EmitRectFilled(x1, y1, x2, y2, col, rounding);
}
static void HostAddRect(float x1, float y1, float x2, float y2, uint32_t col, float rounding, float thickness) {
    if (g_Recording) {
        RecCmd r{REC_RECT, x1, y1, x2, y2, rounding, col, 0, std::string()};
        r.text.assign(reinterpret_cast<const char*>(&thickness), sizeof(float));
        g_Rec.push_back(r);
        return;
    }
    EmitRect(x1, y1, x2, y2, col, rounding, thickness);
}
static void HostAddText(float x, float y, uint32_t col, const char* text) {
    if (!text) return;
    if (g_Recording) { g_Rec.push_back({REC_TEXT, x, y, 0, 0, 0, col, 0, std::string(text)}); return; }
    EmitText(x, y, col, text);
}

static void ReplayRecorded() {
    for (const RecCmd& r : g_Rec) {
        switch (r.type) {
            case REC_LINE:          EmitLine(r.a, r.b, r.c, r.d, r.col, r.e); break;
            case REC_CIRCLE:        EmitCircle(r.a, r.b, r.c, r.col, r.seg, r.d); break;
            case REC_CIRCLE_FILLED: EmitCircleFilled(r.a, r.b, r.c, r.col, r.seg); break;
            case REC_RECT_FILLED:   EmitRectFilled(r.a, r.b, r.c, r.d, r.col, r.e); break;
            case REC_RECT: {
                float th = 1.0f;
                if (r.text.size() == sizeof(float)) std::memcpy(&th, r.text.data(), sizeof(float));
                EmitRect(r.a, r.b, r.c, r.d, r.col, r.e, th);
                break;
            }
            case REC_TEXT:          EmitText(r.a, r.b, r.col, r.text.c_str()); break;
        }
    }
}

static void HostCalcTextSize(const char* text, float* outW, float* outH) {
    ImVec2 sz = (text && ImGui::GetCurrentContext()) ? ImGui::CalcTextSize(text) : ImVec2(0, 0);
    if (outW) *outW = sz.x;
    if (outH) *outH = sz.y;
}

static bool EnsureCoreBootstrapped() {
    std::lock_guard<std::mutex> lock(g_CoreMutex);
    if (g_CoreLoaded && g_Core.initialized) return true;

    void* handle = dlopen(OBFUSCATE("libHwMods.so"), RTLD_NOW | RTLD_NOLOAD);
    if (!handle) {
        handle = dlopen(OBFUSCATE("libHwMods.so"), RTLD_NOW);
    }
    if (!handle) {
        Dl_info selfInfo{};
        if (dladdr(reinterpret_cast<const void*>(&EnsureCoreBootstrapped), &selfInfo) && selfInfo.dli_fname) {
            std::string path(selfInfo.dli_fname);
            const size_t slash = path.find_last_of('/');
            if (slash != std::string::npos) {
                std::string sibling = path.substr(0, slash + 1) + static_cast<const char*>(OBFUSCATE("libHwMods.so"));
                handle = dlopen(sibling.c_str(), RTLD_NOW);
            }
        }
    }
    if (!handle) {
        LOGE(OBFUSCATE("libCrash: failed to open libHwMods.so: %s"), dlerror());
        return false;
    }

    using BootstrapFn = int (*)(const CrmPublicConfig*, const CrmDrawHost*, CrmCoreCallbacks*);
    BootstrapFn bootstrap = reinterpret_cast<BootstrapFn>(dlsym(handle, OBFUSCATE("hwm_bootstrap")));
    if (!bootstrap) {
        bootstrap = &hwm_bootstrap;
    }

    CrmPublicConfig cfg{};
    cfg.structSize = sizeof(CrmPublicConfig);
    cfg.abiVersion = HWM_ABI_VERSION;
    cfg.loginEnabled = MOD_LOGIN_ENABLED ? 1 : 0;
    cfg.modName = MOD_NAME;
    cfg.modSubtitle = MOD_SUBTITLE;
    cfg.modCredit = MOD_CREDIT;
    cfg.modStatusFree = MOD_FREE_STATUS;
    cfg.modFreeExpiry = MOD_FREE_EXPIRY_TEXT;
    cfg.panelUrl = MOD_PANEL_URL;
    cfg.panelGame = MOD_PANEL_GAME;
    cfg.panelSalt = MOD_PANEL_SALT;
    cfg.paramGame = MOD_PANEL_PARAM_GAME;
    cfg.paramKey = MOD_PANEL_PARAM_KEY;
    cfg.paramSerial = MOD_PANEL_PARAM_SERIAL;
    cfg.extraParams = MOD_PANEL_EXTRA_PARAMS;
    cfg.gameLibrary = MOD_TARGET_GAME_LIB;

    CrmDrawHost host{};
    host.structSize = sizeof(CrmDrawHost);
    host.getTime = &HostGetTime;
    host.isMouseClicked = &HostIsMouseClicked;
    host.wantCaptureMouse = &HostWantCaptureMouse;
    host.addLine = &HostAddLine;
    host.addCircle = &HostAddCircle;
    host.addCircleFilled = &HostAddCircleFilled;
    host.addRectFilled = &HostAddRectFilled;
    host.addRect = &HostAddRect;
    host.addText = &HostAddText;
    host.calcTextSize = &HostCalcTextSize;

    CrmCoreCallbacks cb{};
    cb.structSize = sizeof(CrmCoreCallbacks);
    if (!bootstrap(&cfg, &host, &cb) || !cb.initialized) {
        LOGE(OBFUSCATE("libCrash: hwm_bootstrap rejected module"));
        return false;
    }
    g_Core = cb;
    g_CoreLoaded = true;
    return true;
}

static std::string s_RealHardwareID;
static std::mutex s_DeviceIdMutex;

static std::string getDeviceHWID(JNIEnv* env, jobject context) {
    std::lock_guard<std::mutex> lock(s_DeviceIdMutex);
    if (!env || !context || env->ExceptionCheck()) return "";
    if (!s_RealHardwareID.empty()) return s_RealHardwareID;
    jclass contextClass = env->GetObjectClass(context);
    if (!contextClass) return "";
    jmethodID resolverMethod = env->GetMethodID(contextClass, "getContentResolver", "()Landroid/content/ContentResolver;");
    if (!resolverMethod) return "";
    jobject resolver = env->CallObjectMethod(context, resolverMethod);
    if (env->ExceptionCheck() || !resolver) return "";
    jclass secure = env->FindClass("android/provider/Settings$Secure");
    if (!secure) return "";
    jmethodID getter = env->GetStaticMethodID(secure, "getString", "(Landroid/content/ContentResolver;Ljava/lang/String;)Ljava/lang/String;");
    if (!getter) return "";
    jstring name = env->NewStringUTF("android_id");
    if (!name) return "";
    jstring id = (jstring)env->CallStaticObjectMethod(secure, getter, resolver, name);
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        id = nullptr;
    }
    if (id && env->GetStringLength(id) >= 8 && env->GetStringLength(id) <= 128 &&
        env->GetStringUTFLength(id) <= 128) {
        const char* chars = env->GetStringUTFChars(id, nullptr);
        if (chars) {
            s_RealHardwareID = chars;
            env->ReleaseStringUTFChars(id, chars);
            return s_RealHardwareID;
        }
    }
    jclass buildCls = env->FindClass("android/os/Build");
    if (buildCls) {
        auto readBuildField = [&](const char* fieldName) -> std::string {
            jfieldID fid = env->GetStaticFieldID(buildCls, fieldName, "Ljava/lang/String;");
            if (!fid || env->ExceptionCheck()) {
                if (env->ExceptionCheck()) env->ExceptionClear();
                return "";
            }
            jstring val = (jstring)env->GetStaticObjectField(buildCls, fid);
            if (!val || env->ExceptionCheck()) {
                if (env->ExceptionCheck()) env->ExceptionClear();
                return "";
            }
            const char* cstr = env->GetStringUTFChars(val, nullptr);
            std::string out = cstr ? cstr : "";
            if (cstr) env->ReleaseStringUTFChars(val, cstr);
            env->DeleteLocalRef(val);
            return out;
        };
        std::string rawFallback = readBuildField("BRAND") + "-" + readBuildField("MODEL") + "-" +
                                  readBuildField("BOARD") + "-" + readBuildField("HARDWARE");
        env->DeleteLocalRef(buildCls);
        std::string sanitized;
        sanitized.reserve(rawFallback.size());
        for (unsigned char c : rawFallback) {
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') ||
                (c >= '0' && c <= '9') || c == '_' || c == '-') {
                sanitized.push_back(static_cast<char>(c));
            } else {
                sanitized.push_back('-');
            }
        }
        if (sanitized.size() < 8) sanitized += "-evdevice";
        if (!sanitized.empty() && sanitized != "---") {
            s_RealHardwareID = sanitized.substr(0, 128);
            return s_RealHardwareID;
        }
    } else if (env->ExceptionCheck()) {
        env->ExceptionClear();
    }
    return "";
}

static std::string getAppVersionName(JNIEnv* env, jobject context) {
    if (!env || !context) return "";
    jclass contextClass = env->GetObjectClass(context);
    if (!contextClass) return "";
    jmethodID getPackageName = env->GetMethodID(contextClass, "getPackageName", "()Ljava/lang/String;");
    jmethodID getPackageManager = env->GetMethodID(contextClass, "getPackageManager", "()Landroid/content/pm/PackageManager;");
    if (!getPackageName || !getPackageManager) return "";
    jstring pkgName = (jstring)env->CallObjectMethod(context, getPackageName);
    jobject pm = env->CallObjectMethod(context, getPackageManager);
    if (env->ExceptionCheck() || !pkgName || !pm) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return "";
    }
    jclass pmClass = env->GetObjectClass(pm);
    jmethodID getPackageInfo = env->GetMethodID(pmClass, "getPackageInfo", "(Ljava/lang/String;I)Landroid/content/pm/PackageInfo;");
    if (!getPackageInfo) return "";
    jobject pkgInfo = env->CallObjectMethod(pm, getPackageInfo, pkgName, 0);
    if (env->ExceptionCheck() || !pkgInfo) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return "";
    }
    jclass piClass = env->GetObjectClass(pkgInfo);
    jfieldID versionNameField = env->GetFieldID(piClass, "versionName", "Ljava/lang/String;");
    if (!versionNameField) return "";
    jstring versionName = (jstring)env->GetObjectField(pkgInfo, versionNameField);
    if (!versionName) return "";
    const char* chars = env->GetStringUTFChars(versionName, nullptr);
    std::string ver = chars ? chars : "";
    if (chars) env->ReleaseStringUTFChars(versionName, chars);
    return ver;
}

static jstring AuthLabel(JNIEnv* env, const std::string& text) {
    jclass cls = env->FindClass("java/lang/String");
    if (!cls) return nullptr;
    jmethodID ctor = env->GetMethodID(cls, "<init>", "([BLjava/lang/String;)V");
    if (!ctor) { env->DeleteLocalRef(cls); return nullptr; }
    jbyteArray bytes = env->NewByteArray((jsize)text.size());
    if (!bytes) { env->DeleteLocalRef(cls); return nullptr; }
    jstring charset = env->NewStringUTF("UTF-8");
    jstring result = nullptr;
    if (ctor && bytes && charset && !env->ExceptionCheck()) {
        env->SetByteArrayRegion(bytes, 0, (jsize)text.size(), reinterpret_cast<const jbyte*>(text.data()));
        if (!env->ExceptionCheck()) result = (jstring)env->NewObject(cls, ctor, bytes, charset);
    }
    env->DeleteLocalRef(bytes);
    env->DeleteLocalRef(charset);
    env->DeleteLocalRef(cls);
    return result;
}

static jstring CheckCrmKey(JNIEnv* env, jobject context, jstring userKey, bool renewal) {
    if (!EnsureCoreBootstrapped() || !g_Core.prepareAuth || !g_Core.finishAuth) {
        return AuthLabel(env, "ERR|AUTH_LIB: Core module libHwMods.so unavailable.");
    }
    if (!MOD_LOGIN_ENABLED) {
        return env->NewStringUTF("OK|");
    }

    std::string license;
    if (!renewal && userKey && env->GetStringLength(userKey) > 0 &&
        env->GetStringLength(userKey) <= 64 && env->GetStringUTFLength(userKey) <= 64) {
        const char* chars = env->GetStringUTFChars(userKey, nullptr);
        if (chars) {
            license = chars;
            env->ReleaseStringUTFChars(userKey, chars);
        }
    }
    const std::string device = getDeviceHWID(env, context);
    const std::string version = getAppVersionName(env, context);

    char wireBuf[4096]{};
    char errBuf[512]{};
    uint64_t attemptTok = 0;
    if (!g_Core.prepareAuth(license.c_str(), device.c_str(), version.c_str(),
                            renewal ? 1 : 0, wireBuf, sizeof(wireBuf),
                            errBuf, sizeof(errBuf), &attemptTok)) {
        std::memset(&license[0], 0, license.size());
        return AuthLabel(env, std::string("ERR|") + (errBuf[0] ? errBuf : "Login rejected"));
    }
    if (!license.empty()) std::memset(&license[0], 0, license.size());

    std::string response;
    std::string transportErr;
    const size_t wireLen = std::strlen(wireBuf);

    if (env->PushLocalFrame(24) == 0) {
        jclass transport = env->FindClass(OBFUSCATE("com/easyvictory/mods/CrmAuth"));
        if (!transport) {
            if (env->ExceptionCheck()) env->ExceptionClear();
            transportErr = "AUTH_TRANSPORT: com/easyvictory/mods/CrmAuth class not found.";
        } else {
            bool twoArgs = true;
            jmethodID exchange = env->GetStaticMethodID(transport, OBFUSCATE("exchange"), OBFUSCATE("(Ljava/lang/String;[B)[B"));
            if (!exchange) {
                env->ExceptionClear();
                exchange = env->GetStaticMethodID(transport, OBFUSCATE("exchange"), OBFUSCATE("([B)[B"));
                twoArgs = false;
            }
            if (!exchange) {
                if (env->ExceptionCheck()) env->ExceptionClear();
                transportErr = "AUTH_TRANSPORT: CrmAuth.exchange method not found.";
            } else {
                jbyteArray request = env->NewByteArray((jsize)wireLen);
                jstring endpointUrl = env->NewStringUTF(OBFUSCATE(MOD_PANEL_URL));
                if (request && endpointUrl) {
                    env->SetByteArrayRegion(request, 0, (jsize)wireLen, reinterpret_cast<const jbyte*>(wireBuf));
                    jbyteArray reply = nullptr;
                    if (!env->ExceptionCheck()) {
                        reply = twoArgs
                                ? (jbyteArray)env->CallStaticObjectMethod(transport, exchange, endpointUrl, request)
                                : (jbyteArray)env->CallStaticObjectMethod(transport, exchange, request);
                    }
                    if (env->ExceptionCheck()) {
                        jthrowable ex = env->ExceptionOccurred();
                        env->ExceptionClear();
                        jclass exClass = env->GetObjectClass(ex);
                        jmethodID getMsg = env->GetMethodID(exClass, "toString", "()Ljava/lang/String;");
                        jstring msgStr = (jstring)env->CallObjectMethod(ex, getMsg);
                        if (msgStr) {
                            const char* cStr = env->GetStringUTFChars(msgStr, nullptr);
                            if (cStr) {
                                transportErr = std::string("AUTH_JAVA_EX: ") + cStr;
                                env->ReleaseStringUTFChars(msgStr, cStr);
                            }
                            env->DeleteLocalRef(msgStr);
                        }
                        env->DeleteLocalRef(exClass);
                        env->DeleteLocalRef(ex);
                    } else if (reply) {
                        const jsize size = env->GetArrayLength(reply);
                        if (size > 0 && size <= 16384) {
                            response.resize(size);
                            env->GetByteArrayRegion(reply, 0, size, reinterpret_cast<jbyte*>(&response[0]));
                        }
                    }
                }
                if (endpointUrl) env->DeleteLocalRef(endpointUrl);
                if (request) env->DeleteLocalRef(request);
            }
            env->DeleteLocalRef(transport);
        }
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            response.clear();
        }
        env->PopLocalFrame(nullptr);
    }

    char finishErr[512]{};
    const int finished = g_Core.finishAuth(
        attemptTok, response.data(), response.size(),
        renewal ? 1 : 0, finishErr, sizeof(finishErr));

    if (finished) {
        if (!response.empty()) std::memset(&response[0], 0, response.size());
        return env->NewStringUTF("OK|");
    }

    std::string error = finishErr[0] ? std::string(finishErr) : std::string("AUTH_RESPONSE: Invalid response.");
    if (response == "E:AUTH_ENDPOINT") error = "AUTH_ENDPOINT: CRM secure login endpoint unavailable.";
    else if (response == "E:AUTH_REDIRECT") error = "AUTH_REDIRECT: Login endpoint must not redirect.";
    else if (response == "E:AUTH_RATE") error = "AUTH_RATE: Wait one minute before retrying.";
    else if (response == "E:AUTH_BUSY") error = "AUTH_BUSY: A login connection is still closing. Please retry shortly.";
    else if (response == "E:AUTH_SERVER") error = "AUTH_SERVER: Login service unavailable.";
    else if (response == "E:AUTH_REJECTED") error = "AUTH_REJECTED: Check automatic date/time and CRM server setup.";
    else if (response == "E:AUTH_TLS") error = "AUTH_TLS: Certificate verification failed. Check date/time.";
    else if (response == "E:AUTH_DEVICE_KEY") error = "AUTH_DEVICE_KEY: Android 6+ device Keystore required. No insecure fallback.";
    else if (response == "E:AUTH_TIMEOUT") error = "AUTH_TIMEOUT: Login timed out.";
    else if (response == "E:AUTH_DNS" || response == "E:AUTH_NETWORK") error = "AUTH_NETWORK: Cannot reach secure login.";
    else if (response == "E:AUTH_RESPONSE") error = "AUTH_RESPONSE: Server returned empty or invalid response.";
    else if (response.rfind("E:AUTH_ERR:", 0) == 0) error = "AUTH_TRANSPORT_ERR: " + response.substr(11);
    else if (!transportErr.empty() && response.empty()) error = transportErr;

    if (!response.empty()) std::memset(&response[0], 0, response.size());
    jstring res = AuthLabel(env, "ERR|" + error);
    return res ? res : env->NewStringUTF("ERR|Login rejected");
}

static bool g_ImGuiInitialized = false;
static int g_ScreenWidth = 0;
static int g_ScreenHeight = 0;

static void InitImGui() {
    if (g_ImGuiInitialized) return;
    if (eglGetCurrentContext() == EGL_NO_CONTEXT) return;
    ImGui::CreateContext();
    ImGuiIO& io = ImGui::GetIO();
    io.IniFilename = nullptr;
    io.LogFilename = nullptr;
    ImGui::StyleColorsDark();
#if MOD_FAST_LINES
    {
        ImGuiStyle& st = ImGui::GetStyle();
        st.AntiAliasedLines = false;
        st.AntiAliasedFill = false;
        st.CircleTessellationMaxError = 0.8f;
    }
#endif
    ImGui_ImplOpenGL3_Init("#version 300 es");
    ImGui_ImplAndroid_Init(nullptr);
    g_ImGuiInitialized = true;
}

// ---- smart line colours: find out which puck every line belongs to, then recolour it ----
enum PuckClass { CLS_UNKNOWN = 0, CLS_STRIKER, CLS_BLACK, CLS_WHITE, CLS_QUEEN };
struct LineChain { uint32_t rgb; float sx, sy, ex, ey; int cls; };
struct TrackedPuck { float x, y, vx, vy; int cls; unsigned seen; unsigned checked; unsigned coreSeen; bool gone; };
static std::vector<LineChain> g_Chains;
static std::vector<int> g_RecChain;
static std::vector<TrackedPuck> g_Tracked;
static std::vector<std::pair<float, float>> g_SampleQueue;
static unsigned g_FrameNo = 0;       // overlay frames
static unsigned g_CoreFrame = 0;     // frames in which the core really ran

// ---- state of the skins / trail / pocket effects ----
struct TrailPt { float x, y; unsigned born; };
struct Spark { float x, y, vx, vy, life, maxLife, r; unsigned char type; uint32_t rgb; float ph; };
struct PocketFx { float x, y, t; int style; };
static std::vector<PocketFx> g_PocketFx;
static std::vector<TrailPt> g_Trail;
static std::vector<Spark> g_Sparks;
static std::vector<ImVec2> g_Pockets;      // learned from the core's pocket highlight circles
static bool g_StrikerSeen = false;
static float g_StrikerX = 0.0f, g_StrikerY = 0.0f;
static unsigned g_StrikerFrame = 0;
static uint32_t g_Rng = 2463534242u;
static float Rand01() {
    g_Rng ^= g_Rng << 13; g_Rng ^= g_Rng >> 17; g_Rng ^= g_Rng << 5;
    return (float)(g_Rng & 0xFFFFFFu) / 16777216.0f;
}
static bool EffectsWanted() {
    return g_TrailRgb.load() || g_PocketRgb.load() || g_TrailStyle.load() || g_PocketStyle.load();
}

static void SpawnSparks(float x, float y) {
    const int lvl = g_PocketLevel.load();
    const float sc = (float)g_ScreenWidth / 1080.0f;
    const int n = 10 + lvl * 6;
    for (int i = 0; i < n && g_Sparks.size() < 400; ++i) {
        const float a = Rand01() * 6.2831853f;
        const float sp = (80.0f + Rand01() * 320.0f) * sc * (0.6f + 0.1f * (float)lvl);
        g_Sparks.push_back({x, y, std::cos(a) * sp, std::sin(a) * sp, 0.0f, 0.35f + Rand01() * 0.5f, (1.5f + Rand01() * 2.5f) * sc, 0});
    }
    g_Sparks.push_back({x, y, 0.0f, 0.0f, 0.0f, 0.30f, 12.0f * sc, 1});
}

// Little embers that fly off the striker while it moves (part of the trail effect).
static void SpawnEmbers(float x, float y, float dx, float dy) {
    const float sc = (float)g_ScreenWidth / 1080.0f;
    const float len = std::sqrt(dx * dx + dy * dy);
    if (len < 1.0f) return;
    const float bx = -dx / len, by = -dy / len;          // straight back
    const int n = 2 + g_TrailLen.load() / 3;
    for (int i = 0; i < n && g_Sparks.size() < 400; ++i) {
        const float side = (Rand01() - 0.5f) * 1.6f;
        const float sp = (60.0f + Rand01() * 220.0f) * sc;
        g_Sparks.push_back({x + (Rand01() - 0.5f) * 20.0f * sc, y + (Rand01() - 0.5f) * 20.0f * sc,
                            (bx + -by * side) * sp, (by + bx * side) * sp, 0.0f, 0.35f + Rand01() * 0.45f,
                            (1.5f + Rand01() * 2.5f) * sc, 2});
    }
}

static void AddSpark(float x, float y, float vx, float vy, float maxLife, float r, unsigned char type, uint32_t rgb, float ph) {
    if (g_Sparks.size() < 500) g_Sparks.push_back({x, y, vx, vy, 0.0f, maxLife, r, type, rgb, ph});
}
static inline uint32_t Pack(int r, int g, int b) { return ((uint32_t)r << 16) | ((uint32_t)g << 8) | (uint32_t)b; }

// Particles that belong to the chosen trail style, spawned while the striker moves.
static void SpawnStyleParticles(int style, float x, float y, float dx, float dy) {
    const float sc = (float)g_ScreenWidth / 1080.0f;
    const float R = 0.040f * (float)g_ScreenWidth;
    const float len = std::sqrt(dx * dx + dy * dy);
    if (len < 1.0f) return;
    const float bx = -dx / len, by = -dy / len;    // straight back
    const float nx = -by, ny = bx;                 // sideways
    const int lvl = g_TrailLen.load();
    if (style == 1) {                                   // Verdant: glittering sparks
        const int n = 4 + lvl / 2;
        for (int i = 0; i < n; ++i) {
            const float along = Rand01() * len, lat = (Rand01() - 0.5f) * R * 1.5f;
            AddSpark(x + bx * along + nx * lat, y + by * along + ny * lat,
                     (bx * (10.0f + Rand01() * 70.0f) + nx * (Rand01() - 0.5f) * 40.0f) * sc,
                     (by * (10.0f + Rand01() * 70.0f) + ny * (Rand01() - 0.5f) * 40.0f) * sc,
                     0.5f + Rand01() * 0.8f, (1.3f + Rand01() * 2.2f) * sc, 3, Pack(255, 240, 80), Rand01() * 6.28f);
        }
    } else if (style == 2) {                            // Burst: soft smoke puffs + embers
        for (int i = 0; i < 2; ++i) {
            const float lat = (Rand01() - 0.5f) * R * 0.9f;
            AddSpark(x + nx * lat, y + ny * lat, (bx * (30.0f + Rand01() * 60.0f) + nx * (Rand01() - 0.5f) * 30.0f) * sc,
                     (by * (30.0f + Rand01() * 60.0f) + ny * (Rand01() - 0.5f) * 30.0f) * sc,
                     0.5f + Rand01() * 0.45f, R * (0.38f + Rand01() * 0.3f), 4, Pack(255, 118 + (int)(Rand01() * 30.0f), 22), 0.0f);
        }
        if (Rand01() < 0.6f)
            AddSpark(x, y, (bx * (100.0f + Rand01() * 160.0f) + nx * (Rand01() - 0.5f) * 90.0f) * sc,
                     (by * (100.0f + Rand01() * 160.0f) + ny * (Rand01() - 0.5f) * 90.0f) * sc,
                     0.3f + Rand01() * 0.3f, (1.5f + Rand01() * 1.5f) * sc, 6, Pack(255, 200, 70), 0.0f);
    } else if (style == 3) {                            // Wanderlust: fireflies
        if (Rand01() < 0.55f) {
            const float lat = (Rand01() - 0.5f) * R * 1.2f;
            AddSpark(x + nx * lat, y + ny * lat, (bx * (15.0f + Rand01() * 40.0f)) * sc, (by * (15.0f + Rand01() * 40.0f)) * sc,
                     0.7f + Rand01() * 0.7f, (1.5f + Rand01() * 1.8f) * sc, 5, Pack(255, 176, 46), Rand01() * 6.28f);
        }
    }
}

static void SpawnPocketFx(float x, float y, int style) {
    x += 0.012f * (float)g_ScreenWidth; y -= 0.012f * (float)g_ScreenWidth;   // slightly up and right
    const float sc = (float)g_ScreenWidth / 1080.0f;
    const int lvl = g_PocketLevel.load();
    if (g_PocketFx.size() < 24) g_PocketFx.push_back({x, y, 0.0f, style});
    int n = 0;
    uint32_t rgb = Pack(255, 232, 74);
    float spd = 1.0f;
    if (style == 1) { n = 12 + lvl * 2; rgb = Pack(255, 232, 74); spd = 1.0f; }       // Jade Echo: golden sparkles
    else if (style == 2) { n = 8 + lvl; rgb = Pack(255, 190, 245); spd = 0.9f; }      // Mystic: pink sparkles
    else if (style == 3) { n = 10 + lvl * 2; rgb = Pack(190, 225, 255); spd = 1.1f; } // Spectral: blue-white sparks
    for (int i = 0; i < n; ++i) {
        const float a = Rand01() * 6.2831853f;
        const float sp = (110.0f + Rand01() * 300.0f) * sc * spd;
        AddSpark(x, y, std::cos(a) * sp, std::sin(a) * sp, 0.45f + Rand01() * 0.55f, (1.3f + Rand01() * 2.4f) * sc, 6, rgb, 0.0f);
    }
}

// A puck that was moving and is not drawn any more has dropped into a pocket.
static void MaybePocket(const TrackedPuck& t) {
    const int pstyle = g_PocketStyle.load();
    if (!g_PocketRgb.load() && !pstyle) return;
    const float W = (float)g_ScreenWidth;
    const float speed = std::sqrt(t.vx * t.vx + t.vy * t.vy);
    (void)speed;
    if (!g_Pockets.empty()) {
        int best = -1;
        float bestD = (0.22f * W) * (0.22f * W);
        for (size_t i = 0; i < g_Pockets.size(); ++i) {
            const float dx = g_Pockets[i].x - t.x, dy = g_Pockets[i].y - t.y;
            if (dx * dx + dy * dy < bestD) { bestD = dx * dx + dy * dy; best = (int)i; }
        }
        if (best >= 0) { if (pstyle) SpawnPocketFx(g_Pockets[best].x, g_Pockets[best].y, pstyle); else SpawnSparks(g_Pockets[best].x, g_Pockets[best].y); }
    } else if (speed > 0.004f * W) {
        if (pstyle) SpawnPocketFx(t.x, t.y, pstyle); else SpawnSparks(t.x, t.y);   // pockets not known yet: show it where the puck was last seen
    }
}

// The core's "Highlight Pockets" circles tell us where the pockets are.
static void LearnPockets() {
    struct G { uint32_t rgb; float r; std::vector<ImVec2> pts; };
    static std::vector<G> groups;
    groups.clear();
    for (const RecCmd& c : g_Rec) {
        if (c.type != REC_CIRCLE && c.type != REC_CIRCLE_FILLED) continue;
        const uint32_t rgb = c.col & 0x00FFFFFFu;
        G* g = nullptr;
        for (auto& x : groups) if (x.rgb == rgb && std::fabs(x.r - c.c) < 1.5f) { g = &x; break; }
        if (!g) { groups.push_back({rgb, c.c, {}}); g = &groups.back(); }
        bool dup = false;
        for (const auto& p : g->pts) if (std::fabs(p.x - c.a) < 20.0f && std::fabs(p.y - c.b) < 20.0f) { dup = true; break; }
        if (!dup && g->pts.size() < 16) g->pts.push_back(ImVec2(c.a, c.b));
    }
    const float minSep = 0.35f * (float)g_ScreenWidth;
    for (const auto& g : groups) {
        if (g.pts.size() < 4) continue;
        ImVec2 tl = g.pts[0], tr = g.pts[0], bl = g.pts[0], br = g.pts[0];
        for (const auto& p : g.pts) {
            if (p.x + p.y < tl.x + tl.y) tl = p;
            if (p.x + p.y > br.x + br.y) br = p;
            if (p.x - p.y > tr.x - tr.y) tr = p;
            if (p.x - p.y < bl.x - bl.y) bl = p;
        }
        auto farApart = [&](const ImVec2& a, const ImVec2& b) { return std::fabs(a.x - b.x) + std::fabs(a.y - b.y) > minSep; };
        if (farApart(tl, tr) && farApart(tl, bl) && farApart(br, tr) && farApart(br, bl) && farApart(tl, br)) {
            g_Pockets.clear();
            g_Pockets.push_back(tl); g_Pockets.push_back(tr); g_Pockets.push_back(bl); g_Pockets.push_back(br);
            return;
        }
    }
}

static void QueueSample(float x, float y) {
    for (const auto& q : g_SampleQueue)
        if (std::fabs(q.first - x) < 8.0f && std::fabs(q.second - y) < 8.0f) return;
    if (g_SampleQueue.size() < 32) g_SampleQueue.emplace_back(x, y);
}

static int ClassifyMean(float r, float g, float b) {
    float mx = std::max(r, std::max(g, b));
    float mn = std::min(r, std::min(g, b));
    float lum = 0.299f * r + 0.587f * g + 0.114f * b;
    if (r > 140.0f && g < 100.0f && b < 110.0f && r > g * 1.7f) return CLS_QUEEN;
    if (lum < 90.0f) return CLS_BLACK;
    if (lum > 185.0f && (mx - mn) < 45.0f) return CLS_WHITE;
    return CLS_UNKNOWN;
}

// Reads a small block of the game picture under every queued puck position (before our overlay is drawn).
static void SampleBatch() {
    if (g_SampleQueue.empty() || g_ScreenWidth <= 0 || g_ScreenHeight <= 0) { g_SampleQueue.clear(); return; }
    GLint prevRead = 0, prevPack = 0, prevAlign = 4;
    glGetIntegerv(GL_READ_FRAMEBUFFER_BINDING, &prevRead);
    glGetIntegerv(GL_PIXEL_PACK_BUFFER_BINDING, &prevPack);
    glGetIntegerv(GL_PACK_ALIGNMENT, &prevAlign);
    glBindFramebuffer(GL_READ_FRAMEBUFFER, 0);
    glBindBuffer(GL_PIXEL_PACK_BUFFER, 0);
    glPixelStorei(GL_PACK_ALIGNMENT, 1);
    while (glGetError() != GL_NO_ERROR) {}
    const int R = 8, N = 2 * R + 1;
    static unsigned char buf[N * N * 4];
    for (const auto& q : g_SampleQueue) {
        int x0 = (int)q.first - R;
        int y0 = (g_ScreenHeight - (int)q.second) - R;
        if (x0 < 0 || y0 < 0 || x0 + N > g_ScreenWidth || y0 + N > g_ScreenHeight) continue;
        glReadPixels(x0, y0, N, N, GL_RGBA, GL_UNSIGNED_BYTE, buf);
        if (glGetError() != GL_NO_ERROR) break;
        float sr = 0, sg = 0, sb = 0;
        for (int i = 0; i < N * N; ++i) { sr += buf[i * 4]; sg += buf[i * 4 + 1]; sb += buf[i * 4 + 2]; }
        const float inv = 1.0f / (float)(N * N);
        const int cls = ClassifyMean(sr * inv, sg * inv, sb * inv);
        int best = -1;
        float bestD = 24.0f * 24.0f;
        for (size_t t = 0; t < g_Tracked.size(); ++t) {
            float dx = g_Tracked[t].x - q.first, dy = g_Tracked[t].y - q.second;
            if (dx * dx + dy * dy < bestD) { bestD = dx * dx + dy * dy; best = (int)t; }
        }
        if (best >= 0) {
            g_Tracked[best].checked = g_FrameNo;
            if (cls != CLS_UNKNOWN) g_Tracked[best].cls = cls;
        }
    }
    glPixelStorei(GL_PACK_ALIGNMENT, prevAlign);
    glBindBuffer(GL_PIXEL_PACK_BUFFER, (GLuint)prevPack);
    glBindFramebuffer(GL_READ_FRAMEBUFFER, (GLuint)prevRead);
    g_SampleQueue.clear();
}

static uint32_t TintForClass(int cls) {   // 0 = leave the core's colour alone
    const int side = g_MySide.load();
    switch (cls) {
        case CLS_STRIKER: return PaletteCol(g_ColStriker.load());
        case CLS_QUEEN:   return PaletteCol(g_ColQueen.load());
        case CLS_BLACK:   return PaletteCol(side == 1 ? g_ColMine.load() : g_ColOpp.load());
        case CLS_WHITE:   return PaletteCol(side == 2 ? g_ColMine.load() : g_ColOpp.load());
        default:          return 0;
    }
}

static bool IsWhiteRgb(uint32_t rgb) {
    return (rgb & 0xFF) >= 0xE0 && ((rgb >> 8) & 0xFF) >= 0xE0 && ((rgb >> 16) & 0xFF) >= 0xE0;
}

static void ProcessColours() {
    if ((!g_SmartColors.load() && !EffectsWanted()) || g_Rec.empty()) return;
    if (g_PocketRgb.load() || g_PocketStyle.load()) LearnPockets();
    g_Chains.clear();
    g_RecChain.assign(g_Rec.size(), -1);
    // 1) connect the line segments into one chain per puck path (same colour, end meets next start)
    for (size_t i = 0; i < g_Rec.size(); ++i) {
        const RecCmd& r = g_Rec[i];
        if (r.type != REC_LINE) continue;
        const uint32_t rgb = r.col & 0x00FFFFFFu;
        int found = -1;
        const int n = (int)g_Chains.size();
        for (int k = n - 1; k >= 0 && k >= n - 64; --k) {
            const LineChain& c = g_Chains[k];
            if (c.rgb == rgb && std::fabs(c.ex - r.a) < 1.5f && std::fabs(c.ey - r.b) < 1.5f) { found = k; break; }
        }
        if (found < 0) {
            g_Chains.push_back({rgb, r.a, r.b, r.c, r.d, CLS_UNKNOWN});
            found = (int)g_Chains.size() - 1;
        } else {
            g_Chains[found].ex = r.c;
            g_Chains[found].ey = r.d;
        }
        g_RecChain[i] = found;
    }
    if (g_Chains.empty()) return;
    // 2) circles (impact markers, outlines) follow the first chain that has their colour
    for (size_t i = 0; i < g_Rec.size(); ++i) {
        const RecCmd& r = g_Rec[i];
        if (r.type != REC_CIRCLE && r.type != REC_CIRCLE_FILLED) continue;
        const uint32_t rgb = r.col & 0x00FFFFFFu;
        for (size_t k = 0; k < g_Chains.size(); ++k) {
            if (g_Chains[k].rgb == rgb) { g_RecChain[i] = (int)k; break; }
        }
    }
    // 3) which puck does each chain start at?  Pucks are followed from frame to frame, so a puck keeps its
    //    colour while it moves and only has to be looked at once.
    for (auto& c : g_Chains) c.cls = IsWhiteRgb(c.rgb) ? (int)CLS_STRIKER : -1;
    {
        struct Pair { float d2; int chain; int trk; };
        static std::vector<Pair> pairs;
        pairs.clear();
        const float R = std::max(60.0f, 0.09f * (float)g_ScreenWidth);
        const float R2 = R * R;
        for (size_t i = 0; i < g_Chains.size(); ++i) {
            if (g_Chains[i].cls != -1) continue;
            for (size_t j = 0; j < g_Tracked.size(); ++j) {
                const float dx = g_Tracked[j].x - g_Chains[i].sx, dy = g_Tracked[j].y - g_Chains[i].sy;
                const float d2 = dx * dx + dy * dy;
                if (d2 <= R2) pairs.push_back({d2, (int)i, (int)j});
            }
        }
        std::sort(pairs.begin(), pairs.end(), [](const Pair& a, const Pair& b) { return a.d2 < b.d2; });
        std::vector<char> chainDone(g_Chains.size(), 0), trkDone(g_Tracked.size(), 0);
        for (const Pair& pr : pairs) {
            if (chainDone[pr.chain] || trkDone[pr.trk]) continue;
            chainDone[pr.chain] = 1;
            trkDone[pr.trk] = 1;
            TrackedPuck& t = g_Tracked[pr.trk];
            t.vx = g_Chains[pr.chain].sx - t.x;
            t.vy = g_Chains[pr.chain].sy - t.y;
            t.x = g_Chains[pr.chain].sx;
            t.y = g_Chains[pr.chain].sy;
            t.seen = g_FrameNo;
            t.coreSeen = g_CoreFrame;
            t.gone = false;
            g_Chains[pr.chain].cls = t.cls;
            if (t.cls == CLS_UNKNOWN || g_FrameNo - t.checked > 120) QueueSample(t.x, t.y);
        }
        for (size_t i = 0; i < g_Chains.size(); ++i) {
            if (g_Chains[i].cls != -1) continue;
            g_Chains[i].cls = CLS_UNKNOWN;
            g_Tracked.push_back({g_Chains[i].sx, g_Chains[i].sy, 0.0f, 0.0f, CLS_UNKNOWN, g_FrameNo, 0u, g_CoreFrame, false});
            QueueSample(g_Chains[i].sx, g_Chains[i].sy);
        }
        // a puck that was moving and vanished -> it went into a pocket
        for (auto& t : g_Tracked) {
            if (!t.gone && g_CoreFrame - t.coreSeen >= 3 && g_CoreFrame - t.coreSeen <= 14) {
                t.gone = true;
                MaybePocket(t);
            }
        }
        // forget pucks that have not been seen for a while
        for (size_t j = 0; j < g_Tracked.size();) {
            if (g_FrameNo - g_Tracked[j].seen > 240 || g_Tracked.size() > 64) g_Tracked.erase(g_Tracked.begin() + j);
            else ++j;
        }
    }
    // striker position + trail
    for (const auto& c : g_Chains) {
        if (c.cls != CLS_STRIKER) continue;
        g_StrikerSeen = true;
        g_StrikerX = c.sx;
        g_StrikerY = c.sy;
        g_StrikerFrame = g_FrameNo;
        if (g_TrailRgb.load() || g_TrailStyle.load()) {
            if (g_Trail.empty() || std::fabs(g_Trail.back().x - c.sx) + std::fabs(g_Trail.back().y - c.sy) > 3.0f) {
                if (!g_Trail.empty()) {
                    if (g_TrailStyle.load()) SpawnStyleParticles(g_TrailStyle.load(), c.sx, c.sy, c.sx - g_Trail.back().x, c.sy - g_Trail.back().y);
                    else SpawnEmbers(c.sx, c.sy, c.sx - g_Trail.back().x, c.sy - g_Trail.back().y);
                }
                g_Trail.push_back({c.sx, c.sy, g_FrameNo});
                if (g_Trail.size() > 160) g_Trail.erase(g_Trail.begin(), g_Trail.begin() + 40);
            }
        }
        break;
    }
    if (!g_SmartColors.load()) return;
    // 4) recolour
    for (size_t i = 0; i < g_Rec.size(); ++i) {
        const int k = g_RecChain[i];
        if (k < 0) continue;
        const uint32_t tint = TintForClass(g_Chains[k].cls);
        if (!tint) continue;
        g_Rec[i].col = (g_Rec[i].col & 0xFF000000u) | (tint & 0x00FFFFFFu);
    }
}

// ======================= effects drawing =======================
static inline ImU32 Rgba(int r, int g, int b, int a) { return IM_COL32(r, g, b, a < 0 ? 0 : (a > 255 ? 255 : a)); }
static inline ImU32 MixToWhite(int r, int g, int b, float t, int a) {
    return Rgba((int)(r + (255 - r) * t), (int)(g + (255 - g) * t), (int)(b + (255 - b) * t), a);
}
static inline float Sat01(float x) { return x < 0.0f ? 0.0f : (x > 1.0f ? 1.0f : x); }
static inline int MixI(int a, int b, float t) { return (int)((float)a + (float)(b - a) * t); }

// soft blob made of a few nested discs
static void GlowDisc(ImDrawList* d, float x, float y, float r, int cr, int cg, int cb, float alpha) {
    d->AddCircleFilled(ImVec2(x, y), r,         Rgba(cr, cg, cb, (int)(alpha * 0.28f)), 20);
    d->AddCircleFilled(ImVec2(x, y), r * 0.72f, Rgba(cr, cg, cb, (int)(alpha * 0.34f)), 20);
    d->AddCircleFilled(ImVec2(x, y), r * 0.45f, Rgba(cr, cg, cb, (int)(alpha * 0.45f)), 16);
}

static std::vector<ImVec2> g_TrPts;
static std::vector<float> g_TrAge;

// newest -> oldest points of the striker's path, with their age 0..1
static void BuildTrailPoints(float life) {
    size_t drop = 0;
    while (drop < g_Trail.size() && (float)(g_FrameNo - g_Trail[drop].born) > life) ++drop;
    if (drop) g_Trail.erase(g_Trail.begin(), g_Trail.begin() + drop);
    g_TrPts.clear();
    g_TrAge.clear();
    if (g_StrikerSeen && g_FrameNo - g_StrikerFrame <= 3) {
        g_TrPts.push_back(ImVec2(g_StrikerX, g_StrikerY));
        g_TrAge.push_back(0.0f);
    }
    for (int i = (int)g_Trail.size() - 1; i >= 0; --i) {
        const float a = (float)(g_FrameNo - g_Trail[i].born) / life;
        if (a >= 1.0f) continue;
        if (!g_TrPts.empty() && std::fabs(g_TrPts.back().x - g_Trail[i].x) + std::fabs(g_TrPts.back().y - g_Trail[i].y) < 2.0f) continue;
        g_TrPts.push_back(ImVec2(g_Trail[i].x, g_Trail[i].y));
        g_TrAge.push_back(a);
    }
}

// Coloured triangle strip along the path. widthOf(age) = half width, colorOf(age) = colour.
template <class WF, class CF>
static void RibbonStrip(ImDrawList* d, float tNow, float waveAmp, WF widthOf, CF colorOf) {
    const int n = (int)g_TrPts.size();
    if (n < 2) return;
    const ImVec2 uv = ImGui::GetFontTexUvWhitePixel();
    d->PrimReserve((n - 1) * 6, n * 2);
    const ImDrawIdx base = (ImDrawIdx)d->_VtxCurrentIdx;
    for (int i = 0; i < n; ++i) {
        const ImVec2 pa = g_TrPts[i > 0 ? i - 1 : 0];
        const ImVec2 pb = g_TrPts[i < n - 1 ? i + 1 : n - 1];
        float tx = pa.x - pb.x, ty = pa.y - pb.y;
        float tl = std::sqrt(tx * tx + ty * ty);
        if (tl < 0.001f) { tx = 1.0f; ty = 0.0f; tl = 1.0f; }
        const float nx = -ty / tl, ny = tx / tl;
        const float wave = std::sin(tNow * 11.0f - (float)i * 0.55f) * waveAmp * g_TrAge[i];
        const float cx = g_TrPts[i].x + nx * wave, cy = g_TrPts[i].y + ny * wave;
        const float hw = widthOf(g_TrAge[i]);
        const ImU32 col = colorOf(g_TrAge[i]);
        d->PrimWriteVtx(ImVec2(cx + nx * hw, cy + ny * hw), uv, col);
        d->PrimWriteVtx(ImVec2(cx - nx * hw, cy - ny * hw), uv, col);
    }
    for (int i = 0; i < n - 1; ++i) {
        const ImDrawIdx v = (ImDrawIdx)(base + i * 2);
        d->PrimWriteIdx(v);     d->PrimWriteIdx(v + 1); d->PrimWriteIdx(v + 2);
        d->PrimWriteIdx(v + 1); d->PrimWriteIdx(v + 3); d->PrimWriteIdx(v + 2);
    }
}

// point on the path at a given age, with its sideways direction; false if the path is not that long
static bool PathAt(float ageT, ImVec2& pos, ImVec2& nrm, float& tailLen) {
    const int n = (int)g_TrPts.size();
    for (int i = 0; i + 1 < n; ++i) {
        if (g_TrAge[i] <= ageT && g_TrAge[i + 1] > ageT) {
            const float f = (ageT - g_TrAge[i]) / std::max(0.0001f, g_TrAge[i + 1] - g_TrAge[i]);
            pos = ImVec2(g_TrPts[i].x + (g_TrPts[i + 1].x - g_TrPts[i].x) * f, g_TrPts[i].y + (g_TrPts[i + 1].y - g_TrPts[i].y) * f);
            float tx = g_TrPts[i].x - g_TrPts[i + 1].x, ty = g_TrPts[i].y - g_TrPts[i + 1].y;
            float tl = std::sqrt(tx * tx + ty * ty);
            if (tl < 0.001f) return false;
            nrm = ImVec2(-ty / tl, tx / tl);
            tailLen = tl;
            return true;
        }
    }
    return false;
}

static void DrawStyledTrail(ImDrawList* d, int style, float R, float sc, float tNow) {
    const float lenK = style == 3 ? 0.6f : 1.0f;
    const float life = (12.0f + (float)g_TrailLen.load() * 9.0f) * lenK;
    BuildTrailPoints(life);
    if (g_TrPts.size() < 2) return;
    if (style == 1) {                                        // ---- Verdant: green cone + glitter
        RibbonStrip(d, tNow, R * 0.10f,
            [=](float a) { return R * std::pow(1.0f - a, 0.85f); },
            [=](float a) { return Rgba(MixI(190, 55, a), MixI(255, 175, a), MixI(60, 30, a), (int)(215.0f * std::pow(1.0f - a, 1.1f))); });
        RibbonStrip(d, tNow, R * 0.10f,
            [=](float a) { return R * 0.42f * std::pow(1.0f - a, 0.9f); },
            [=](float a) { return Rgba(240, 255, 130, (int)(170.0f * (1.0f - a))); });
    } else if (style == 2) {                                 // ---- Burst: fire cone + smoke
        RibbonStrip(d, tNow, R * 0.06f,
            [=](float a) { return R * std::pow(1.0f - a, 0.7f); },
            [=](float a) { return Rgba(255, MixI(225, 110, std::pow(a, 0.8f)), MixI(50, 20, a), (int)(235.0f * std::pow(1.0f - a, 0.9f))); });
        RibbonStrip(d, tNow, R * 0.06f,
            [=](float a) { return R * 0.42f * std::pow(1.0f - a, 0.8f); },
            [=](float a) { return Rgba(255, 246, 160, (int)(200.0f * (1.0f - a))); });
    } else if (style == 3) {                                 // ---- Wanderlust: leather suitcase
        RibbonStrip(d, tNow, 0.0f,
            [=](float a) { return R * 0.95f * (1.0f - 0.55f * a); },
            [=](float a) { return Rgba(MixI(150, 96, a), MixI(86, 52, a), MixI(46, 27, a), (int)(255.0f * (1.0f - std::pow(a, 2.4f)))); });
        const float fadeA = 1.0f;
        (void)fadeA;
        const float straps[2] = {0.17f, 0.47f};
        for (int k = 0; k < 2; ++k) {
            ImVec2 pos, nrm; float tl;
            if (!PathAt(straps[k], pos, nrm, tl)) continue;
            const float hw = R * 0.95f * (1.0f - 0.55f * straps[k]);
            const int al = (int)(240.0f * (1.0f - std::pow(straps[k], 2.4f)));
            d->AddLine(ImVec2(pos.x + nrm.x * hw, pos.y + nrm.y * hw), ImVec2(pos.x - nrm.x * hw, pos.y - nrm.y * hw), Rgba(84, 46, 22, al), 6.0f * sc);
            d->AddRectFilled(ImVec2(pos.x - 4.0f * sc, pos.y - 7.0f * sc), ImVec2(pos.x + 4.0f * sc, pos.y + 7.0f * sc), Rgba(224, 178, 66, al), 2.0f * sc);
            d->AddRectFilled(ImVec2(pos.x - 1.5f * sc, pos.y - 4.0f * sc), ImVec2(pos.x + 1.5f * sc, pos.y + 4.0f * sc), Rgba(70, 40, 18, al), 1.0f * sc);
        }
        const float stk[3] = {0.30f, 0.37f, 0.62f};
        const float lat[3] = {0.35f, -0.32f, 0.18f};
        const int sr[3] = {228, 206, 90}, sg[3] = {216, 78, 152}, sb[3] = {190, 66, 170};
        for (int k = 0; k < 3; ++k) {
            ImVec2 pos, nrm; float tl;
            if (!PathAt(stk[k], pos, nrm, tl)) continue;
            const float w = R * 0.95f * (1.0f - 0.55f * stk[k]);
            const int al = (int)(235.0f * (1.0f - std::pow(stk[k], 2.4f)));
            d->AddCircleFilled(ImVec2(pos.x + nrm.x * lat[k] * w, pos.y + nrm.y * lat[k] * w), R * 0.20f, Rgba(sr[k], sg[k], sb[k], al), 10);
        }
    }
}

static void DrawPocketFx(ImDrawList* d, const PocketFx& f, float pr, float sc, float tNow) {
    const float t = f.t, x = f.x, y = f.y;
    const ImVec2 c(x, y);
    if (f.style == 1) {                                      // ---- Jade Echo
        const float dur = 1.4f;
        const float fade = Sat01((dur - t) / 0.4f);
        const float coin = Sat01((t - 0.05f) / 0.1f) * fade;
        const float flash = Sat01(1.0f - t / 0.28f);
        GlowDisc(d, x, y, pr * 1.55f, 60, 255, 110, 150.0f * fade);
        d->AddCircleFilled(c, pr, Rgba(14, 86, 38, (int)(255.0f * coin)), 32);
        for (int i = 0; i < 8; ++i) {
            const float a = (float)i * 0.7853982f + t * 0.6f;
            d->AddLine(ImVec2(x + std::cos(a) * pr * 0.2f, y + std::sin(a) * pr * 0.2f), ImVec2(x + std::cos(a) * pr * 0.95f, y + std::sin(a) * pr * 0.95f),
                       Rgba(52, 200, 86, (int)(210.0f * coin)), 2.5f * sc);
        }
        d->AddCircle(c, pr * 0.62f, Rgba(235, 255, 240, (int)(150.0f * coin)), 28, 2.0f * sc);
        d->AddCircle(c, pr * 1.03f, Rgba(90, 255, 130, (int)(190.0f * coin * (0.8f + 0.2f * std::sin(t * 14.0f)))), 32, 4.0f * sc);
        if (flash > 0.0f) {
            d->AddCircleFilled(c, pr * 1.12f, Rgba(150, 255, 90, (int)(255.0f * flash)), 32);
            d->AddCircleFilled(c, pr * 0.5f, Rgba(235, 255, 210, (int)(220.0f * flash)), 24);
        }
    } else if (f.style == 2) {                               // ---- Mystic
        const float flash = Sat01(1.0f - t / 0.38f);
        const float col = Sat01(1.0f - t / 0.8f);
        for (int j = 0; j < 5; ++j)
            GlowDisc(d, x, y - (float)j * pr * 0.55f * (0.6f + t), pr * (0.85f - 0.11f * (float)j), 255, 70, 220, 200.0f * col * (1.0f - 0.18f * (float)j));
        const float rayK = Sat01(t / 0.22f);
        for (int i = 0; i < 18; ++i) {
            const float ang = (float)i * 0.3490659f + 0.2f;
            const float len = pr * (0.9f + 1.9f * rayK) * ((i & 1) ? 1.0f : 0.65f);
            const float r0 = pr * 0.45f, w = 0.085f;
            const ImVec2 b1(x + std::cos(ang - w) * r0, y + std::sin(ang - w) * r0);
            const ImVec2 b2(x + std::cos(ang + w) * r0, y + std::sin(ang + w) * r0);
            const ImVec2 tip(x + std::cos(ang) * (r0 + len), y + std::sin(ang) * (r0 + len));
            const int m = i % 3;
            d->AddTriangleFilled(b1, b2, tip, m == 0 ? Rgba(255, 255, 255, (int)(255.0f * flash)) : (m == 1 ? Rgba(255, 150, 230, (int)(255.0f * flash)) : Rgba(255, 232, 130, (int)(255.0f * flash))));
        }
        GlowDisc(d, x, y, pr * 1.25f, 255, 200, 255, 255.0f * flash);
        d->AddCircleFilled(c, pr * 0.8f * (0.7f + 0.3f * flash), Rgba(255, 255, 255, (int)(255.0f * flash)), 28);
        d->AddCircleFilled(c, pr * 0.45f, Rgba(255, 222, 140, (int)(255.0f * flash)), 20);
        const float rt = Sat01((t - 0.12f) / 0.9f);
        d->AddCircle(c, pr * (1.0f + 0.75f * rt), Rgba(255, 175, 240, (int)(210.0f * (1.0f - rt))), 36, 3.5f * sc * (1.0f - 0.5f * rt));
        d->AddCircleFilled(c, pr * 0.95f, Rgba(255, 90, 210, (int)(90.0f * Sat01(1.0f - (t - 0.2f) / 0.5f) * Sat01(t / 0.1f))), 28);
    } else if (f.style == 3) {                               // ---- Spectral
        const float fade = Sat01((1.8f - t) / 0.5f);
        const float flash = Sat01(1.0f - t / 0.3f);
        const float beam = Sat01(1.0f - t / 0.55f);
        for (int j = 0; j < 5; ++j)
            GlowDisc(d, x, y - (float)j * pr * 0.6f, pr * (0.8f - 0.1f * (float)j), 255, 70, 200, 190.0f * beam * (1.0f - 0.18f * (float)j));
        const float orb = Sat01((t - 0.05f) / 0.1f) * Sat01((0.95f - t) / 0.45f);
        GlowDisc(d, x, y, pr * 1.5f, 60, 130, 255, 200.0f * orb);
        d->AddCircleFilled(c, pr * 0.95f, Rgba(30, 60, 190, (int)(230.0f * orb)), 32);
        d->AddCircleFilled(c, pr * 0.72f, Rgba(90, 170, 255, (int)(200.0f * orb)), 28);
        d->AddCircleFilled(c, pr * 0.38f, Rgba(215, 240, 255, (int)(200.0f * orb)), 20);
        d->AddCircleFilled(c, pr * 0.9f, Rgba(8, 10, 30, (int)(150.0f * Sat01((t - 0.55f) / 0.3f) * fade)), 28);
        if (flash > 0.0f) d->AddCircleFilled(c, pr * 1.1f, Rgba(235, 215, 255, (int)(255.0f * flash)), 32);
        const float arcA = Sat01((t - 0.12f) / 0.12f) * fade;
        if (arcA > 0.0f) {
            for (int i = 0; i < 4; ++i) {
                const float rad = pr * (0.98f + 0.13f * (float)i);
                const float spd = ((i & 1) ? -1.0f : 1.0f) * (2.6f + 0.9f * (float)i);
                const float a0 = (float)i * 1.7f + t * spd;
                const float span = 1.5f + 0.35f * (float)i;
                ImVec2 pts[16];
                for (int k = 0; k < 16; ++k) {
                    const float a = a0 + span * (float)k / 15.0f;
                    const float r = rad + std::sin(t * 34.0f + (float)i * 5.1f + (float)k * 1.9f) * pr * 0.07f;
                    pts[k] = ImVec2(x + std::cos(a) * r, y + std::sin(a) * r * 0.92f);
                }
                d->AddPolyline(pts, 16, Rgba(60, 140, 255, (int)(95.0f * arcA)), 0, 6.0f * sc);
                d->AddPolyline(pts, 16, Rgba(185, 225, 255, (int)(235.0f * arcA)), 0, 2.0f * sc);
            }
            d->AddCircle(c, pr * 1.1f, Rgba(150, 200, 255, (int)(110.0f * arcA)), 32, 2.0f * sc);
        }
    }
    (void)tNow;
}


// ---- sprites cut from the videos: Royal Blaze trail + Core power ring (only on my turn) ----
static GLuint g_RingTex = 0, g_TrailTex = 0;
static bool g_SpriteTried = false;
static int B64Val(char c) {
    if (c >= 'A' && c <= 'Z') return c - 'A';
    if (c >= 'a' && c <= 'z') return c - 'a' + 26;
    if (c >= '0' && c <= '9') return c - '0' + 52;
    if (c == '+') return 62;
    if (c == '/') return 63;
    return -1;
}
static GLuint MakeTex(const char* b64) {
    std::vector<unsigned char> raw;
    int acc = 0, bits = 0;
    for (const char* p = b64; *p; ++p) {
        const int v = B64Val(*p);
        if (v < 0) continue;
        acc = (acc << 6) | v; bits += 6;
        if (bits >= 8) { bits -= 8; raw.push_back((unsigned char)((acc >> bits) & 0xFF)); }
    }
    int w = 0, h = 0, ch = 0;
    unsigned char* px = stbi_load_from_memory(raw.data(), (int)raw.size(), &w, &h, &ch, 4);
    if (!px) return 0;
    GLint prevTex = 0;
    glGetIntegerv(GL_TEXTURE_BINDING_2D, &prevTex);
    GLuint tex = 0;
    glGenTextures(1, &tex);
    glBindTexture(GL_TEXTURE_2D, tex);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, px);
    stbi_image_free(px);
    glBindTexture(GL_TEXTURE_2D, (GLuint)prevTex);
    return tex;
}
__attribute__((unused)) static void DrawSprites(ImDrawList* d, float R, float tNow) {
    if (!g_SpriteTried) {
        g_SpriteTried = true;
        g_RingTex = MakeTex(FX_RING_B64);
        g_TrailTex = MakeTex(FX_TRAIL_B64);
    }
    // my turn = the core is drawing the striker right now (aim lines) or it was moving a moment ago
    static float lastX = 0, lastY = 0, dirX = 0, dirY = 1.0f;
    static unsigned moveUntil = 0;
    const bool mine = g_StrikerSeen && (g_FrameNo - g_StrikerFrame) <= 4;
    if (mine) {
        const float dx = g_StrikerX - lastX, dy = g_StrikerY - lastY;
        const float l = std::sqrt(dx * dx + dy * dy);
        if (l > 2.0f && lastX > 0.0f) { dirX = dx / l; dirY = dy / l; moveUntil = g_FrameNo + 90; }
        lastX = g_StrikerX; lastY = g_StrikerY;
    }
    if (!mine && g_FrameNo > moveUntil) return;
    const float cx = mine ? g_StrikerX : lastX, cy = mine ? g_StrikerY : lastY;
    if (cx <= 0.0f) return;
    // trail: right edge of the sprite sits just inside the striker's back edge
    if (g_TrailTex) {
        const int f = ((int)(tNow * 24.0f)) % 22;
        const float u0 = (float)(f % 4) / 4.0f, v0 = (float)(f / 4) / 6.0f;
        const float u1 = u0 + 0.25f, v1 = v0 + 1.0f / 6.0f;
        const float Lw = 8.15f * R, Hh = 2.58f * R;
        const float rx = -dirX, ry = -dirY;            // points backwards
        // sprite local axes: +x = towards the striker (forward), +y = down in the sprite
        const float fx = dirX, fy = dirY, sx = -dirY, sy = dirX;
        const float edge = -0.92f * R;                  // right edge position along forward axis
        auto P = [&](float lx, float ly) {
            const float a = edge + lx, b = ly;
            return ImVec2(cx + fx * a + sx * b, cy + fy * a + sy * b);
        };
        const float top = -Hh * 0.48f, bot = Hh * 0.52f;
        d->AddImageQuad((ImTextureID)(intptr_t)g_TrailTex, P(-Lw, top), P(0, top), P(0, bot), P(-Lw, bot),
                        ImVec2(u0, v0), ImVec2(u1, v0), ImVec2(u1, v1), ImVec2(u0, v1), IM_COL32(255, 255, 255, mine ? 255 : 190));
        (void)rx; (void)ry;
    }
    // power ring revolving around the striker
    if (g_RingTex && mine) {
        const int f = ((int)(tNow * 24.0f)) % 24;
        const float u0 = (float)(f % 6) / 6.0f, v0 = (float)(f / 6) / 4.0f;
        const float h = R * 1.45f;
        d->AddImage((ImTextureID)(intptr_t)g_RingTex, ImVec2(cx - h, cy - h), ImVec2(cx + h, cy + h),
                    ImVec2(u0, v0), ImVec2(u0 + 1.0f / 6.0f, v0 + 0.25f));
    }
}

// Striker trail (custom ribbon or one of the 3 styles) and pocket effects, drawn on top of the game.
static void DrawEffects() {
    ImDrawList* d = FgDraw();
    if (!d || g_ScreenWidth <= 0) return;
    const float W = (float)g_ScreenWidth;
    const float sc = W / 1080.0f;
    const float dt = std::min(0.05f, ImGui::GetIO().DeltaTime);
    const float tNow = (float)ImGui::GetTime();
    const float strikerR = 0.040f * W;
    const int style = g_TrailStyle.load();

    // ---- striker trail ----
    const uint32_t trail = (uint32_t)g_TrailRgb.load();
    if (style > 0) {
        DrawStyledTrail(d, style, strikerR, sc, tNow);
    } else if (trail && !g_Trail.empty()) {
        BuildTrailPoints(12.0f + (float)g_TrailLen.load() * 9.0f);
        const int n = (int)g_TrPts.size();
        if (n >= 2) {
            const int cr = (trail >> 16) & 0xFF, cg = (trail >> 8) & 0xFF, cb = trail & 0xFF;
            const float pulse = 0.85f + 0.15f * std::sin(tNow * 9.0f);
            RibbonStrip(d, tNow, strikerR * 0.16f,
                [=](float a) { return strikerR * std::pow(1.0f - a, 0.75f) * pulse; },
                [=](float a) { return Rgba(cr, cg, cb, (int)(140.0f * std::pow(1.0f - a, 1.2f))); });
            RibbonStrip(d, tNow, strikerR * 0.16f,
                [=](float a) { return strikerR * 0.38f * std::pow(1.0f - a, 0.75f); },
                [=](float a) { return MixToWhite(cr, cg, cb, 0.55f, (int)(230.0f * std::pow(1.0f - a, 1.2f))); });
            if (g_StrikerSeen && g_FrameNo - g_StrikerFrame <= 3)
                d->AddCircleFilled(ImVec2(g_StrikerX, g_StrikerY), strikerR * 0.55f * pulse, Rgba(cr, cg, cb, 70), 20);
        }
    } else if (!trail) {
        g_Trail.clear();
    }

    // ---- particles: embers, glitter, smoke, fireflies, sparks ----
    const uint32_t pk = (uint32_t)g_PocketRgb.load();
    for (size_t i = 0; i < g_Sparks.size();) {
        Spark& s = g_Sparks[i];
        uint32_t rgb = s.type >= 3 ? s.rgb : (s.type == 2 ? trail : pk);
        s.life += dt;
        if (!rgb || s.life >= s.maxLife) { g_Sparks.erase(g_Sparks.begin() + i); continue; }
        const float k = s.life / s.maxLife;
        int pr = (rgb >> 16) & 0xFF, pg = (rgb >> 8) & 0xFF, pb = rgb & 0xFF;
        if (s.type == 1) {
            d->AddCircle(ImVec2(s.x, s.y), s.r + k * 40.0f * sc, Rgba(pr, pg, pb, (int)(220.0f * (1.0f - k))), 24, 3.0f * sc);
        } else if (s.type == 4) {                              // smoke puff: grows and fades
            s.x += s.vx * dt; s.y += s.vy * dt; s.vx *= 0.97f; s.vy *= 0.97f;
            GlowDisc(d, s.x, s.y, s.r * (1.0f + 0.9f * k), pr, pg, pb, 150.0f * (1.0f - k));
        } else if (s.type == 3 || s.type == 5 || s.type == 6) { // glowing dots
            s.x += s.vx * dt; s.y += s.vy * dt;
            const float drag = s.type == 6 ? 0.93f : 0.985f;
            s.vx *= drag; s.vy *= drag;
            const float tw = s.type == 6 ? 1.0f : 0.55f + 0.45f * std::sin(s.life * (s.type == 3 ? 18.0f : 9.0f) + s.ph);
            if (s.type == 3) { pr = MixI(pr, 255, 0.0f); pg = MixI(pg, 120, k * 0.8f); pb = MixI(pb, 30, k * 0.8f); }
            const float al = (1.0f - k) * tw;
            d->AddCircleFilled(ImVec2(s.x, s.y), s.r * 2.4f, Rgba(pr, pg, pb, (int)(55.0f * al)), 10);
            d->AddCircleFilled(ImVec2(s.x, s.y), s.r, Rgba(std::min(255, pr + 40), std::min(255, pg + 40), std::min(255, pb + 40), (int)(245.0f * al)), 8);
        } else {
            s.x += s.vx * dt; s.y += s.vy * dt; s.vx *= 0.96f; s.vy *= 0.96f;
            const ImU32 col = s.type == 2 ? MixToWhite(pr, pg, pb, 0.5f, (int)(230.0f * (1.0f - k))) : Rgba(pr, pg, pb, (int)(255.0f * (1.0f - k)));
            d->AddCircleFilled(ImVec2(s.x, s.y), s.r * (1.0f - 0.6f * k), col, 8);
        }
        ++i;
    }

    // ---- pocket effects ----
    const int pstyle = g_PocketStyle.load();
    if (!pstyle && g_PocketFx.empty() == false) g_PocketFx.clear();
    const float pr0 = 0.042f * W * (0.75f + 0.05f * (float)g_PocketLevel.load());
    static const float durs[4] = {0.0f, 1.4f, 1.3f, 1.8f};
    for (size_t i = 0; i < g_PocketFx.size();) {
        PocketFx& f = g_PocketFx[i];
        f.t += dt;
        if (f.style < 1 || f.style > 3 || f.t >= durs[f.style]) { g_PocketFx.erase(g_PocketFx.begin() + i); continue; }
        DrawPocketFx(d, f, pr0, sc, tNow);
        ++i;
    }
}

static EGLBoolean (*old_eglSwapBuffers)(EGLDisplay dpy, EGLSurface surface) = nullptr;
static EGLBoolean hook_eglSwapBuffers(EGLDisplay dpy, EGLSurface surface) {
    if (dpy != EGL_NO_DISPLAY && surface != EGL_NO_SURFACE && eglGetCurrentContext() != EGL_NO_CONTEXT) {
        eglQuerySurface(dpy, surface, EGL_WIDTH, &g_ScreenWidth);
        eglQuerySurface(dpy, surface, EGL_HEIGHT, &g_ScreenHeight);
        if (g_ScreenWidth > 0 && g_ScreenHeight > 0) {
            if (!g_ImGuiInitialized) InitImGui();
            if (g_ImGuiInitialized) {
                ImGuiIO& io = ImGui::GetIO();
                io.DisplaySize = ImVec2((float)g_ScreenWidth, (float)g_ScreenHeight);
                io.DisplayFramebufferScale = ImVec2(1.0f, 1.0f);

                ImGui_ImplOpenGL3_NewFrame();
                ImGui_ImplAndroid_NewFrame(g_ScreenWidth, g_ScreenHeight);
                ImGui::NewFrame();

                g_FgDraw = ImGui::GetForegroundDrawList();
                if (g_CoreLoaded && g_Core.initialized && g_Core.onFrame) {
                    ++g_FrameNo;
                    bool touching = io.MouseDown[0] || io.MouseDown[1] || io.MouseDown[2] || io.MouseClicked[0] ||
                                    io.MouseDelta.x != 0.0f || io.MouseDelta.y != 0.0f;
                    int refresh = g_Refresh.load();
                    if (refresh < 1) refresh = 1;
                    // While the core's lines are on screen and nobody is touching, run the core only every Nth
                    // frame and show the previous frame's shapes again in between.
                    bool replayOnly = MOD_CORE_FRAME_SKIP && refresh > 1 && !g_Rec.empty() && !touching &&
                                      (g_FrameNo % (unsigned)refresh) != 0;
                    if (!replayOnly) {
                        ++g_CoreFrame;
                        g_Rec.clear();
                        g_Recording = true;
                        g_Core.onFrame((float)g_ScreenWidth, (float)g_ScreenHeight);
                        g_Recording = false;
                        ProcessColours();
                        static int sampleWait = 0;
                        if (sampleWait > 0) --sampleWait;
                        if (!g_SampleQueue.empty() && sampleWait == 0) {
                            SampleBatch();      // before our overlay is drawn, so only the game picture is read
                            sampleWait = 2;
                        }
                    }
                    ReplayRecorded();
                }
                DrawEffects();
                g_FgDraw = nullptr;

                ImGui::Render();
                // Nothing drawn this frame -> skip the OpenGL state backup/restore completely
                ImDrawData* drawData = ImGui::GetDrawData();
                if (drawData && drawData->TotalVtxCount > 0) {
                    ImGui_ImplOpenGL3_RenderDrawData(drawData);
                }
            }
        }
    }
    if (old_eglSwapBuffers) {
        return old_eglSwapBuffers(dpy, surface);
    }
    return eglSwapBuffers(dpy, surface);
}

static void* egl_hook_thread(void*) {
    if (EnsureCoreBootstrapped() && g_Core.startHooks) {
        g_Core.startHooks();
    }
    do {
        sleep(1);
    } while (!isLibraryLoaded(OBFUSCATE(MOD_TARGET_GAME_LIB)));

#if defined(__aarch64__) || defined(__arm__)
    void* eglLib = dlopen("libEGL.so", RTLD_NOW);
    void* eglSym = eglLib ? dlsym(eglLib, "eglSwapBuffers") : nullptr;
    if (eglSym) {
        A64HookFunction(eglSym, (void*)hook_eglSwapBuffers, (void**)&old_eglSwapBuffers);
    }
#endif
    return nullptr;
}

static jboolean JniIsGameLibLoaded(JNIEnv*, jobject) {
    return (EnsureCoreBootstrapped() && g_Core.isGameLibLoaded && g_Core.isGameLibLoaded()) ? JNI_TRUE : JNI_FALSE;
}
static jstring JniCheckKey(JNIEnv* env, jobject, jobject context, jstring userKey) {
    return CheckCrmKey(env, context, userKey, false);
}
static jstring JniRenewKey(JNIEnv* env, jobject, jobject context) {
    return CheckCrmKey(env, context, nullptr, true);
}
static jstring JniGetAuthEndpoint(JNIEnv* env, jclass) {
    return env->NewStringUTF(OBFUSCATE(MOD_PANEL_URL));
}
static jboolean JniIsKeyAuthenticated(JNIEnv*, jobject) {
    return (EnsureCoreBootstrapped() && g_Core.isKeyAuthenticated && g_Core.isKeyAuthenticated()) ? JNI_TRUE : JNI_FALSE;
}
static jboolean JniIsLoginEnabled(JNIEnv*, jobject) {
    return MOD_LOGIN_ENABLED ? JNI_TRUE : JNI_FALSE;
}
static void JniSetFreeMode(JNIEnv*, jobject, jboolean freeMode) {
    if (EnsureCoreBootstrapped() && g_Core.setFreeMode) {
        g_Core.setFreeMode(freeMode ? 1 : 0);
    }
}
static jbyteArray JniGetFxThumb(JNIEnv* env, jobject, jint slot) {
    if (slot < 0 || slot >= FX_COUNT) return nullptr;
    const jsize n = (jsize)FX_PNGS[slot].size;
    jbyteArray arr = env->NewByteArray(n);
    if (arr) env->SetByteArrayRegion(arr, 0, n, reinterpret_cast<const jbyte*>(FX_PNGS[slot].data));
    return arr;
}

static jobject JniGetMazLoader(JNIEnv* env, jobject) {
    return MazKeyLoaderRef(env);
}

static jstring JniGetExpiryDate(JNIEnv* env, jobject) {
    char buf[128]{};
    if (EnsureCoreBootstrapped() && g_Core.getInfo) g_Core.getInfo(buf, sizeof(buf), nullptr, 0, nullptr, 0, nullptr, 0);
    return AuthLabel(env, buf[0] ? buf : (!MOD_LOGIN_ENABLED ? MOD_FREE_EXPIRY_TEXT : ""));
}
static jstring JniGetModStatus(JNIEnv* env, jobject) {
    char buf[128]{};
    if (EnsureCoreBootstrapped() && g_Core.getInfo) g_Core.getInfo(nullptr, 0, buf, sizeof(buf), nullptr, 0, nullptr, 0);
    return AuthLabel(env, buf[0] ? buf : MOD_FREE_STATUS);
}
static jstring JniGetModCredit(JNIEnv* env, jobject) {
    char buf[128]{};
    if (EnsureCoreBootstrapped() && g_Core.getInfo) g_Core.getInfo(nullptr, 0, nullptr, 0, buf, sizeof(buf), nullptr, 0);
    return AuthLabel(env, buf[0] ? buf : MOD_CREDIT);
}
static jstring JniGetModName(JNIEnv* env, jobject) {
    char buf[128]{};
    if (EnsureCoreBootstrapped() && g_Core.getInfo) g_Core.getInfo(nullptr, 0, nullptr, 0, nullptr, 0, buf, sizeof(buf));
    return AuthLabel(env, buf[0] ? buf : MOD_NAME);
}
static jstring JniGetModSubtitle(JNIEnv* env, jobject) {
    return AuthLabel(env, OBFUSCATE(MOD_SUBTITLE));
}
static jstring JniGetTelegramHandle(JNIEnv* env, jobject) {
    return AuthLabel(env, OBFUSCATE(MOD_TELEGRAM_HANDLE));
}
static jstring JniGetTelegramUrl(JNIEnv* env, jobject) {
    return AuthLabel(env, OBFUSCATE(MOD_TELEGRAM_CHANNEL));
}
static jstring JniGetBuyKeyUrl(JNIEnv* env, jobject) {
    return AuthLabel(env, OBFUSCATE(MOD_BUY_KEY_URL));
}
static jstring JniGetFreeKeyUrl(JNIEnv* env, jobject) {
    return AuthLabel(env, OBFUSCATE(MOD_FREE_KEY_URL));
}
static jstring JniGetLoginTitle(JNIEnv* env, jobject) {
    return AuthLabel(env, OBFUSCATE(MOD_LOGIN_TITLE));
}
static jstring JniGetLoginBanner(JNIEnv* env, jobject) {
    return AuthLabel(env, OBFUSCATE(MOD_LOGIN_BANNER));
}
static jstring JniGetStatusBadge(JNIEnv* env, jobject) {
    return AuthLabel(env, MOD_LOGIN_ENABLED ? OBFUSCATE(MOD_STATUS_BADGE_ONLINE) : OBFUSCATE(MOD_STATUS_BADGE_FREE));
}

static jobjectArray JniGetFeatureList(JNIEnv* env, jobject context) {
    MakeToast(env, context, OBFUSCATE(MOD_LOADED_TOAST), Toast::LENGTH_LONG);
    const char* features[] = {
        OBFUSCATE("Global_19_Toggle_Auto Queue"),
        OBFUSCATE("Tab_Visuals"),
        OBFUSCATE("TabAdd_True_1_Toggle_Show Prediction"),
        OBFUSCATE("TabAdd_28_SeekBar_Line Thickness_1_10_3"),
        OBFUSCATE("TabAdd_True_2_Toggle_Highlight Pockets"),
        OBFUSCATE("TabAdd_True_18_Toggle_Freeze Shot Lines"),
        OBFUSCATE("Tab_Custom"),
        OBFUSCATE("TabAdd_True_35_Toggle_Smart Line Colours"),
        OBFUSCATE("TabAdd_29_ChoiceGrid_My Pucks Are_Select side,Black,White_1"),
        OBFUSCATE("TabAdd_30_ColorGrid_Striker Colour_Select colour,White,Black,Yellow,Red,Cyan,Green,Blue,Orange,Pink,Purple_1_#FFFFFF,#9A9A9A,#FFD400,#FF2222,#00E5FF,#22DD55,#2F6BFF,#FF8A00,#FF5FB5,#A24BFF"),
        OBFUSCATE("TabAdd_31_ColorGrid_My Pucks Colour_Select colour,White,Black,Yellow,Red,Cyan,Green,Blue,Orange,Pink,Purple_2_#FFFFFF,#9A9A9A,#FFD400,#FF2222,#00E5FF,#22DD55,#2F6BFF,#FF8A00,#FF5FB5,#A24BFF"),
        OBFUSCATE("TabAdd_32_ColorGrid_Opponent Pucks Colour_Select colour,White,Black,Yellow,Red,Cyan,Green,Blue,Orange,Pink,Purple_3_#FFFFFF,#9A9A9A,#FFD400,#FF2222,#00E5FF,#22DD55,#2F6BFF,#FF8A00,#FF5FB5,#A24BFF"),
        OBFUSCATE("TabAdd_33_ColorGrid_Queen Colour_Select colour,White,Black,Yellow,Red,Cyan,Green,Blue,Orange,Pink,Purple_4_#FFFFFF,#9A9A9A,#FFD400,#FF2222,#00E5FF,#22DD55,#2F6BFF,#FF8A00,#FF5FB5,#A24BFF"),
        OBFUSCATE("TabAdd_34_SeekBar_Prediction Refresh_1_4_1"),
        OBFUSCATE("Tab_Play"),
        OBFUSCATE("TabAdd_True_5_Toggle_Auto Aim Target"),
        OBFUSCATE("TabAdd_13_NativeSpinner_Autoplay_Off,V1 | Fast,V2 | Natural,V3 | 360 Scan"),
        OBFUSCATE("TabAdd_16_NativeSpinner_Clean Table_Off,Own Pucks,Aggressive"),
        OBFUSCATE("TabAdd_14_SeekBar_Scanner Depth_1_5_5"),
        OBFUSCATE("TabAdd_15_SeekBar_Shot Force_5_100_60"),
        OBFUSCATE("Tab_Queue"),
        OBFUSCATE("TabAdd_27_ChoiceGrid_Queue Style_Select style,Fast,Human_1"),
        OBFUSCATE("TabAdd_20_Spinner_Game Mode_Select mode,Disc Pool,Free Style,Carrom Pool"),
        OBFUSCATE("TabAdd_22_ChoiceGrid_Table Price_Select price,200,500,2.6K,4K,5.5K,11K,27K,55K,140K,170K,280K,580K,Highest affordable"),
        OBFUSCATE("TabAdd_22_Status_Status"),
        OBFUSCATE("TabAdd_RichTextView_Matches use coins. Highest affordable may use most of your balance."),
        OBFUSCATE("Tab_Extras"),
        OBFUSCATE("TabAdd_24_ColorGrid_Target Colour_Select colour,Yellow,Red,Cyan_0_#F2D64B,#F26B74,#58D5DA"),
        OBFUSCATE("TabAdd_25_Button_Play Shot"),
        OBFUSCATE("TabAdd_26_Button_Cancel"),
        OBFUSCATE("TabAdd_24_Status_Status"),
        OBFUSCATE("TabAdd_RichTextView_One shot may use one ticket."),
        OBFUSCATE("TabAdd_True_11_Toggle_No Ads"),
        OBFUSCATE("Tab_Effects"),
        OBFUSCATE("TabAdd_44_EffectPick_Trail Style_0_Verdant,Burst,Wanderlust"),
        OBFUSCATE("TabAdd_39_SeekBar_Trail Length_1_10_5"),
        OBFUSCATE("TabAdd_38_TrailColor_Custom Trail Colour"),
        OBFUSCATE("TabAdd_45_EffectPick_Pocket Effect_3_Jade Echo,Mystic,Spectral"),
        OBFUSCATE("TabAdd_41_SeekBar_Pocket Effect Size_1_10_5"),
        OBFUSCATE("TabAdd_40_TrailColor_Custom Spark Colour"),
    };
    const int total = (int)(sizeof(features) / sizeof(features[0]));
    jobjectArray ret = env->NewObjectArray(total, env->FindClass(OBFUSCATE("java/lang/String")), env->NewStringUTF(""));
    for (int i = 0; i < total; i++) {
        env->SetObjectArrayElement(ret, i, env->NewStringUTF(features[i]));
    }
    return ret;
}

static void JniChanges(JNIEnv*, jclass, jobject, jint featNum, jstring, jint value, jboolean boolean, jstring) {
    if (ModOwnsFeature(featNum)) {
        ModSetFeature(featNum, value, boolean != 0);
        return;
    }
    if (EnsureCoreBootstrapped() && g_Core.onChange) {
        g_Core.onChange(featNum, value, boolean ? 1 : 0);
    }
}

static jstring JniGetFeatureStatus(JNIEnv* env, jobject, jint feature) {
    char buf[256]{};
    if (EnsureCoreBootstrapped() && g_Core.getFeatureStatus) {
        g_Core.getFeatureStatus(feature, buf, sizeof(buf));
    }
    return env->NewStringUTF(buf);
}

static jint JniGetFeatureValue(JNIEnv*, jobject, jint feature) {
    if (ModOwnsFeature(feature)) return ModGetFeature(feature);
    if (EnsureCoreBootstrapped() && g_Core.getFeatureValue) {
        return g_Core.getFeatureValue(feature);
    }
    return 0;
}

static void JniStartGameEngine(JNIEnv*, jobject) {
    if (EnsureCoreBootstrapped() && g_Core.startHooks) {
        g_Core.startHooks();
    }
}

} // namespace

__attribute__((constructor))
void lib_main() {
    static std::atomic<bool> started{false};
    if (!started.exchange(true)) {
        pthread_t ptid;
        pthread_create(&ptid, nullptr, egl_hook_thread, nullptr);
    }
}

extern "C" {

JNIEXPORT jstring JNICALL Java_com_easyvictory_mods_CrmAuth_nativeGetAuthEndpoint(JNIEnv* env, jclass) {
    return env->NewStringUTF(OBFUSCATE(MOD_PANEL_URL));
}

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    JNIEnv* globalEnv = nullptr;
    if (vm->GetEnv((void**)&globalEnv, JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;

    if (!EnsureCoreBootstrapped()) {
        return JNI_ERR;
    }
    //GoToHellxD | @HwMods
    jclass c = globalEnv->FindClass(OBFUSCATE("com/easyvictory/mods/Menu"));
    if (c != nullptr) {
        static const JNINativeMethod menuMethods[] = {
            {OBFUSCATE("setTitleText"),       OBFUSCATE("(Landroid/widget/TextView;)V"), reinterpret_cast<void*>(setTitleText)},
            {OBFUSCATE("setHeadingText"),     OBFUSCATE("(Landroid/widget/TextView;)V"), reinterpret_cast<void*>(setHeadingText)},
            {OBFUSCATE("Icon"),               OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(Icon)},
            {OBFUSCATE("IconWebViewData"),    OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(IconWebViewData)},
            {OBFUSCATE("getFeatureList"),     OBFUSCATE("()[Ljava/lang/String;"),        reinterpret_cast<void*>(JniGetFeatureList)},
            {OBFUSCATE("getFeatureStatus"),   OBFUSCATE("(I)Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetFeatureStatus)},
            {OBFUSCATE("getFeatureValue"),    OBFUSCATE("(I)I"),                         reinterpret_cast<void*>(JniGetFeatureValue)},
            {OBFUSCATE("settingsList"),       OBFUSCATE("()[Ljava/lang/String;"),        reinterpret_cast<void*>(settingsList)},
            {OBFUSCATE("isGameLibLoaded"),    OBFUSCATE("()Z"),                          reinterpret_cast<void*>(JniIsGameLibLoaded)},
            {OBFUSCATE("nativeCheckKey"),     OBFUSCATE("(Landroid/content/Context;Ljava/lang/String;)Ljava/lang/String;"), reinterpret_cast<void*>(JniCheckKey)},
            {OBFUSCATE("nativeRenewKey"),     OBFUSCATE("(Landroid/content/Context;)Ljava/lang/String;"), reinterpret_cast<void*>(JniRenewKey)},
            {OBFUSCATE("isKeyAuthenticated"), OBFUSCATE("()Z"),                          reinterpret_cast<void*>(JniIsKeyAuthenticated)},
            {OBFUSCATE("isLoginEnabled"),     OBFUSCATE("()Z"),                          reinterpret_cast<void*>(JniIsLoginEnabled)},
            {OBFUSCATE("getExpiryDate"),      OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetExpiryDate)},
            {OBFUSCATE("getMazLoader"),       OBFUSCATE("()Ljava/lang/ClassLoader;"),    reinterpret_cast<void*>(JniGetMazLoader)},
            {OBFUSCATE("getFxThumb"),         OBFUSCATE("(I)[B"),                        reinterpret_cast<void*>(JniGetFxThumb)},
            {OBFUSCATE("getModStatus"),       OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetModStatus)},
            {OBFUSCATE("getModCredit"),       OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetModCredit)},
            {OBFUSCATE("getModName"),         OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetModName)},
            {OBFUSCATE("getModSubtitle"),     OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetModSubtitle)},
            {OBFUSCATE("getTelegramHandle"),  OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetTelegramHandle)},
            {OBFUSCATE("getTelegramUrl"),     OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetTelegramUrl)},
            {OBFUSCATE("getBuyKeyUrl"),       OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetBuyKeyUrl)},
            {OBFUSCATE("getFreeKeyUrl"),      OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetFreeKeyUrl)},
            {OBFUSCATE("getLoginTitle"),      OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetLoginTitle)},
            {OBFUSCATE("getLoginBanner"),     OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetLoginBanner)},
            {OBFUSCATE("getStatusBadge"),     OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetStatusBadge)},
            {OBFUSCATE("nativeSetFreeMode"),  OBFUSCATE("(Z)V"),                         reinterpret_cast<void*>(JniSetFreeMode)},
        };
        if (globalEnv->RegisterNatives(c, menuMethods, sizeof(menuMethods) / sizeof(JNINativeMethod)) != JNI_OK) return JNI_ERR;
        globalEnv->DeleteLocalRef(c);
    } else return JNI_ERR;

    jclass pref = globalEnv->FindClass(OBFUSCATE("com/easyvictory/mods/Preferences"));
    if (pref != nullptr) {
        static const JNINativeMethod prefMethods[] = {
            {OBFUSCATE("Changes"), OBFUSCATE("(Landroid/content/Context;ILjava/lang/String;IZLjava/lang/String;)V"), reinterpret_cast<void*>(JniChanges)},
        };
        if (globalEnv->RegisterNatives(pref, prefMethods, sizeof(prefMethods) / sizeof(JNINativeMethod)) != JNI_OK) return JNI_ERR;
        globalEnv->DeleteLocalRef(pref);
    } else return JNI_ERR;

    jclass authCls = globalEnv->FindClass(OBFUSCATE("com/easyvictory/mods/CrmAuth"));
    if (authCls != nullptr) {
        static const JNINativeMethod authMethods[] = {
            {OBFUSCATE("nativeGetAuthEndpoint"), OBFUSCATE("()Ljava/lang/String;"), reinterpret_cast<void*>(JniGetAuthEndpoint)},
        };
        if (globalEnv->RegisterNatives(authCls, authMethods, sizeof(authMethods) / sizeof(JNINativeMethod)) != JNI_OK) {
            globalEnv->ExceptionClear();
        }
        globalEnv->DeleteLocalRef(authCls);
    } else {
        globalEnv->ExceptionClear();
    }

    jclass bridgeCls = globalEnv->FindClass(OBFUSCATE("com/easyvictory/mods/CrmExternalMenu$Bridge"));
    if (bridgeCls != nullptr) {
        static const JNINativeMethod bridgeMethods[] = {
            {OBFUSCATE("nativeStartGameEngine"), OBFUSCATE("()V"),                       reinterpret_cast<void*>(JniStartGameEngine)},
            {OBFUSCATE("setTitleText"),          OBFUSCATE("(Landroid/widget/TextView;)V"), reinterpret_cast<void*>(setTitleText)},
            {OBFUSCATE("setHeadingText"),        OBFUSCATE("(Landroid/widget/TextView;)V"), reinterpret_cast<void*>(setHeadingText)},
            {OBFUSCATE("Icon"),                  OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(Icon)},
            {OBFUSCATE("IconWebViewData"),       OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(IconWebViewData)},
            {OBFUSCATE("getFeatureList"),        OBFUSCATE("()[Ljava/lang/String;"),        reinterpret_cast<void*>(JniGetFeatureList)},
            {OBFUSCATE("settingsList"),          OBFUSCATE("()[Ljava/lang/String;"),        reinterpret_cast<void*>(settingsList)},
            {OBFUSCATE("getFeatureStatus"),      OBFUSCATE("(I)Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetFeatureStatus)},
            {OBFUSCATE("getFeatureValue"),       OBFUSCATE("(I)I"),                         reinterpret_cast<void*>(JniGetFeatureValue)},
            {OBFUSCATE("isGameLibLoaded"),       OBFUSCATE("()Z"),                          reinterpret_cast<void*>(JniIsGameLibLoaded)},
            {OBFUSCATE("nativeCheckKey"),        OBFUSCATE("(Landroid/content/Context;Ljava/lang/String;)Ljava/lang/String;"), reinterpret_cast<void*>(JniCheckKey)},
            {OBFUSCATE("nativeRenewKey"),        OBFUSCATE("(Landroid/content/Context;)Ljava/lang/String;"), reinterpret_cast<void*>(JniRenewKey)},
            {OBFUSCATE("isKeyAuthenticated"),    OBFUSCATE("()Z"),                          reinterpret_cast<void*>(JniIsKeyAuthenticated)},
            {OBFUSCATE("isLoginEnabled"),        OBFUSCATE("()Z"),                          reinterpret_cast<void*>(JniIsLoginEnabled)},
            {OBFUSCATE("getExpiryDate"),         OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetExpiryDate)},
            {OBFUSCATE("getModStatus"),          OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetModStatus)},
            {OBFUSCATE("getModCredit"),          OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetModCredit)},
            {OBFUSCATE("getModName"),            OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetModName)},
            {OBFUSCATE("getModSubtitle"),        OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetModSubtitle)},
            {OBFUSCATE("getTelegramHandle"),     OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetTelegramHandle)},
            {OBFUSCATE("getTelegramUrl"),        OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetTelegramUrl)},
            {OBFUSCATE("getBuyKeyUrl"),          OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetBuyKeyUrl)},
            {OBFUSCATE("getFreeKeyUrl"),         OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetFreeKeyUrl)},
            {OBFUSCATE("getLoginTitle"),         OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetLoginTitle)},
            {OBFUSCATE("getLoginBanner"),        OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetLoginBanner)},
            {OBFUSCATE("getStatusBadge"),        OBFUSCATE("()Ljava/lang/String;"),         reinterpret_cast<void*>(JniGetStatusBadge)},
            {OBFUSCATE("nativeSetFreeMode"),     OBFUSCATE("(Z)V"),                         reinterpret_cast<void*>(JniSetFreeMode)},
            {OBFUSCATE("Changes"),               OBFUSCATE("(Landroid/content/Context;ILjava/lang/String;IZLjava/lang/String;)V"), reinterpret_cast<void*>(JniChanges)},
        };
        if (globalEnv->RegisterNatives(bridgeCls, bridgeMethods, sizeof(bridgeMethods) / sizeof(JNINativeMethod)) != JNI_OK) {
            globalEnv->ExceptionClear();
        }
        globalEnv->DeleteLocalRef(bridgeCls);
    } else {
        globalEnv->ExceptionClear();
    }

    // The MAZ launcher already checked the key: it drops a marker file, then the in-game key screen is skipped.
    if (access("/data/data/top.niunaijun.blackbox/files/maz_ok", F_OK) != 0 &&
        access("/data/user/0/top.niunaijun.blackbox/files/maz_ok", F_OK) != 0)
        MazKeyBoot(globalEnv); // MAZ key system lives in this same .so (never throws into the host)

    return JNI_VERSION_1_6;
}

} // extern "C"
