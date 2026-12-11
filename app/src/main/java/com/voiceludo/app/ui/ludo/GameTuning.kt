package com.voiceludo.app.ui.ludo

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.voiceludo.app.net.AppConfigStore
import com.voiceludo.app.ui.common.parseConfigColor

// Game ki speed / timing — sab admin panel (Game tab) se aati hain. Panel mein kuch set na ho
// (ya internet na ho) to neeche likhi default values chalti hain. Sab values milliseconds mein
// hain AppConfigStore.config Compose state hai, isliye panel mein Save
// hote hi nayi values agle roll / move se lag jati hain.
object GameTuning {
    private fun num(key: String): Int? = AppConfigStore.setting(key, "").trim().toIntOrNull()
    private fun v(key: String, def: Int, min: Int, max: Int): Int = (num(key) ?: def).coerceIn(min, max)

    // Dice ghoomne ka waqt: pehle 620ms (dheema lagta tha) -> ab 420ms. Panel se badal sakte hain, lekin 800ms se upar nahi
    // (zyada dheema game ka maza kharab karta hai).
    val diceRollMs: Int get() = v("t_dice_roll_ms", 420, 100, 800)
    val diceAfterMs: Int get() = v("t_dice_after_ms", 0, 0, 2000)       // dice ruknay ke baad pause (video: number foran dikhta hai)
    // Token ki chaal ab admin panel se control nahi hoti — app mein fixed hai (pehle se thori tez, barabar speed).
    // Token ki chaal: KHANA-BA-KHANA, aaram se (koi chhalaang nahi). Har khane par 260 ms: 215 ms mein naram
    // slide (shuru mein halka tez, khane par pahunch kar naram ruk) + chhota sa thehraav, phir agla khana.
    // NAYA (thora tez): har khane par 185 ms — 150 ms ki slide + chhota thehraav, khana-ba-khana saaf nazar aata hai.
    // Reference video (50fps, frame-by-frame naapa): token ~150 ms fi khana, BARABAR speed se lagataar phisalta hai —
    // har khane par rukta / dheema nahi hota. Is liye: 150 ms, slide = poora step (koi thehraav nahi) + seedhi speed.
    val tokenStepMs: Int get() = 150                                    // token ek cell chalne ka waqt
    val tokenGlideMs: Int get() = 150                                   // ek khane ki slide (= step: koi thehraav nahi)
    // Arrow: token arrow ki TAIL par poora pohanch kar itni der ruke (saaf dikhe ke arrow par aaya), phir gayab ho kar aage nikle
    val arrowTailPauseMs: Int get() = v("t_arrow_tail_pause_ms", 260, 0, 1500)
    val arrowVanishMs: Int get() = 200                                  // tail par chhota hoke gayab hone ka waqt
    val tokenOutMs: Int get() = v("t_token_out_ms", 420, 60, 1000)      // yard se nikalna (smooth glide, poora waqt)
    val arrowMs: Int get() = v("t_arrow_ms", 480, 100, 2000)            // arrow jump
    val killMs: Int get() = v("t_kill_ms", 1200, 200, 4000)             // kill flash

    // Panel (Game tab) se: sab dice / sab token ka size (%), 100 = jaisa abhi hai
    val diceScalePct: Int get() = v("t_dice_scale", 115, 30, 300)
    val tokenScalePct: Int get() = v("t_token_scale", 100, 40, 250)
    // Token jab chal raha ho to kitna bada dikhe (%) — 100 = same size. Ruk jane par wapis normal.
    val moveScalePct: Int get() = v("t_move_scale", 120, 100, 200)
    // Game board par player ke naam ki patti: zyada se zyada chaudai (dp) aur font (sp). Naam lamba ho to
    // font apne aap chhota ho jata hai, patti is chaudai se bahar nahi jati.
    val nameMaxDp: Int get() = v("t_name_max_dp", 70, 40, 120)
    val nameSp: Int get() = v("t_name_sp", 9, 6, 14)

