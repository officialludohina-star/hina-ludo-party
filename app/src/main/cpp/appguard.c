// appguard.c — APK signature / package check, native (.so) mein, taake jadx/apktool se decompile
// karne par ye seedha Kotlin source mein na dikhe. Expected hash/package XOR-obfuscated store hote hain,
// is liye .so par "strings" chalane se bhi plaintext hash nahi milta.
//
// Asal, APK-badlaav-proof rok ab bhi SERVER par hai (app_gate.go + integrity.go): ye sirf app ke
// andar ki offline check chhupata hai — koi Frida se runtime mein jawab badal sakta hai, isko
// (ya kisi bhi on-device check ko) FULL proof nahi bana sakta.
//
// Expected cert(s) / package yahan bharne ke liye: scripts/appguard_gen.py chalao (python3), jo
// hex string lekar XOR-obfuscated C array print karta hai — usay neeche EXPECTED_CERTS mein paste karo.
#include <jni.h>
#include <string.h>
#include "sha256.h"

// XOR key — chaho to badal do, bas scripts/appguard_gen.py mein bhi wahi key likhna (dono taraf match zaroori)
static const unsigned char XKEY[] = { 0x5a, 0x91, 0x3c, 0x7e, 0xd2, 0x0b, 0x6f, 0x48 };

static void xor_decode(const unsigned char *in, int len, char *out /* len+1, caller allocates */) {
    for (int i = 0; i < len; i++) out[i] = (char)(in[i] ^ XKEY[i % (int)sizeof(XKEY)]);
    out[len] = 0;
}

// ---- Yahan asli APK signature(s) ka (XOR-obfuscated) SHA-256 hex daalo ----
// Khali list = ye local check band (jaisa pehle EXPECTED_CERTS khali tha). scripts/appguard_gen.py se banao.
// Ek entry = {len, bytes...}. Example (dummy, FAKE — apna asli daalna):
//   { 64, { 0x0b,0x2a, ... } },
typedef struct { int len; const unsigned char bytes[64]; } obf_t;
static const obf_t EXPECTED_CERTS[] = {
    // { 64, { /* scripts/appguard_gen.py se paste karo */ } },
};
#define EXPECTED_CERTS_N (int)(sizeof(EXPECTED_CERTS)/sizeof(EXPECTED_CERTS[0]))

// Expected package name bhi obfuscated (scripts/appguard_gen.py --pkg se banta hai). Khali = check nahi.
// (ye "com.voiceludo.app" ka obfuscated form hai — scripts/appguard_gen.py --pkg com.voiceludo.app se bana)
static const unsigned char EXPECTED_PKG[] = { 0x39,0xfe,0x51,0x50,0xa4,0x64,0x06,0x2b,0x3f,0xfd,0x49,0x1a,0xbd,0x25,0x0e,0x38,0x2a };
static const int EXPECTED_PKG_LEN = (int)sizeof(EXPECTED_PKG);

static int hex_eq_nocase(const char *hex, const unsigned char *obf, int obf_len) {
    char dec[65];
    if (obf_len <= 0 || obf_len > 64) return 0;
    xor_decode(obf, obf_len, dec);
    // dec mein ':' / space ho sakte hain (Play Console jaisa format) — nikal kar lowercase compare
    char clean[80]; int ci = 0;
    for (int i = 0; dec[i] && ci < 79; i++) {
        char c = dec[i];
        if (c == ':' || c == ' ') continue;
        if (c >= 'A' && c <= 'F') c = (char)(c - 'A' + 'a');
        clean[ci++] = c;
    }
    clean[ci] = 0;
    int hi = 0; char hclean[80];
    for (int i = 0; hex[i] && hi < 79; i++) {
        char c = hex[i];
        if (c == ':' || c == ' ') continue;
        if (c >= 'A' && c <= 'F') c = (char)(c - 'A' + 'a');
        hclean[hi++] = c;
    }
    hclean[hi] = 0;
    return ci == hi && strncmp(clean, hclean, (size_t)ci) == 0;
}

