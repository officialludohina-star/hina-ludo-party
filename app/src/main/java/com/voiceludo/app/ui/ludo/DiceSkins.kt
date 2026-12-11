package com.voiceludo.app.ui.ludo

// ============================================================================
// Dice skins game mein (Store > Ludo Skin > Dice). Har player ka APNA laga hua dice — server "matched" ke
// profiles[color].dice mein bhejta hai, aur sirf tab jab woh skin us user ki KHULI (owned) ho. Na khuli ho = Classic.
//
//   Ghoomna  : skin ki apni <id>_fx.svga ke shuru wale frames (rollFrames) baar baar — dice ka thora sa ghoomna
//   6 aaya   : wahi .svga ki poori 6 wali animation EK dafa, phir dice wapas dabbe mein 6 ki tasveer
//   1 - 5    : assets/skins/<id>_<n>.webp (aap ki di hui tasveerein, Dice_1_to_5.zip). 6 = usi skin ki .svga ka aakhri
//              frame (sirf dice). Pyramid: assets/dice/pyramid_N.webp
//
// Geometry: har .svga ka canvas aur us mein dice kahan / kitna bara hai (frame-by-frame naapa gaya) — taake
// animation ka dice dabbe ke dice ke bilkul upar aaye.
// ============================================================================
class DiceSkinSpec(
    val canvasW: Float, val canvasH: Float,
    val dice: Float, val cx: Float, val cy: Float,
    val rollFrames: Int, val sixFrom: Int,
)

object DiceSkins {
    private val small = DiceSkinSpec(326f, 317f, 76f, 167.5f, 181f, rollFrames = 4, sixFrom = 4)
    private val specs = mapOf(
        "10011" to DiceSkinSpec(434f, 422f, 100f, 222.5f, 236.5f, rollFrames = 10, sixFrom = 10), // Silver (20 fps)
        "10012" to DiceSkinSpec(434f, 422f, 90f, 222f, 240.5f, rollFrames = 15, sixFrom = 15),    // Ice (20 fps)
    )
    val ids = setOf("10001", "10002", "10003", "10004", "10005", "10006", "10007", "10008", "10009", "10010", "10011", "10012")

    fun isSkin(id: String) = id in ids
    fun spec(id: String): DiceSkinSpec = specs[id] ?: small
    fun fx(id: String) = "skins/${id}_fx.svga"
    fun face(id: String, n: Int): String {
        val v = n.coerceIn(1, 6)
        return if (id == "10001") "file:///android_asset/dice/pyramid_$v.webp"
        else "file:///android_asset/skins/${id}_$v.webp"
    }

    // Player ka asal dice: SIRF uska khula (20 tukde poore = unlock) aur laga hua skin — server bhi sirf owned bhejta hai.
    // Warna hamesha Classic (""). Pehle admin Settings "dice_skin" = pyramid se sab ko bina khole Pyramid mil jata tha — band.
    fun effective(profileDice: String?): String {
        val d = profileDice.orEmpty()
        return if (isSkin(d)) d else ""
    }
}
