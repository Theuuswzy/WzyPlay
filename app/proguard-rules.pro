# WzyPlay ProGuard / R8 rules
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,allowobfuscation,allowshrinking interface kotlinx.serialization.KSerializer
-keepclassmembers class com.wzyplay.store.data.** {
    *** Companion;
}
-keep class com.wzyplay.store.data.** { *; }

# Unity Ads
-keepattributes SourceFile,LineNumberTable
-keepattributes JavascriptInterface
-keep class android.webkit.JavascriptInterface { *; }
-keep class com.unity3d.ads.** { *; }
-keep class com.unity3d.services.** { *; }
-dontwarn com.unity3d.services.**
-dontwarn com.google.ar.core.**

# OkHttp / Coil
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**

# Shizuku user service is instantiated by the Shizuku server.
-keep class com.wzyplay.store.platform.ShizukuInstallUserService { *; }
-keep interface com.wzyplay.store.platform.IShizukuInstallService { *; }
