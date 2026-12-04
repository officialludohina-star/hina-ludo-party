package com.voiceludo.app.ui.voiceparty

// ============================================================================
// Profile frames (Basic Info > Profile Frame). Files: app/src/main/assets/frames/
//   f<ID>.svga  = chalti hui animation   |  f<ID>.png = sirf static frame
//   p<ID>.webp  = svga frame ki chhoti static photo (grid mein dikhane ke liye)
// Rule: jis ID ki svga hai uski png nahi lagayi — sirf svga. Jis ki sirf png hai wohi static frame.
// `inner` = frame ke andar ki gol jagah (photo) frame ke size ka kitna hissa hai.
// ============================================================================

data class FrameDef(val id: String, val asset: String, val animated: Boolean, val inner: Float) {
    // Grid / chhoti jagah ke liye static photo
    val preview: String get() = if (animated) "frames/p$id.webp" else asset
    // DP par lagate waqt: frame DP se sirf THODA bada (zyada se zyada ~1.39x) — pehle bari sajawat wale frame (inner 0.5)
    // DP se do guna ho kar bahar nikalte the. Frame ka andar wala kinara DP ke kinare ko thora dhak leta hai (gap nahi).
    val fit: Float get() = maxOf(inner, FRAME_FIT_MIN)
}

// Frame ka poora size = DP / fit. 0.72 = frame DP se ~39% bada (DP ke charon taraf patla sa kinara).
const val FRAME_FIT_MIN = 0.72f

object FrameCatalog {
    const val CLASSIC = "1"

    // VIP frames (VIP Knight = 121017, VIP Baron = 121018). Asli rule server mein hai (frames.go / Settings "frame_<id>").
    const val VIP_KNIGHT = "121017"
    const val VIP_BARON = "121018"
    val vipIds = setOf(VIP_KNIGHT, VIP_BARON)

