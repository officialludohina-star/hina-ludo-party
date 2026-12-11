# ============================================================================
# R8 / ProGuard — poore app ka Kotlin code "chhota + obfuscate" (class/method ke naam a,b,c... ho jate hain).
# Isi se decompile (jadx) karne par code parhna bahut mushkil ho jata hai — yahi asal "modding hard" wali cheez hai
# (sirf .so mein 300 KB nahi). Neeche "keep" rules wo cheezein bachati hain jo naam se dhoondi jati hain (JNI, WebView
# JS bridge, enum, Parcelable) — taake obfuscate hone par app na tootay.
#
# AGAR koi screen release build mein crash kare: logcat mein "ClassNotFound" / "NoSuchMethod" wali line dekhein, us
# class ke liye yahan ek "-keep class <poora.naam> { *; }" line laga dein (ya minify band karne ko build.gradle mein
# isMinifyEnabled = false).
# ============================================================================

# ---- Crash report parhne layak rahe (line number waghaira) ----
-keepattributes *Annotation*, Signature, Exception, InnerClasses, EnclosingMethod
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ---- JNI: native library (appguard.so) class/method naam se dhoondti hai — rename mat karo ----
-keep class com.voiceludo.app.net.AppGuardNative { *; }
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# ---- WebView JS bridge: JavaScript "Android.xxx()" naam se bulati hai ----
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# ---- Enum (valueOf / values naam se) ----
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ---- Parcelable ----
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# ---- Serializable ----
-keepnames class * implements java.io.Serializable
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

# ---- Kotlin ----
-dontwarn kotlin.**
-dontwarn kotlinx.**
-keepclassmembers class kotlin.Metadata { *; }

# ---- OkHttp / Okio (WebSocket + HTTP) ----
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ---- Google Play Integrity + Play Core ----
-keep class com.google.android.play.** { *; }
-dontwarn com.google.android.play.**

# ---- Google Play Billing ----
-keep class com.android.billingclient.** { *; }
-dontwarn com.android.billingclient.**

# ---- SVGAPlayer (admin ki .svga animations) ----
-keep class com.opensource.svgaplayer.** { *; }
-dontwarn com.opensource.svgaplayer.**

# ---- Concentus (Opus audio codec, pure Java) ----
-keep class org.concentus.** { *; }
-dontwarn org.concentus.**

# ---- Coil (image / gif / svg) ----
-dontwarn coil.**

# ---- Background service (manifest se auto-keep hota hai, phir bhi mehfooz) ----
-keep class com.voiceludo.app.audio.VoiceService { *; }

# ---- Google login (Credential Manager) ----
# R8 (isMinifyEnabled = true) Play Services wala provider class hata deta tha (wo reflection se load hota hai) ->
# "getCredentialAsync no provider dependencies found". Ye rules Android ki official docs wale hain.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** {
  *;
}
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class com.google.android.gms.auth.api.identity.** { *; }
-keep class com.google.android.gms.auth.api.signin.** { *; }
-dontwarn androidx.credentials.**
-dontwarn com.google.android.libraries.identity.googleid.**

# ---- SVGA ka protobuf (Wire) — file parse karte waqt classes naam / reflection se ----
-keep class com.squareup.wire.** { *; }
-dontwarn com.squareup.wire.**
-keep class com.opensource.svgaplayer.proto.** { *; }

# ---- Coil SVG (androidsvg) ----
-keep class com.caverock.androidsvg.** { *; }
-dontwarn com.caverock.androidsvg.**

# ---- Firebase / Play services (consumer rules ke ilawa, mehfooz) ----
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**

# ---- App ki Activity / Service / Receiver (manifest) aur WebView client ----
-keep class com.voiceludo.app.MainActivity { *; }
-keep class com.voiceludo.app.ui.common.SafeWebViewClient { *; }
