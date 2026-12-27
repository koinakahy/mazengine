#pragma once
#include <jni.h>

// MAZ_MODZ key system, built into this library (no separate libmazkey.so).
// Call once from JNI_OnLoad. If the app's own dex already has com.maz.keyauth.MazBoot,
// nothing is loaded (the Java side starts itself). Otherwise the key system dex that is
// embedded in this .so is loaded from memory and started.
bool MazKeyBoot(JNIEnv* env);
// Local reference to the class loader that holds the embedded key system (nullptr when the key
// system classes live in the app's own dex, or when loading failed).
jobject MazKeyLoaderRef(JNIEnv* env);
