-keep class com.darkboyjyoti.opencode.data.** { *; }
-keep class com.darkboyjyoti.opencode.assist.** { *; }
-keep class com.darkboyjyoti.opencode.widget.** { *; }
-keepattributes *Annotation*,JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.darkboyjyoti.opencode.ui.screens.TerminalJsBridge { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
