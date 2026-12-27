package com.maz.keyauth;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Entry point used by the native loader (libmazkey.so). It needs no changes in the host app's code:
 * it registers for activity lifecycle events and puts the MAZ_MODZ key login on top of every
 * activity until a valid key is verified in this process.
 */
public final class MazBoot implements Application.ActivityLifecycleCallbacks {

    private static boolean started;
    private static MazBoot instance;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private final Map<Activity, MazKeyOverlay> overlays = new WeakHashMap<Activity, MazKeyOverlay>();
    private MazKeyAuth.KeyInfo verified;

    private MazBoot() {}

    /** Called from native code (JNI_OnLoad). Safe to call from any thread, runs once. */
    public static synchronized void start(byte[] logo) {
        if (started) return;
        started = true;
        MazAssets.LOGO = logo;
        MAIN.post(new Runnable() {
            int tries;
            @Override public void run() {
                try {
                    Application app = currentApplication();
                    if (app == null) {
                        // library was loaded very early (before the Application is bound) -> retry shortly
                        if (++tries < 200) MAIN.postDelayed(this, 100);
                        return;
                    }
                    attach(app);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private static Application currentApplication() throws Exception {
        Class<?> at = Class.forName("android.app.ActivityThread");
        return (Application) at.getMethod("currentApplication").invoke(null);
    }

    private static void attach(Application app) {
        instance = new MazBoot();
        app.registerActivityLifecycleCallbacks(instance);
        instance.scanRunningActivities();
    }

    /** Best effort: if the library was loaded after the first activity already resumed, cover it too. */
    private void scanRunningActivities() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            Field f = at.getDeclaredField("mActivities");
            f.setAccessible(true);
            Map<?, ?> map = (Map<?, ?>) f.get(thread);
            if (map == null) return;
            for (Object rec : map.values()) {
                Class<?> rc = rec.getClass();
                Field af = rc.getDeclaredField("activity");
                af.setAccessible(true);
                Field pf = rc.getDeclaredField("paused");
                pf.setAccessible(true);
                Activity a = (Activity) af.get(rec);
                if (a != null && !pf.getBoolean(rec)) ensure(a);
            }
        } catch (Throwable ignored) {
            // hidden fields not reachable on this Android version: lifecycle callbacks still handle it
        }
    }

    private final MazKeyOverlay.Listener listener = new MazKeyOverlay.Listener() {
        @Override public void onVerified(MazKeyAuth.KeyInfo info) { verified = info; }
        @Override public void onExpired() { verified = null; }
    };

    private void ensure(Activity a) {
        if (a.isFinishing() || a.isDestroyed()) return;
        if (a.getClass().getName().startsWith("com.google.android.gms.")) return; // ads / play services screens

        if (verified != null) {
            if (verified.millisLeft() > 0) return;   // already unlocked in this process
            verified = null;                          // key ran out while the app was in the background
            MazKeyAuth.logout(a);
        }
        if (overlays.containsKey(a)) return;
        try {
            overlays.put(a, MazKeyOverlay.show(a, listener));
        } catch (Throwable ignored) {
        }
    }

    // ---- lifecycle ----------------------------------------------------------
    @Override public void onActivityResumed(Activity a) { ensure(a); }
    @Override public void onActivityDestroyed(Activity a) { overlays.remove(a); }
    @Override public void onActivityCreated(Activity a, Bundle b) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityPaused(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
}
