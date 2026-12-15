# Strip all logging from release builds so stream URLs (which carry the
# Xtream username and password in their path) never reach logcat.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
    public static boolean isLoggable(...);
}
-assumenosideeffects class androidx.media3.common.util.Log {
    public static void d(...);
    public static void i(...);
    public static void w(...);
    public static void e(...);
}

# OkHttp / Okio
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
