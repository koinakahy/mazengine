package com.maz.keyauth;

/** Holds resources that the native loader passes in (the logo), because an injected APK has no maz_logo drawable. */
public final class MazAssets {
    private MazAssets() {}

    /** JPEG bytes of the MAZ_MODZ logo, or null. */
    public static volatile byte[] LOGO;
}
