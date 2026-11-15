package com.voiceludo.app.net

import android.content.Context
import android.net.Uri
import coil.map.Mapper
import coil.request.Options

// Admin panel ki jo files APK ke andar (assets/admin/) rakh di gayi hain, unhe server ka intezar kiye bina foran dikhane ke liye.
// Nām = URL ka aakhri hissa (jaise "assets-1794...-png.png" ya "4bfad6ddb7b49ef1.svga").
// Panel mein koi nayi file lagao to uska naam yahan nahi hoga, wo pehle ki tarah server se aayegi.
object BundledAssets {
    private var names: Set<String> = emptySet()

    fun init(ctx: Context) {
        names = runCatching { ctx.assets.list("admin")?.toSet() }.getOrNull() ?: emptySet()
    }

    // Sirf apne server (/a/...) ya imgbb ke links ke liye
    fun nameOf(url: String): String? {
        if (!(url.contains("/a/") || url.contains("i.ibb.co/"))) return null
        val n = url.substringBefore('?').substringAfterLast('/')
        return if (n in names) n else null
    }

    fun assetUri(name: String): String = "file:///android_asset/admin/$name"
}

// Coil: bundled file ka URL aaye to APK wali copy se load karo
class BundledUrlMapper : Mapper<String, Uri> {
    override fun map(data: String, options: Options): Uri? {
        val n = BundledAssets.nameOf(data) ?: return null
        return Uri.parse(BundledAssets.assetUri(n))
    }
}
