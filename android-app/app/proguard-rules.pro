-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,JavascriptInterface
-keep,includedescriptorclasses class com.duettone.app.data.**$$serializer { *; }
-keepclassmembers class com.duettone.app.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.duettone.app.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepattributes *Annotation*,JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.duettone.app.ui.screens.TerminalJsBridge { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn io.github.rosemoe.sora.**
-keep class io.github.rosemoe.sora.** { *; }