// ---- Server ka address (WS URL) native mein, XOR-obfuscated ----
// jadx / apktool se APK decompile karne par server ka pata plaintext na mile. Badalna ho to:
//   python3 scripts/appguard_gen.py --url "wss://<naya host>/ws"   chala kar neeche paste karo.
// Khali (len 0) = Kotlin wala fallback URL chalega (BackendClient.kt).
static const unsigned char SERVER_URL[] = {
    0x2d,0xe2,0x4f,0x44,0xfd,0x24,0x19,0x27,0x33,0xf2,0x59,0x53,0xa2,0x6a,0x1d,0x3c,0x23,0xbc,0x5e,0x1b,
    0xb9,0x6e,0x01,0x2c,0x77,0xe2,0x5d,0x0c,0xa4,0x6e,0x1d,0x65,0x2a,0xe3,0x53,0x1a,0xa7,0x68,0x1b,0x21,
    0x35,0xff,0x11,0x1f,0xe2,0x68,0x57,0x7c,0x63,0xf0,0x58,0x50,0xa7,0x7b,0x41,0x3a,0x3b,0xf8,0x50,0x09,
    0xb3,0x72,0x41,0x29,0x2a,0xe1,0x13,0x09,0xa1
};
static const int SERVER_URL_LEN = (int)sizeof(SERVER_URL);

JNIEXPORT jstring JNICALL
Java_com_voiceludo_app_net_AppGuardNative_serverWsUrl(JNIEnv *env, jclass clazz) {
    (void)clazz;
    if (SERVER_URL_LEN <= 0 || SERVER_URL_LEN > 500) return (*env)->NewStringUTF(env, "");
    char out[512];
    for (int i = 0; i < SERVER_URL_LEN; i++) out[i] = (char)(SERVER_URL[i] ^ XKEY[i % (int)sizeof(XKEY)]);
    out[SERVER_URL_LEN] = 0;
    jstring s = (*env)->NewStringUTF(env, out);
    // plaintext stack buffer saaf kar do (memory dump mein na rahe)
    for (int i = 0; i < SERVER_URL_LEN; i++) out[i] = 0;
    return s;
}

// Java_<package_with_underscores>_<Class>_<method>
// com.voiceludo.app.net.AppGuardNative -> com_voiceludo_app_net_AppGuardNative

JNIEXPORT jstring JNICALL
Java_com_voiceludo_app_net_AppGuardNative_certSha256Hex(JNIEnv *env, jclass clazz, jbyteArray sigBytes) {
    (void)clazz;
    if (sigBytes == NULL) return (*env)->NewStringUTF(env, "");
    jsize n = (*env)->GetArrayLength(env, sigBytes);
    jbyte *buf = (*env)->GetByteArrayElements(env, sigBytes, NULL);
    sha256_ctx ctx; uint8_t hash[32];
    sha256_init(&ctx);
    sha256_update(&ctx, (const uint8_t *)buf, (size_t)n);
    sha256_final(&ctx, hash);
    (*env)->ReleaseByteArrayElements(env, sigBytes, buf, JNI_ABORT);
    static const char *hx = "0123456789abcdef";
    char out[65];
    for (int i = 0; i < 32; i++) { out[i*2] = hx[hash[i] >> 4]; out[i*2+1] = hx[hash[i] & 0xf]; }
    out[64] = 0;
    return (*env)->NewStringUTF(env, out);
}

