# Launcher3's own keep rules (third_party/aosp/launcher3/proguard.flags) already keep
# com.android.launcher3.** with `allowshrinking,allowoptimization` — the class *names* survive
# (needed because ResourceBasedOverride/CustomWidgetPlugin resolve implementations by name from
# resources/XML) but R8 can still strip unused members and inline/optimize everything else. Those
# rules come in automatically through the :launcher3 module's consumerProguardFiles.
#
# This file used to add a second, plain `-keep class com.android.launcher3.** { *; }` /
# `-keep class com.nothinglauncher.** { *; }` on top. A plain -keep (no allowshrinking/
# allowoptimization) is strictly stronger and wins over the narrower rule above, so it was
# silently cancelling out Launcher3's own optimization-friendly rule for virtually the entire
# app — nothing in either package was actually being shrunk, inlined, or dead-code-eliminated by
# R8. Scoped like AOSP's own rule, R8 does real work again (measured: classes.dex 4.48 MB ->
# 3.16 MB, APK 5.21 MB -> 4.79 MB).
#
# Caveat: `allowshrinking` means R8 *deletes* classes and constructors it can't see used, and it
# can't see uses that only exist as strings in resources. Anything Launcher3 instantiates by name
# needs its own precise rule — see launcher3/consumer-rules.pro (custom widgets) and AOSP's
# ResourceBasedOverride rule — and tools/verify_release_reflection.py checks the real release dex
# for this at the end of every assembleRelease. Without the widget rule, all four Not a Thing
# widgets vanished from release builds while every (unminified) debug test still passed.
-keep,allowshrinking,allowoptimization,allowobfuscation class com.nothinglauncher.** { *; }
-keep interface com.android.systemui.plugins.CustomWidgetPlugin { *; }
-keep,allowshrinking,allowoptimization class com.android.systemui.plugins.** { *; }
# Android 16 removed ResourceBasedOverride; custom widgets are loaded by name via
# NothingPluginManagerWrapper (kept via launcher3/consumer-rules.pro and the NothingWidget rules
# below), and LauncherBridge/NothingLauncher read two Launcher3 private fields reflectively.
-keepnames class * extends com.nothinglauncher.widgets.NothingWidget
-keepclassmembers class * extends com.nothinglauncher.widgets.NothingWidget {
    public <init>(android.content.Context);
}
-keepclassmembers class com.android.launcher3.allapps.search.AppsSearchContainerLayout {
    com.android.launcher3.allapps.search.AllAppsSearchBarController mSearchBarController;
}
-keepclassmembers class com.android.launcher3.allapps.search.AllAppsSearchBarController {
    com.android.launcher3.search.SearchAlgorithm mSearchAlgorithm;
}
-keepclassmembers class com.android.launcher3.Launcher {
    com.android.launcher3.widget.WidgetVisibilityTracker mWidgetVisibilityTracker;
}

# Strip verbose/debug/info logcat calls from release bytecode while retaining w/e/wtf.
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Retain fields reflectively read by protobuf-lite ONLY on classes that survive R8 shaking,
# rather than forcing every unused well-known/logger proto message into classes.dex.
-keepclassmembers,allowobfuscation class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
}

-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# kotlinx.serialization (keeps generated $serializer companions used reflectively on backup/weather models)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.nothinglauncher.**$$serializer { *; }
-keepclassmembers class com.nothinglauncher.** {
    *** Companion;
}
-keepclasseswithmembers class com.nothinglauncher.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp optional platform integrations not shipped on Android
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# exp4j / Room safe annotations
-dontwarn java.lang.management.**

# Shizuku UserService (loaded cross-process by name from UID=2000 Shizuku server)
-keep class com.nothinglauncher.feature.debloat.DebloatUserService {
    public <init>();
    public *;
}
-keep class com.nothinglauncher.feature.debloat.IDebloatService$Stub { *; }

