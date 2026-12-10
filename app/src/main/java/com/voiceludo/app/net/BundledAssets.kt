package com.voiceludo.app.net

import android.content.Context
import android.net.Uri
import coil.map.Mapper
import coil.request.Options

// Backend se aane wali images ab APK ke andar hain — server ka intezar / reload nahi.
// Coil mapper har aise link ko APK wali copy se badal deta hai. Jo file APK mein nahi hogi wo pehle ki tarah server se aayegi.
//
//  1) Admin panel ki files (assets/admin/): URL ka aakhri hissa ("assets-1794...-png.png", "4bfad6ddb7b49ef1.svga")
//     Same tasveer do baar na ho — duplicate files ek hi rakhi gayi hain, baaki ke naam assets/admin_alias.txt mein ("dup canonical").
//  2) Server ki apni images: /admin/img/<naam>  (jo pehle se app mein kisi aur folder mein thin unhe wahin se, alag copy nahi)
//  3) /royal/<naam> (assets/royal/), /botdp/bot_N.webp (assets/avatars/defaultPhoto_N+1.webp — wahi tasveer)
//  4) Hardcoded postimg links: https://i.postimg.cc/<id>/<naam>  ->  assets/postimg/<id>_<naam>
object BundledAssets {
    private var names: Set<String> = emptySet()
    private var alias: Map<String, String> = emptyMap()
    private var royal: Set<String> = emptySet()
    private var postimg: Set<String> = emptySet()
    private var adminImg: Set<String> = emptySet()

    // /admin/img/<naam> -> APK ke andar jahan wo (ya uski wohi tasveer) pehle se rakhi hai
    private val SERVER_IMG_TO_ASSET = mapOf(
        "btn-start.webp" to "img/btn-start.png",
        "coin-v.webp" to "img/coin-v.png",
        "facebook_login_btn.webp" to "img/facebook_login_btn.png",
        "gmail_login_btn.webp" to "img/gmail_login_btn.png",
        "lobby_bg.webp" to "img/lobby_bg.png",
        "login_bg.webp" to "img/login_bg.png",
        "ludo_mode_bg.webp" to "img/ludo_mode_bg.webp",
        "mode-btn-select.webp" to "img/mode-btn-select.webp",
        "mode-btn-unselect.webp" to "img/mode-btn-unselect.webp",
        "plus-coin.webp" to "img/plus-coin.webp",
        "rank_level4_badge.webp" to "img/rank_level4_badge.webp",
        "setting-icon.webp" to "img/setting-icon.webp",
        "unlock_level4_badge.webp" to "img/unlock_level4_badge.webp",
        "close.webp" to "admin/assets-1792734226376597636-webp.webp",
        "player_card_bg.webp" to "adminimg/player_card_bg.webp"
    )

    fun init(ctx: Context) {
        val a = ctx.assets
        val adminFiles = runCatching { a.list("admin")?.toSet() }.getOrNull() ?: emptySet()
        alias = runCatching {
            a.open("admin_alias.txt").bufferedReader().readLines()
                .mapNotNull { l -> l.trim().split(' ').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
        }.getOrNull() ?: emptyMap()
        names = adminFiles + alias.keys
        royal = runCatching { a.list("royal")?.toSet() }.getOrNull() ?: emptySet()
        postimg = runCatching { a.list("postimg")?.toSet() }.getOrNull() ?: emptySet()
        adminImg = runCatching { a.list("adminimg")?.toSet() }.getOrNull() ?: emptySet()
    }

    // Admin panel (/a/...) ya imgbb ke links ke liye: APK mein wo file ho to uska (asli) naam, warna null
    fun nameOf(url: String): String? {
        if (!(url.contains("/a/") || url.contains("i.ibb.co/"))) return null
        val n = url.substringBefore('?').substringAfterLast('/')
        return if (n in names) (alias[n] ?: n) else null
    }

    fun assetUri(name: String): String = "file:///android_asset/admin/$name"

    // Kisi bhi backend / postimg link ka APK wala "file:///android_asset/..." (na ho to null)
    // Bot DP: bot_N.webp = assets/avatars/defaultPhoto_(N+1).webp (bilkul wohi tasveer). Server ka host / domain kuch bhi ho,
    // ya sirf "/botdp/bot_3.webp" jaisa relative path aaye — hamesha APK wali copy, server se kabhi download nahi.
    private val BOT_DP_RE = Regex("bot_(\\d+)\\.webp")
    private fun botDpUri(q: String): String? {
        val i = q.indexOf("/botdp/")
        if (i < 0) return null
        val m = BOT_DP_RE.matchEntire(q.substring(i + 7)) ?: return null
        val n = m.groupValues[1].toInt() + 1
        return if (n in 2..11) "file:///android_asset/avatars/defaultPhoto_$n.webp" else null
    }

    // Naye account ki default DP: /defdp/dp_N.webp (N = 1..12) = assets/avatars/defaultPhoto_N.webp (server defdp.go)
    private val DEF_DP_RE = Regex("dp_(\\d+)\\.webp")
    private fun defDpUri(q: String): String? {
        val i = q.indexOf("/defdp/")
        if (i < 0) return null
        val m = DEF_DP_RE.matchEntire(q.substring(i + 7)) ?: return null
        val n = m.groupValues[1].toInt()
        return if (n in 1..12) "file:///android_asset/avatars/defaultPhoto_$n.webp" else null
    }

    fun localUriOf(url: String): String? {
        nameOf(url)?.let { return assetUri(it) }
        val q = url.substringBefore('?')
        botDpUri(q)?.let { return it }
        defDpUri(q)?.let { return it }
        if (q.startsWith(HTTP_BASE)) {
            val path = q.removePrefix(HTTP_BASE)
            when {
                path.startsWith("/admin/img/") -> {
                    val n = path.removePrefix("/admin/img/")
                    SERVER_IMG_TO_ASSET[n]?.let { return "file:///android_asset/$it" }
                    if (n in adminImg) return "file:///android_asset/adminimg/$n"
                }
                path.startsWith("/royal/") -> path.removePrefix("/royal/").let {
                    if (it == "crown_0.png") return "file:///android_asset/admin/assets-1794595536819572426-png.png" // wohi tasveer admin files mein hai
                    if (it in royal) return "file:///android_asset/royal/$it"
                }
                // Bot DP: bot_N.webp bilkul wohi tasveer hai jo assets/avatars/defaultPhoto_(N+1).webp — alag copy nahi
                path.startsWith("/botdp/") -> Regex("bot_(\\d+)\\.webp").matchEntire(path.removePrefix("/botdp/"))?.let { m ->
                    val n = m.groupValues[1].toInt() + 1
                    if (n in 2..11) return "file:///android_asset/avatars/defaultPhoto_$n.webp"
                }
            }
        }
        if (q.startsWith("https://i.postimg.cc/")) {
            val parts = q.removePrefix("https://i.postimg.cc/").split('/')
            if (parts.size == 2) {
                val n = parts[0] + "_" + parts[1]
                if (n in postimg) return "file:///android_asset/postimg/$n"
            }
        }
        return null
    }
}

// Coil: backend ka link aaye aur APK mein copy ho to usi se load karo
class BundledUrlMapper : Mapper<String, Uri> {
    override fun map(data: String, options: Options): Uri? {
        val u = BundledAssets.localUriOf(data) ?: return null
        return Uri.parse(u)
    }
}
