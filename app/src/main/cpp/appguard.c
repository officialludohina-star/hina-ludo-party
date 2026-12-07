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