// Return: 0 = check band hai (EXPECTED_CERTS khali — kuch bhi allow), 1 = asli, 2 = fail (cert ya pkg ghalat)
JNIEXPORT jint JNICALL
Java_com_voiceludo_app_net_AppGuardNative_checkIdentity(JNIEnv *env, jclass clazz, jstring certHex, jstring pkg) {
    (void)clazz;
    if (EXPECTED_CERTS_N == 0) return 0;
    const char *ch = (*env)->GetStringUTFChars(env, certHex, NULL);
    const char *pk = pkg ? (*env)->GetStringUTFChars(env, pkg, NULL) : NULL;

    int certOk = 0;
    for (int i = 0; i < EXPECTED_CERTS_N; i++) {
        if (hex_eq_nocase(ch, EXPECTED_CERTS[i].bytes, EXPECTED_CERTS[i].len)) { certOk = 1; break; }
    }
    int pkgOk = 1;
    if (EXPECTED_PKG_LEN > 0 && pk) {
        char dec[80];
        xor_decode(EXPECTED_PKG, EXPECTED_PKG_LEN, dec);
        pkgOk = (strcmp(dec, pk) == 0);
    }

    (*env)->ReleaseStringUTFChars(env, certHex, ch);
    if (pk) (*env)->ReleaseStringUTFChars(env, pkg, pk);
    return (certOk && pkgOk) ? 1 : 2;
}


// =====================================================================================================
// ---- Signed token: har server connection ka "dastakhat" (server: app_token.go) ----
// token = HMAC-SHA256( HMAC-SHA256(SECRET, APK signature hex), "v1|ts|nonce|version|path|flags|pkg" )
// SECRET yahan XOR + ginti se chhupa (strings / hex dump mein seedha nahi dikhta). Railway par wahi
// value APP_TOKEN_SECRET mein. APK signature yahin C mein PackageManager se nikalta hai — badli hui
// (re-signed) APK ka token khud ghalat ho jata hai. HMAC / SHA-256 = FIPS 198 / FIPS 180-4 (sha256.c).
#include <stdio.h>
#include <sys/stat.h>

static const unsigned char TOKEN_SECRET_OBF[] = { 0x39,0x88,0x37,0x56,0xd6,0x4c,0x23,0xe7,0xf6,0x03,0x79,0x17,0x36,0xe0,0xf7,0x95,0xbc,0xea,0xbd,0x62,0x7d,0x61,0x02,0xda,0x54,0x27,0x62,0x0b,0x5c,0x74,0xc2,0xef };
#define TOKEN_SECRET_LEN ((int)sizeof(TOKEN_SECRET_OBF))

static void hmac_sha256(const uint8_t *key, size_t klen, const uint8_t *msg, size_t mlen, uint8_t out[32]) {
    uint8_t k0[64]; uint8_t ipad[64], opad[64]; uint8_t inner[32];
    memset(k0, 0, sizeof k0);
    if (klen > 64) { sha256_ctx c; sha256_init(&c); sha256_update(&c, key, klen); sha256_final(&c, k0); }
    else memcpy(k0, key, klen);
    for (int i = 0; i < 64; i++) { ipad[i] = (uint8_t)(k0[i] ^ 0x36); opad[i] = (uint8_t)(k0[i] ^ 0x5c); }
    sha256_ctx c;
    sha256_init(&c); sha256_update(&c, ipad, 64); sha256_update(&c, msg, mlen); sha256_final(&c, inner);
    sha256_init(&c); sha256_update(&c, opad, 64); sha256_update(&c, inner, 32); sha256_final(&c, out);
    memset(k0, 0, sizeof k0); memset(ipad, 0, sizeof ipad); memset(opad, 0, sizeof opad); memset(inner, 0, sizeof inner);
}

static void to_hex(const uint8_t *in, int n, char *out) {
    static const char *hx = "0123456789abcdef";
    for (int i = 0; i < n; i++) { out[i*2] = hx[in[i] >> 4]; out[i*2+1] = hx[in[i] & 0xf]; }
    out[n*2] = 0;
}

static int clear_exc(JNIEnv *env) {
    if ((*env)->ExceptionCheck(env)) { (*env)->ExceptionClear(env); return 1; }
    return 0;
}

