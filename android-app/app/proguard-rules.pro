-keep class com.darkboyjyoti.opencode.data.** { *; }
-keep class com.darkboyjyoti.opencode.assist.** { *; }
-keep class com.darkboyjyoti.opencode.widget.** { *; }
-keep class com.darkboyjyoti.opencode.shizuku.** { *; }
-keep class rikka.shizuku.** { *; }
-keepattributes *Annotation*,JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.darkboyjyoti.opencode.ui.screens.TerminalJsBridge { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
