# Snag release keep rules (R8).

# --- Snag + UniFFI generated Kotlin bindings (JNA + reflection) ---
-keep class dev.snag.app.** { *; }
-keep class dev.snag.core.** { *; }
-keep interface dev.snag.core.** { *; }
-keep class * implements dev.snag.core.DownloadObserver { *; }

# --- JNA ---
-keep class com.sun.jna.** { *; }
-keep class * extends com.sun.jna.Structure { *; }
-keep class * implements com.sun.jna.Library { *; }
-keep class * implements com.sun.jna.Callback { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
-dontwarn java.awt.**
-dontwarn com.sun.jna.**

# --- WorkManager instantiates workers by reflection ---
-keep class * extends androidx.work.ListenableWorker {
    public <init>(...);
}

# --- Optional dependencies that libraries reference but Snag doesn't ship ---
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn kotlinx.coroutines.**
-dontwarn okhttp3.internal.platform.**
