-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,JavascriptInterface
-keep,includedescriptorclasses class com.duettone.standalone.data.**$$serializer { *; }
-keepclassmembers class com.duettone.standalone.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.duettone.standalone.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.duettone.standalone.shizuku.** { *; }
-keep class rikka.shizuku.** { *; }
-keepattributes *Annotation*,JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.duettone.standalone.ui.screens.TerminalJsBridge { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn io.github.rosemoe.sora.**
-keep class io.github.rosemoe.sora.** { *; }
