package com.android.wm.shell.shared.bubbles;

/** Stand-in for WM Shell bubbles flag helper (platform-only). */
public final class BubbleAnythingFlagHelper {
    private BubbleAnythingFlagHelper() {}

    public static boolean enableCreateAnyBubble() { return false; }
}
