#!/usr/bin/env python3
"""
appguard.c ke liye obfuscated (XOR) constant banane ka chhota tool.
Asli hash / package yahan se is script ke zariye bana kar C file mein paste karo, taake .so ke
andar plaintext na dikhe. YE SCRIPT KISI BHI APK YA DEVICE SE KUCH NAHI PADHTI — sirf text badalti hai.

Istemal:
  python3 appguard_gen.py --cert "A3:41:7F:5F:...:00"      -> EXPECTED_CERTS wali ek entry print karta hai
  python3 appguard_gen.py --pkg  "com.voiceludo.app"        -> EXPECTED_PKG wali array print karta hai

XKEY appguard.c jaisa hi rakhna — badal do to dono jagah (is script aur appguard.c mein) ek sath badalna.
"""
import sys, argparse

XKEY = [0x5a, 0x91, 0x3c, 0x7e, 0xd2, 0x0b, 0x6f, 0x48]

def obf(s: str):
    b = s.encode("utf-8")
    return [b[i] ^ XKEY[i % len(XKEY)] for i in range(len(b))]

def c_array(vals):
    return "{ " + ",".join("0x%02x" % v for v in vals) + " }"

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--cert", help="SHA-256 signature hex (colon ya bina colon, Play Console se copy)")
    ap.add_argument("--pkg", help="Expected applicationId, jaise com.voiceludo.app")
    ap.add_argument("--url", help="Server ka WS address, jaise wss://<host>/ws")
    ap.add_argument("--secret", help="Naya token secret banao (koi value nahi chahiye: --secret new) — Railway APP_TOKEN_SECRET + appguard.c", nargs="?", const="new")
    args = ap.parse_args()
    if args.secret:
        import secrets
        sec = secrets.token_bytes(32) if args.secret == "new" else bytes.fromhex(args.secret)
        o = [sec[i] ^ XKEY[i % len(XKEY)] ^ ((i * 29 + 7) & 0xff) for i in range(len(sec))]
        print("// Railway variable APP_TOKEN_SECRET =", sec.hex())
        print("// appguard.c mein TOKEN_SECRET_OBF ki jagah:")
        print("static const unsigned char TOKEN_SECRET_OBF[] = %s;" % c_array(o))
        return
    if not args.cert and not args.pkg and not args.url:
        ap.print_help(); sys.exit(1)
    if args.url:
        vals = obf(args.url)
        print("// appguard.c mein SERVER_URL[] ki jagah ye paste karo:")
        print("static const unsigned char SERVER_URL[] = %s;" % c_array(vals))
        print("static const int SERVER_URL_LEN = (int)sizeof(SERVER_URL);")
    if args.cert:
        vals = obf(args.cert)
        print("// EXPECTED_CERTS mein paste karo:")
        print("{ %d, %s }," % (len(vals), c_array(vals)))
    if args.pkg:
        vals = obf(args.pkg)
        print("// EXPECTED_PKG + EXPECTED_PKG_LEN:")
        print("static const unsigned char EXPECTED_PKG[] = %s;" % c_array(vals))
        print("static const int EXPECTED_PKG_LEN = %d;" % len(vals))

if __name__ == "__main__":
    main()