    val all: List<FrameDef> = listOf(
    FrameDef("1", "frames/f1.png", false, 0.68f),
    FrameDef("110001", "frames/f110001.svga", true, 0.5f),
    FrameDef("110002", "frames/f110002.svga", true, 0.54f),
    FrameDef("110003", "frames/f110003.svga", true, 0.68f),
    FrameDef("110004", "frames/f110004.svga", true, 0.65f),
    FrameDef("110005", "frames/f110005.svga", true, 0.68f),
    FrameDef("110006", "frames/f110006.svga", true, 0.68f),
    FrameDef("120001", "frames/f120001.png", false, 0.68f),
    FrameDef("120002", "frames/f120002.png", false, 0.69f),
    FrameDef("120003", "frames/f120003.png", false, 0.66f),
    FrameDef("120004", "frames/f120004.png", false, 0.67f),
    FrameDef("120005", "frames/f120005.png", false, 0.68f),
    FrameDef("120006", "frames/f120006.png", false, 0.67f),
    FrameDef("120007", "frames/f120007.png", false, 0.58f),
    FrameDef("120008", "frames/f120008.png", false, 0.7f),
    FrameDef("120009", "frames/f120009.svga", true, 0.63f),
    FrameDef("120010", "frames/f120010.png", false, 0.68f),
    FrameDef("120011", "frames/f120011.svga", true, 0.57f),
    FrameDef("121001", "frames/f121001.png", false, 0.65f),
    FrameDef("121002", "frames/f121002.png", false, 0.65f),
    FrameDef("121003", "frames/f121003.svga", true, 0.66f),
    FrameDef("121004", "frames/f121004.svga", true, 0.68f),
    FrameDef("121005", "frames/f121005.svga", true, 0.65f),
    FrameDef("121006", "frames/f121006.svga", true, 0.62f),
    FrameDef("121007", "frames/f121007.svga", true, 0.65f),
    FrameDef("121008", "frames/f121008.svga", true, 0.5f),
    FrameDef("121009", "frames/f121009.svga", true, 0.7f),
    FrameDef("121010", "frames/f121010.svga", true, 0.65f),
    FrameDef("121011", "frames/f121011.svga", true, 0.62f),
    FrameDef("121012", "frames/f121012.svga", true, 0.6f),
    FrameDef("121013", "frames/f121013.svga", true, 0.66f),
    FrameDef("121014", "frames/f121014.svga", true, 0.5f),
    FrameDef("121015", "frames/f121015.svga", true, 0.56f),
    FrameDef("121016", "frames/f121016.svga", true, 0.61f),
    FrameDef("121017", "frames/f121017.svga", true, 0.67f),
    FrameDef("121018", "frames/f121018.svga", true, 0.67f),
    FrameDef("121019", "frames/f121019.svga", true, 0.62f),
    FrameDef("121020", "frames/f121020.svga", true, 0.64f),
    FrameDef("121021", "frames/f121021.png", false, 0.64f),
    FrameDef("121022", "frames/f121022.png", false, 0.67f),
    FrameDef("121023", "frames/f121023.svga", true, 0.69f),
    FrameDef("121024", "frames/f121024.svga", true, 0.64f),
    FrameDef("121025", "frames/f121025.svga", true, 0.61f),
    FrameDef("121026", "frames/f121026.svga", true, 0.5f),
    FrameDef("121027", "frames/f121027.svga", true, 0.5f),
    FrameDef("121028", "frames/f121028.svga", true, 0.64f),
    FrameDef("121029", "frames/f121029.png", false, 0.68f),
    FrameDef("121030", "frames/f121030.png", false, 0.67f),
    FrameDef("121031", "frames/f121031.svga", true, 0.5f),
    FrameDef("121032", "frames/f121032.svga", true, 0.69f),
    FrameDef("121033", "frames/f121033.svga", true, 0.66f),
    FrameDef("121035", "frames/f121035.svga", true, 0.5f),
    FrameDef("121036", "frames/f121036.svga", true, 0.5f),
    FrameDef("121037", "frames/f121037.png", false, 0.68f),
    FrameDef("121038", "frames/f121038.png", false, 0.68f),
    FrameDef("121039", "frames/f121039.png", false, 0.65f),
    FrameDef("121040", "frames/f121040.svga", true, 0.61f),
    FrameDef("121041", "frames/f121041.svga", true, 0.64f),
    FrameDef("121042", "frames/f121042.svga", true, 0.65f),
    FrameDef("121043", "frames/f121043.png", false, 0.62f),
    FrameDef("121044", "frames/f121044.svga", true, 0.66f),
    FrameDef("121045", "frames/f121045.png", false, 0.5f),
    FrameDef("121046", "frames/f121046.svga", true, 0.7f),
    FrameDef("200001", "frames/f200001.svga", true, 0.64f),
    FrameDef("200002", "frames/f200002.svga", true, 0.57f),
    FrameDef("200003", "frames/f200003.svga", true, 0.55f),
    FrameDef("200004", "frames/f200004.svga", true, 0.55f),
    FrameDef("200005", "frames/f200005.svga", true, 0.55f),
    FrameDef("200006", "frames/f200006.svga", true, 0.55f),
    FrameDef("200007", "frames/f200007.svga", true, 0.55f),
    FrameDef("200008", "frames/f200008.svga", true, 0.55f),
    )

    private val byId = all.associateBy { it.id }
    fun get(id: String): FrameDef = byId[id] ?: byId.getValue(CLASSIC)
    fun isVip(id: String) = id in vipIds
    fun vipTierOf(id: String) = when (id) { VIP_KNIGHT -> "Knight"; VIP_BARON -> "Baron"; else -> "" }

    // Gift / Golds / Diamonds wale frames (VIP wale alag)
    val regular: List<FrameDef> get() = all.filter { it.id !in vipIds }
    val vip: List<FrameDef> get() = all.filter { it.id in vipIds }

    fun name(id: String): String = when {
        id == CLASSIC -> "Classic profile frame"
        id == VIP_KNIGHT -> "VIP Knight frame"
        id == VIP_BARON -> "VIP Baron frame"
        else -> "Profile frame"
    }
}
