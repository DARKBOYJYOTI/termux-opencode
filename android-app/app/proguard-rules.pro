-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,JavascriptInterface
-keep,includedescriptorclasses class com.darkboyjyoti.opencode.data.**$$serializer { *; }
-keepclassmembers class com.darkboyjyoti.opencode.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.darkboyjyoti.opencode.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepattributes *Annotation*,JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.darkboyjyoti.opencode.ui.screens.TerminalJsBridge { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn io.github.rosemoe.sora.**
-keep class io.github.rosemoe.sora.** { *; }
