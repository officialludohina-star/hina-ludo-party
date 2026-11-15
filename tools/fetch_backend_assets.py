#!/usr/bin/env python3
"""
Backend / postimg ki baaki saari images ko APK ke andar (assets/) utaar deta hai,
taake app ko server ya internet se wo images dobara na laani paren.

Chalane ka tareeqa (Termux ya PC, project ke folder se):
    python tools/fetch_backend_assets.py
    (ya) python tools/fetch_backend_assets.py https://aapka-server.up.railway.app

Kya karta hai:
  1) Server ka /config padhta hai -> panel ki sab images/GIF/SVG/SVGA (/a/... aur i.ibb.co links) -> assets/admin/
  2) App ke code mein likhe i.postimg.cc links -> assets/postimg/<id>_<naam>
  3) Jo file pehle se APK mein hai wo dobara nahi lata; agar nayi file kisi purani jaisi hi ho
     (same tasveer) to duplicate nahi rakhta — assets/admin_alias.txt mein sirf naam jod deta hai.
Iske baad bas app dobara build karo (build.py).
"""
import hashlib, json, os, re, sys, urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MAIN = os.path.join(ROOT, "app", "src", "main")
ASSETS = os.path.join(MAIN, "assets")
ADMIN = os.path.join(ASSETS, "admin")
POSTIMG = os.path.join(ASSETS, "postimg")
ALIAS = os.path.join(ASSETS, "admin_alias.txt")
BACKEND_KT = os.path.join(MAIN, "java", "com", "voiceludo", "app", "net", "BackendClient.kt")

UA = {"User-Agent": "Mozilla/5.0 (Linux; Android 13) VoiceLudoAssetFetch/1.0"}


def base_url():
    if len(sys.argv) > 1:
        return sys.argv[1].rstrip("/")
    src = open(BACKEND_KT, encoding="utf-8").read()
    m = re.search(r'WS_URL\s*=\s*"(wss?://[^"]+?)/ws"', src)
    if not m:
        sys.exit("Server ka link nahi mila — link ko argument mein do.")
    return m.group(1).replace("wss://", "https://").replace("ws://", "http://")


def get(url, timeout=40):
    req = urllib.request.Request(url, headers=UA)
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read()


def md5(b):
    return hashlib.md5(b).hexdigest()


def strings(o):
    if isinstance(o, str):
        yield o
    elif isinstance(o, dict):
        for v in o.values():
            yield from strings(v)
    elif isinstance(o, list):
        for v in o:
            yield from strings(v)


def main():
    base = base_url()
    os.makedirs(ADMIN, exist_ok=True)
    os.makedirs(POSTIMG, exist_ok=True)
    print("Server:", base)

    # ---- maujooda files (naam + content hash) ----
    have = {}
    for f in os.listdir(ADMIN):
        have[f] = md5(open(os.path.join(ADMIN, f), "rb").read())
    alias = {}
    if os.path.exists(ALIAS):
        for l in open(ALIAS, encoding="utf-8").read().splitlines():
            p = l.split()
            if len(p) == 2:
                alias[p[0]] = p[1]
    by_hash = {}
    for n, h in have.items():
        by_hash.setdefault(h, n)

    # ---- 1) panel ki files ----
    cfg = json.loads(get(base + "/config").decode("utf-8"))
    urls = set()
    for s in strings(cfg):
        if re.fullmatch(r"/a/[a-f0-9]{16}\.(svga?|png|jpg|webp|gif)", s):
            urls.add(base + s)
        elif s.startswith("https://i.ibb.co/") and not re.search(r"[\s'\"<>]", s):
            urls.add(s)
    new = dup = fail = 0
    for u in sorted(urls):
        name = u.split("?")[0].rsplit("/", 1)[-1]
        if name in have or name in alias:
            continue
        try:
            b = get(u)
        except Exception as e:
            print("  FAIL", name, e)
            fail += 1
            continue
        if not b:
            fail += 1
            continue
        h = md5(b)
        if h in by_hash:           # wohi tasveer pehle se hai -> duplicate file nahi, sirf naam
            alias[name] = by_hash[h]
            dup += 1
            print("  alias", name, "->", by_hash[h])
            continue
        open(os.path.join(ADMIN, name), "wb").write(b)
        have[name] = h
        by_hash[h] = name
        new += 1
        print("  +", name)
    with open(ALIAS, "w", encoding="utf-8") as f:
        for k in sorted(alias):
            f.write(f"{k} {alias[k]}\n")
    print(f"Panel files: {new} nayi, {dup} duplicate (alias), {fail} fail, kul links {len(urls)}")

    # ---- 2) postimg links jo code mein likhe hain ----
    pm = set()
    for dp, _, fs in os.walk(os.path.join(MAIN, "java")):
        for fn in fs:
            if fn.endswith(".kt"):
                pm.update(re.findall(r"https://i\.postimg\.cc/([A-Za-z0-9]+)/([A-Za-z0-9._%-]+\.(?:png|jpe?g|webp|gif))",
                                     open(os.path.join(dp, fn), encoding="utf-8").read()))
    pn = pf = 0
    for pid, name in sorted(pm):
        out = os.path.join(POSTIMG, f"{pid}_{name}")
        if os.path.exists(out) and os.path.getsize(out) > 0:
            continue
        try:
            b = get(f"https://i.postimg.cc/{pid}/{name}")
            open(out, "wb").write(b)
            pn += 1
            print("  +", f"{pid}_{name}")
        except Exception as e:
            pf += 1
            print("  FAIL", name, e)
    print(f"Postimg: {pn} nayi, {pf} fail, kul {len(pm)}")
    print("Ho gaya. Ab app dobara build karo.")


if __name__ == "__main__":
    main()