    // ---- Ek cell mein 2/3/4 token ek sath hon to (panel Game tab > "Ek jagah kai token") ----
    // Size har token ka (cell ka %). Default 74 = pehle jaisa. spread = tokens ke beech faasla (100 = pehle jaisa).
    fun stackSizePct(count: Int): Float = when {
        count <= 1 -> 100f
        count == 2 -> v("t_stack2_size", 70, 30, 100).toFloat()
        count == 3 -> v("t_stack3_size", 62, 30, 100).toFloat()
        count == 4 -> v("t_stack4_size", 56, 30, 100).toFloat()
        count == 5 -> v("t_stack5_size", 50, 30, 100).toFloat()
        else -> v("t_stack6_size", 46, 30, 100).toFloat()
    }
    val stackSpreadPct: Int get() = v("t_stack_spread", 100, 0, 250)
    // 1 = jis ki bari ho uska token (jo chal sakta ho) stack mein sab se upar aaye
    val stackTopOn: Boolean get() = v("t_stack_top", 1, 0, 1) == 1

    // ---- Ghar (home) mein pohanche token (panel Game tab > "Ghar mein pohanche token") ----
    // Token jab 56 (finish) par pohanchta hai to apne color ke ghar-triangle ke andar yeh sab settings
    // ke hisaab se fit hota hai. 1 token ho to homeSizePct, 2+ hon to homeSizeMultiPct (cell ka %).
    val homeSizePct: Int get() = v("t_home_size", 80, 30, 150)
    val homeSizeMultiPct: Int get() = v("t_home_size_multi", 58, 30, 150)
    val homeSpreadPct: Int get() = v("t_home_spread", 100, 0, 250)   // tokens ke beech faasla, 100 = default
    val homeShiftPct: Int get() = v("t_home_shift", 0, -100, 100)    // ghar ke andar aage (+, beech ki taraf) / peeche (-)
    val homeXPct: Int get() = v("t_home_x", 0, -100, 100)            // poore group ko left(-) / right(+) (cell ka %)
    val homeYPct: Int get() = v("t_home_y", 0, -100, 100)            // poore group ko oopar(-) / neeche(+)

    // Diamond extra-roll ki window (ms). Asal value backend har dice event mein bhejta hai (event.rerollMs,
    // LudoGameState.rerollWindowMs); yeh sirf fallback hai (panel "reroll_window_ms", default 2 sec).
    val rerollWindowMs: Long get() = (num("reroll_window_ms")?.coerceIn(500, 10000) ?: 2000).toLong()

    // ---- Turn ki light (panel Game tab > "Turn ki light") — chaaron players par ek sath, har token par ek ring ----
    val lightOn: Boolean get() = v("t_light_on", 1, 0, 1) == 1
    val lightSizePct: Int get() = v("t_light_size", 110, 40, 800)     // ring ka size, token ke % mein
    val lightMs: Int get() = v("t_light_ms", 2800, 600, 8000)         // ek ring ka poora chakkar (ms), bada = dheema
    val lightThickDp: Dp get() = v("t_light_thick", 2, 1, 10).dp
    // Roshni (%) — 100 = poori, 0 = bilkul nahi.
    val lightAlphaPct: Int get() = v("t_light_alpha", 90, 0, 100)
    // Ek token par ek sath kitni rings (1..3) — "Real White Light" jaisi, ek ke peeche ek nikalti hui
    val lightRings: Int get() = v("t_light_rings", 3, 1, 3)
    val lightOffsetXPct: Int get() = v("t_light_x", 0, -100, 100)     // token par jagah theek karna
    val lightOffsetYPct: Int get() = v("t_light_y", 0, -100, 100)
    val lightColor: Color get() = parseConfigColor(AppConfigStore.setting("t_light_color", "#FFFFFF"), Color.White)

    // ---- Token animation (panel Game tab > "Token animation"). "none" = pehle jaisa, koi badlav nahi ----
    val moveFx: String get() = AppConfigStore.setting("t_token_move_fx", "none").trim().ifBlank { "none" }   // none | glow | ring | pulse
    val landFx: String get() = AppConfigStore.setting("t_token_land_fx", "none").trim().ifBlank { "none" }   // none | pop | bounce | ripple
    val killFx: String get() = AppConfigStore.setting("t_token_kill_fx", "none").trim().ifBlank { "none" }   // none | shake | spin | shrink | fade
    val fxMs: Int get() = v("t_token_fx_ms", 450, 100, 1500)
    val fxColor: Color get() = parseConfigColor(AppConfigStore.setting("t_token_fx_color", "#FFD400"), Color(0xFFFFD400))

