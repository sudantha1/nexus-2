# Keep model & media state classes
-keep class com.sudantha1.nexus.model.** { *; }
-keep class com.sudantha1.nexus.media.MediaState { *; }

# Keep WebView JavaScriptInterface bridge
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
