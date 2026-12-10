package com.voiceludo.app.net

// AppGuardNative — JNI pul native (.so) library "appguard" tak. Asal signature/package check waha C
// code (app/src/main/cpp/appguard.c) mein hai, taake decompiled Kotlin (jadx) mein seedha na dikhe.
// Library load na ho paye (bahut purana build jo abhi tak cmake se nahi bana) to loaded=false rehta
// hai aur AppGate check band maan kar aage badh jata hai — app crash nahi hoti.
object AppGuardNative {
    val loaded: Boolean = runCatching { System.loadLibrary("appguard") }.isSuccess

    @JvmStatic external fun certSha256Hex(sig: ByteArray): String

    // Return: 0 = check band (native mein kuch set nahi), 1 = asli, 2 = fail
    @JvmStatic external fun checkIdentity(certHex: String, pkg: String): Int

    // Server ka WS address, native (.so) mein XOR-obfuscated. Khali = native mein set nahi (Kotlin fallback).
    @JvmStatic external fun serverWsUrl(): String

    // Har server connection ka signed token (appguard.c: HMAC-SHA256, secret .so mein chhupa, APK signature
    // C ke andar PackageManager se). Khali = library / function nahi (purana .so).
    @JvmStatic external fun signReq(ctx: android.content.Context, msg: String): String

    // Phone ki halat native se: 4 = root, 8 = Frida / Xposed jaisa hook tool
    @JvmStatic external fun nativeFlags(): Int

    // Native se server URL (library load ho aur set ho to), warna fallback. BackendClient yahi use karta hai.
    fun wsUrlOr(fallback: String): String {
        if (!loaded) return fallback
        return runCatching { serverWsUrl() }.getOrDefault("").ifBlank { fallback }
    }
}