    // ---- Dice ka look (panel Game tab se) ----
    val diceRollZoomPct: Int get() = v("t_dice_roll_zoom", 150, 100, 250)   // ghoomte waqt dice kitna bada dikhe
    // Number aane par (dice ruk jaye tab) ka size aur animation — rolling se alag
    val diceResultZoomPct: Int get() = v("t_dice_result_zoom", 100, 50, 250)
    val diceResultMs: Int get() = v("t_dice_result_ms", 300, 60, 1500)
    // none | pop | bounce | shake
    val diceResultAnim: String get() = AppConfigStore.setting("t_dice_result_anim", "none").trim().ifBlank { "none" }
    val diceRadiusDp: Int get() = v("t_dice_radius", 10, 0, 30)             // dice box ke kone
    val diceBgAlphaPct: Int get() = v("t_dice_bg_alpha", 12, 0, 100)        // dice box ke peeche ka rang kitna gehra
    val diceBgColor: Color get() =
        parseConfigColor(AppConfigStore.setting("t_dice_bg_color", "#FFFFFF"), Color.White)
    fun diceBgImage(): String = AppConfigStore.element("g_diceBg").image
    fun diceBgVisible(): Boolean = AppConfigStore.element("g_diceBg").visible

    // ---- Token movement ki baaqi sab cheezein (panel Game tab se) ----
    val tokenPopMs: Int get() = v("t_token_pop_ms", 100, 20, 600)           // yard se nikalte waqt "pop-in"
    val tokenSizeMs: Int get() = v("t_token_size_ms", 220, 20, 800)         // ek cell mein kai token aane par size badalna
    val yardMs: Int get() = v("t_yard_ms", 230, 20, 1000)                   // yard ke andar token ki harkat
    val arrowAfterMs: Int get() = v("t_arrow_after_ms", 160, 0, 1500)       // arrow jump ke baad choti ruk
    // 0 = smooth (shuru/aakhir mein dheema), 1 = seedhi barabar speed, 2 = aakhir mein dheema, 3 = shuru mein dheema
    // Default seedhi barabar speed (har step shuru/aakhir mein dheema hota tha to token "hilta hilta" lagta tha).
    // Token ki chaal hamesha seedhi barabar speed (admin panel se control nahi).
    val tokenEase: Easing get() = androidx.compose.animation.core.LinearEasing
    private val TokenStepEasing: Easing = androidx.compose.animation.core.CubicBezierEasing(0.33f, 0f, 0.2f, 1f)
    // 1 = token chalte waqt har cell ke beech se seedha guzre (doosre tokens wale cell ke kone/size
    // ke hisaab se idhar-udhar na hile). Ruk jaye tab apni stack-jagah mein aa jata hai.
    val moveStraight: Boolean get() = v("t_move_straight", 1, 0, 1) == 1
    // Jis token ko chalna hai woh thora upar-neeche uchhalta hai: uchhaal token ke size ka kitna % (0 = band)
    val tokenBouncePct: Int get() = v("t_token_bounce", 16, 0, 50)

    // ---- Turn ka arrow (dice ke oopar) — panel Game tab > "Turn ka arrow" ----
    const val TURN_ARROW_GIF = "file:///android_asset/img/turn-arrow.gif"
    fun turnArrowImage(): String = AppConfigStore.element("g_turnArrow").image.ifBlank { TURN_ARROW_GIF }
    fun turnArrowVisible(): Boolean = AppConfigStore.element("g_turnArrow").visible
    val turnArrowSizeDp: Int get() = v("t_arrow_size", 30, 8, 120)       // arrow ki chaudai (dp)
    val turnArrowGapDp: Int get() = v("t_arrow_gap", 0, -60, 60)         // dice se faasla (dp), - = dice ke nazdeek
    val turnArrowBobDp: Int get() = v("t_arrow_bob", 0, 0, 30)           // extra upar-neeche harkat (dp), 0 = sirf GIF ki apni
    val turnArrowBobMs: Int get() = v("t_arrow_bob_ms", 450, 150, 2000)  // ek upar-neeche kitni der (ms)

