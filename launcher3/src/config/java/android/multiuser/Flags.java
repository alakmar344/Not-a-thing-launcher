package android.multiuser;

/** Stand-in for platform multiuser aconfig flags (all off for third-party home apps). */
public final class Flags {
    private Flags() {}

    public static boolean enableMovingContentIntoPrivateSpace() { return false; }
}
