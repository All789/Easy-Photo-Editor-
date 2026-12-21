-keep class com.example.model.** { *; }
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-keep class androidx.camera.** { *; }
-dontwarn androidx.camera.**
-dontwarn javax.annotation.**
-dontwarn org.checkerframework.**
-dontwarn com.google.errorprone.**
-keep public class com.google.android.gms.ads.** { public *; }
-dontwarn com.google.android.gms.ads.**
-keep class com.google.android.ump.** { *; }
-dontwarn com.google.android.ump.**
-keep class com.google.android.play.core.hsdp.** { *; }
-dontwarn com.google.android.play.core.hsdp.**

# Prevent R8 full mode from stripping Room/WorkManager classes created via reflection at app startup
-keep class * extends androidx.room.RoomDatabase {
    <init>();
    *;
}
-keep class androidx.work.impl.WorkDatabase_Impl {
    <init>();
    *;
}
-keep class * implements androidx.startup.Initializer {
    <init>();
    *;
}
-keep class androidx.work.impl.utils.ForceStopRunnable$BroadcastReceiver { *; }
-keep class androidx.work.impl.background.** { *; }
-keep class androidx.work.impl.diagnostics.DiagnosticsReceiver { *; }
-dontwarn androidx.work.**
-dontwarn androidx.room.**

# Keep ViewModels instantiated by AndroidViewModelFactory / reflection
-keep class com.example.viewmodel.** {
    public <init>(...);
}

