package com.android.systemui.shared;

/** Stand-in for SystemUI shared aconfig flags (platform-only). */
public final class Flags {
    private Flags() {}

    public static boolean extendibleThemeManager() { return false; }
    public static boolean notificationDotContrastBorder() { return false; }
    public static boolean newCustomizationPickerUi() { return false; }
}
