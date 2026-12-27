// MAZ_MODZ key system loader, merged into libCrash.so (was libmazkey.so).
#include "MazKeyLoader.h"
#include "MazPayload.h"

#define CHK() do { if (env->ExceptionCheck()) { env->ExceptionClear(); return false; } } while (0)
#define NEED(x) do { if (!(x)) { CHK(); return false; } } while (0)

static bool g_done = false;
static jobject g_loader = nullptr;

static jbyteArray MakeBytes(JNIEnv* env, const unsigned char* p, unsigned int n) {
    jbyteArray a = env->NewByteArray((jsize)n);
    if (!a) { env->ExceptionClear(); return nullptr; }
    env->SetByteArrayRegion(a, 0, (jsize)n, (const jbyte*)p);
    if (env->ExceptionCheck()) { env->ExceptionClear(); return nullptr; }
    return a;
}

bool MazKeyBoot(JNIEnv* env) {
    if (g_done || !env) return false;
    g_done = true;

    // The key system classes are already in the app's dex: they start themselves, do nothing here.
    jclass probe = env->FindClass("com/maz/keyauth/MazBoot");
    if (probe) { env->DeleteLocalRef(probe); return true; }
    env->ExceptionClear();

    jclass cl = env->FindClass("java/lang/ClassLoader");
    NEED(cl);
    jmethodID getSys = env->GetStaticMethodID(cl, "getSystemClassLoader", "()Ljava/lang/ClassLoader;");
    NEED(getSys);
    jobject parent = env->CallStaticObjectMethod(cl, getSys);
    CHK();
    NEED(parent);

    jclass ver = env->FindClass("android/os/Build$VERSION");
    NEED(ver);
    jfieldID sdkF = env->GetStaticFieldID(ver, "SDK_INT", "I");
    NEED(sdkF);
    jint sdk = env->GetStaticIntField(ver, sdkF);

    jbyteArray dex = MakeBytes(env, MAZ_DEX, MAZ_DEX_LEN);
    NEED(dex);
    jobject loader = nullptr;

    if (sdk >= 26) {
        jclass bb = env->FindClass("java/nio/ByteBuffer");
        NEED(bb);
        jmethodID wrap = env->GetStaticMethodID(bb, "wrap", "([B)Ljava/nio/ByteBuffer;");
        NEED(wrap);
        jobject buf = env->CallStaticObjectMethod(bb, wrap, dex);
        CHK();
        NEED(buf);
        jclass imc = env->FindClass("dalvik/system/InMemoryDexClassLoader");
        NEED(imc);
        jmethodID ctor = env->GetMethodID(imc, "<init>", "(Ljava/nio/ByteBuffer;Ljava/lang/ClassLoader;)V");
        NEED(ctor);
        loader = env->NewObject(imc, ctor, buf, parent);
        CHK();
    } else {
        // API 21-25: write the dex to the temp dir and use DexClassLoader
        jclass sys = env->FindClass("java/lang/System");
        NEED(sys);
        jmethodID getProp = env->GetStaticMethodID(sys, "getProperty", "(Ljava/lang/String;)Ljava/lang/String;");
        NEED(getProp);
        jstring key = env->NewStringUTF("java.io.tmpdir");
        NEED(key);
        jstring dir = (jstring)env->CallStaticObjectMethod(sys, getProp, key);
        CHK();
        NEED(dir);
        jclass fc = env->FindClass("java/io/File");
        NEED(fc);
        jmethodID fctor = env->GetMethodID(fc, "<init>", "(Ljava/lang/String;Ljava/lang/String;)V");
        NEED(fctor);
        jstring name = env->NewStringUTF("maz_boot.dex");
        NEED(name);
        jobject file = env->NewObject(fc, fctor, dir, name);
        CHK();
        NEED(file);
        jclass fos = env->FindClass("java/io/FileOutputStream");
        NEED(fos);
        jmethodID sctor = env->GetMethodID(fos, "<init>", "(Ljava/io/File;)V");
        NEED(sctor);
        jobject os = env->NewObject(fos, sctor, file);
        CHK();
        NEED(os);
        jmethodID write = env->GetMethodID(fos, "write", "([B)V");
        NEED(write);
        env->CallVoidMethod(os, write, dex);
        CHK();
        jmethodID close = env->GetMethodID(fos, "close", "()V");
        NEED(close);
        env->CallVoidMethod(os, close);
        CHK();
        jmethodID absPath = env->GetMethodID(fc, "getAbsolutePath", "()Ljava/lang/String;");
        NEED(absPath);
        jstring path = (jstring)env->CallObjectMethod(file, absPath);
        CHK();
        NEED(path);
        jclass dcl = env->FindClass("dalvik/system/DexClassLoader");
        NEED(dcl);
        jmethodID dctor = env->GetMethodID(dcl, "<init>",
            "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/ClassLoader;)V");
        NEED(dctor);
        loader = env->NewObject(dcl, dctor, path, dir, (jstring)nullptr, parent);
        CHK();
    }
    NEED(loader);
    g_loader = env->NewGlobalRef(loader);

    jmethodID loadClass = env->GetMethodID(cl, "loadClass", "(Ljava/lang/String;)Ljava/lang/Class;");
    NEED(loadClass);
    jstring cname = env->NewStringUTF("com.maz.keyauth.MazBoot");
    NEED(cname);
    jclass boot = (jclass)env->CallObjectMethod(loader, loadClass, cname);
    CHK();
    NEED(boot);
    jmethodID start = env->GetStaticMethodID(boot, "start", "([B)V");
    NEED(start);
    jbyteArray logo = MakeBytes(env, MAZ_LOGO, MAZ_LOGO_LEN);
    NEED(logo);
    env->CallStaticVoidMethod(boot, start, logo);
    CHK();
    return true;
}

jobject MazKeyLoaderRef(JNIEnv* env) {
    return (env && g_loader) ? env->NewLocalRef(g_loader) : nullptr;
}
