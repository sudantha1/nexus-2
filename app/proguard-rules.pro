# Keep model classes
-keep class com.sudantha1.nexus.model.** { *; }

# Keep future WebView JavaScriptInterface methods
-keepattributes *Annotation*
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Remove debug logs in release build for max performance
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