// APK signing cert ka SHA-256 hex — bilkul AppGate.certSha256 jaisa (API 28+: signingInfo.apkContentsSigners[0])
static int cert_hex_from_ctx(JNIEnv *env, jobject ctx, char out[65]) {
    out[0] = 0;
    if (ctx == NULL) return 0;
    int ok = 0;
    jclass verCls = (*env)->FindClass(env, "android/os/Build$VERSION");
    if (clear_exc(env) || !verCls) return 0;
    jfieldID sdkF = (*env)->GetStaticFieldID(env, verCls, "SDK_INT", "I");
    if (clear_exc(env) || !sdkF) return 0;
    jint sdk = (*env)->GetStaticIntField(env, verCls, sdkF);
    jclass ctxCls = (*env)->GetObjectClass(env, ctx);
    jmethodID getPM = (*env)->GetMethodID(env, ctxCls, "getPackageManager", "()Landroid/content/pm/PackageManager;");
    jmethodID getPN = (*env)->GetMethodID(env, ctxCls, "getPackageName", "()Ljava/lang/String;");
    if (clear_exc(env) || !getPM || !getPN) return 0;
    jobject pm = (*env)->CallObjectMethod(env, ctx, getPM);
    jstring pn = (jstring)(*env)->CallObjectMethod(env, ctx, getPN);
    if (clear_exc(env) || !pm || !pn) return 0;
    jclass pmCls = (*env)->GetObjectClass(env, pm);
    jmethodID getPI = (*env)->GetMethodID(env, pmCls, "getPackageInfo", "(Ljava/lang/String;I)Landroid/content/pm/PackageInfo;");
    if (clear_exc(env) || !getPI) return 0;
    jobject sigObj = NULL;
    if (sdk >= 28) {
        jobject pi = (*env)->CallObjectMethod(env, pm, getPI, pn, (jint)0x08000000 /* GET_SIGNING_CERTIFICATES */);
        if (clear_exc(env) || !pi) return 0;
        jclass piCls = (*env)->GetObjectClass(env, pi);
        jfieldID siF = (*env)->GetFieldID(env, piCls, "signingInfo", "Landroid/content/pm/SigningInfo;");
        if (clear_exc(env) || !siF) return 0;
        jobject si = (*env)->GetObjectField(env, pi, siF);
        if (!si) return 0;
        jclass siCls = (*env)->GetObjectClass(env, si);
        jmethodID getS = (*env)->GetMethodID(env, siCls, "getApkContentsSigners", "()[Landroid/content/pm/Signature;");
        if (clear_exc(env) || !getS) return 0;
        jobjectArray arr = (jobjectArray)(*env)->CallObjectMethod(env, si, getS);
        if (clear_exc(env) || !arr || (*env)->GetArrayLength(env, arr) < 1) return 0;
        sigObj = (*env)->GetObjectArrayElement(env, arr, 0);
    } else {
        jobject pi = (*env)->CallObjectMethod(env, pm, getPI, pn, (jint)0x40 /* GET_SIGNATURES */);
        if (clear_exc(env) || !pi) return 0;
        jclass piCls = (*env)->GetObjectClass(env, pi);
        jfieldID sF = (*env)->GetFieldID(env, piCls, "signatures", "[Landroid/content/pm/Signature;");
        if (clear_exc(env) || !sF) return 0;
        jobjectArray arr = (jobjectArray)(*env)->GetObjectField(env, pi, sF);
        if (!arr || (*env)->GetArrayLength(env, arr) < 1) return 0;
        sigObj = (*env)->GetObjectArrayElement(env, arr, 0);
    }
    if (!sigObj) return 0;
    jclass sigCls = (*env)->GetObjectClass(env, sigObj);
    jmethodID toBA = (*env)->GetMethodID(env, sigCls, "toByteArray", "()[B");
    if (clear_exc(env) || !toBA) return 0;
    jbyteArray ba = (jbyteArray)(*env)->CallObjectMethod(env, sigObj, toBA);
    if (clear_exc(env) || !ba) return 0;
    jsize n = (*env)->GetArrayLength(env, ba);
    jbyte *buf = (*env)->GetByteArrayElements(env, ba, NULL);
    if (buf) {
        sha256_ctx c; uint8_t h[32];
        sha256_init(&c); sha256_update(&c, (const uint8_t *)buf, (size_t)n); sha256_final(&c, h);
        (*env)->ReleaseByteArrayElements(env, ba, buf, JNI_ABORT);
        to_hex(h, 32, out);
        ok = 1;
    }
    return ok;
}