    // ---- Jama hue dice (profile ke neeche line by line) ----
    val savedSizeDp: Int get() = v("t_saved_size", 20, 10, 44)           // har dice ki tasveer (dp)
    val savedPerRow: Int get() = v("t_saved_per_row", 3, 1, 10)          // ek line mein kitne dice, phir agli line
    val savedBgOn: Boolean get() = v("t_saved_bg", 1, 0, 1) == 1         // peeche halki patti (1 = haan)

    // ---- Diamond reroll button ("Lack" jab extra roll khatam ho) ----
    const val REROLL_RING = "file:///android_asset/img/reroll-ring.png"
    fun rerollRingImage(): String = AppConfigStore.element("g_rerollRing").image.ifBlank { REROLL_RING }
    val rerollSizeDp: Int get() = v("t_reroll_size", 38, 20, 90)         // ring + diamond ka size (dp)
    // Server jab extra roll ki cost 0 bheje (turn ka limit ya game ki limit khatam) to yeh likha aata hai
    val rerollLockText: String get() = AppConfigStore.setting("reroll_lock_text", "Lack").trim().ifBlank { "Lack" }

    // 1 = jis ki bari ho (aur jo aap nahi ho) uske profile par mic icon chhup jaye — sirf dice + number dikhe
    val turnHideMic: Boolean get() = v("t_turn_hide_mic", 1, 0, 1) == 1

    // Doosre (opponent) players ke profile par mic icon: 0 = chhupa (default), 1 = dikhao.
    // Bolte waqt unki profile par signal (ripple + bars) alag se dikhta hai (t_speak_fx).
    val showOppMic: Boolean get() = v("t_opp_mic", 0, 0, 1) == 1
    val speakFx: Boolean get() = v("t_speak_fx", 1, 0, 1) == 1

    // Mic / chat icon ki images (panel mein khali = app ki apni image)
    fun micImage(on: Boolean): String = AppConfigStore.element(if (on) "g_micOn" else "g_micOff").image
    fun chatImage(): String = AppConfigStore.element("g_chat").image

    // Lava Dice (app ke andar: assets/dice/lava_1..6.webp, lava_roll.webp, lava_six.webp) — asli 3D render,
    // pathar ki daraaron mein pighla lava aur chamakte number. 6 aane par "phatne" wali animation.
    // Admin Settings "dice_skin": khali / "classic" = pehle wale safed dice (default, user ki marzi), "lava" = Lava Dice.
    // Ghoomna aur 6 wali animation animated WebP hain — Android 9 (API 28) se upar chalti hain; neeche purana roll.
    // User ki hidayat: game mein SIRF pehle wala safed dice (admin panel ki images). Lava Dice hamesha band.
    val lavaDice: Boolean get() = false
    val lavaAnim: Boolean get() = lavaDice && android.os.Build.VERSION.SDK_INT >= 28
    const val LAVA_SIX_MS = 1600L
    const val LAVA_SIX = "file:///android_asset/dice/lava_six.webp"

    // Pyramid (Misri) dice — default ab yahi. 1-5: assets/dice/pyramid_N.webp (video se kaati gayi), ghoomte waqt
    // skins/10001_fx.svga ke frame 0-3, 6 par usi SVGA ki poori 6 wali animation (PyramidDice.kt).
    // Admin Settings "dice_skin" = classic / white -> purana safed dice (admin panel ki images) wapas.
    // AB: default Classic. Har player ka dice uska apna KHULA (owned) skin hota hai (DiceSkins.effective). Admin Settings
    // "dice_skin" = pyramid likhe tabhi skin-ke-bagair sab players ko Pyramid milta hai.
    val pyramidDice: Boolean get() = AppConfigStore.setting("dice_skin", "classic").trim().lowercase() == "pyramid"
    const val PYRAMID_FX = "skins/10001_fx.svga"

    // Dice ki images (panel mein khali = app ki apni image)
    fun diceFace(value: Int, default: String): String =
        if (lavaDice && value in 1..6) "file:///android_asset/dice/lava_$value.webp"
        else AppConfigStore.element("g_dice$value").image.ifBlank { default }
    fun diceRollImage(default: String): String =
        if (lavaAnim) "file:///android_asset/dice/lava_roll.webp"
        else AppConfigStore.element("g_diceRoll").image.ifBlank { default }
}
