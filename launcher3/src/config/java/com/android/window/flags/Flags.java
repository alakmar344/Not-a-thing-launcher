package com.android.window.flags;

/** Stand-in for the window manager aconfig flags (platform-only). */
public final class Flags {
    private Flags() {}

    public static boolean enableDesktopWindowingMode() { return false; }
    public static boolean enableNonDefaultDisplaySplit() { return false; }
    public static boolean showHomeBehindDesktop() { return false; }
}
