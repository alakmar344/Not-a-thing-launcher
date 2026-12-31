# Keep Shizuku IPC AIDL stubs, stateless UserService, and reflection-launched DebloatActivity.
-keep class com.nothinglauncher.feature.debloat.IDebloatService { *; }
-keep class com.nothinglauncher.feature.debloat.IDebloatService$Stub { *; }
-keep class com.nothinglauncher.feature.debloat.DebloatUserService {
    public <init>();
    public <init>(android.content.Context);
    *;
}
-keep class com.nothinglauncher.feature.debloat.DebloatActivity { *; }
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-dontwarn rikka.shizuku.**
-dontwarn moe.shizuku.**