// signReq(context, msg) -> 64 hex (ya "" agar kuch na mila)
JNIEXPORT jstring JNICALL
Java_com_voiceludo_app_net_AppGuardNative_signReq(JNIEnv *env, jclass clazz, jobject ctx, jstring jmsg) {
    (void)clazz;
    char cert[65];
    if (jmsg == NULL || !cert_hex_from_ctx(env, ctx, cert)) return (*env)->NewStringUTF(env, "");
    uint8_t secret[64];
    for (int i = 0; i < TOKEN_SECRET_LEN && i < 64; i++)
        secret[i] = (uint8_t)(TOKEN_SECRET_OBF[i] ^ XKEY[i % (int)sizeof(XKEY)] ^ (uint8_t)((i * 29 + 7) & 0xff));
    uint8_t key[32], sig[32]; char out[65];
    hmac_sha256(secret, (size_t)TOKEN_SECRET_LEN, (const uint8_t *)cert, strlen(cert), key);
    memset(secret, 0, sizeof secret);
    const char *m = (*env)->GetStringUTFChars(env, jmsg, NULL);
    if (!m) return (*env)->NewStringUTF(env, "");
    hmac_sha256(key, 32, (const uint8_t *)m, strlen(m), sig);
    (*env)->ReleaseStringUTFChars(env, jmsg, m);
    memset(key, 0, sizeof key);
    to_hex(sig, 32, out);
    return (*env)->NewStringUTF(env, out);
}

// ---- Phone ki halat (native mein, taake Kotlin patch karke chhupana mushkil ho) ----
// 4 = root (su / Magisk) · 8 = hook tool (Frida / Xposed / LSPosed / Substrate) chal raha
static int file_has_any(const char *path, const char *const *needles, int nn) {
    FILE *f = fopen(path, "r");
    if (!f) return 0;
    char line[512]; int hit = 0;
    while (!hit && fgets(line, sizeof line, f)) {
        for (int i = 0; i < nn; i++) if (strstr(line, needles[i])) { hit = 1; break; }
    }
    fclose(f);
    return hit;
}

JNIEXPORT jint JNICALL
Java_com_voiceludo_app_net_AppGuardNative_nativeFlags(JNIEnv *env, jclass clazz) {
    (void)env; (void)clazz;
    int flags = 0;
    static const char *const su[] = { "/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su", "/data/local/xbin/su",
        "/data/local/bin/su", "/system/sd/xbin/su", "/system/app/Superuser.apk", "/sbin/.magisk", "/data/adb/magisk", "/debug_ramdisk/su" };
    struct stat st;
    for (int i = 0; i < (int)(sizeof su / sizeof su[0]); i++) if (stat(su[i], &st) == 0) { flags |= 4; break; }
    static const char *const hooks[] = { "frida", "gum-js", "gadget", "XposedBridge", "lspd", "liblspd", "edxp", "libsubstrate", "riru", "zygisk_lsposed" };
    if (file_has_any("/proc/self/maps", hooks, (int)(sizeof hooks / sizeof hooks[0]))) flags |= 8;
    // Frida server ka aam port 27042 (hex 69A2) local par khula?
    static const char *const fport[] = { ":69A2 ", ":69A3 " };
    if (file_has_any("/proc/net/tcp", fport, 2) || file_has_any("/proc/net/tcp6", fport, 2)) flags |= 8;
    return flags;
}
