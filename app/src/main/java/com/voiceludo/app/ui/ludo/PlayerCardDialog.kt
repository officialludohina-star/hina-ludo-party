package com.voiceludo.app.ui.ludo

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.voiceludo.app.ui.common.AsyncImage
import coil.compose.SubcomposeAsyncImage
import com.voiceludo.app.R
import com.voiceludo.app.net.AppConfigStore
import com.voiceludo.app.net.HTTP_BASE
import com.voiceludo.app.net.PlayerCardData
import com.voiceludo.app.net.ScreenElCfg
import com.voiceludo.app.ui.common.RemoteArt
import com.voiceludo.app.ui.common.cfgAnimation
import com.voiceludo.app.ui.common.parseConfigColor

// ============================================================================
// Player card — game ke andar kisi player ki DP par tap karne se khulta hai.
// Card ki tasveer server se aati hai (/admin/img/player_card_bg.webp, APK mein nahi); admin panel
// (Screens > Player card) se alag tasveer lag sakti hai, aur har item (DP, naam, bio, wins, win rate ...)
// ki jagah/size/rang/text badal sakte hain. Layout admin preview jaisa hi hai: 360x800 ka virtual
// frame jo screen ki chaudai ke hisab se scale hota hai (X/Y frame ke percent, W/H dp).
//
// Text mein yeh tokens app asli data se badal deti hai:
//   {name} {bio} {gender} {flag} {id} {wins} {lose} {games} {winrate}
// Image (src) mein: {avatar} (player ki DP, gol) aur {genderIcon} (male/female icon).
// ============================================================================

private const val MALE_ICON_URL = "https://i.postimg.cc/65CVg5SN/male.webp"
private const val FEMALE_ICON_URL = "https://i.postimg.cc/SKgfdTvw/female.webp"

// Card ka rect virtual 360x800 frame ke andar (admin preview mein bhi yahi): 94% chaudai, 2:3.
private const val CARD_LEFT = 10.8f
private const val CARD_TOP = 146.2f
private const val CARD_W = 338.4f
private const val CARD_H = 507.6f

private fun pcText(id: String, text: String, x: Int, y: Int, w: Int, h: Int, fs: Int, color: String) = ScreenElCfg(
    id = id, type = "text", src = "", text = text, color = color, fontSize = fs, x = x, y = y, w = w, h = h,
    rotation = 0, opacity = 100, animation = "none", action = "", visible = true, layer = ""
)

private fun pcImage(id: String, src: String, x: Int, y: Int, w: Int, h: Int, action: String = "") = ScreenElCfg(
    id = id, type = "image", src = src, text = "", color = "", fontSize = 12, x = x, y = y, w = w, h = h,
    rotation = 0, opacity = 100, animation = "none", action = action, visible = true, layer = ""
)

// Server se aati hui (APK mein nahi) close (X) button ki tasveer.
private val CLOSE_ICON_URL get() = "$HTTP_BASE/admin/img/close.webp"
// Card ki default tasveer bhi server se aati hai (panel se alag tasveer lagao to wo chalti hai).
private val CARD_BG_URL get() = "$HTTP_BASE/admin/img/player_card_bg.webp"

// Backend (appconfig.go defaultPlayerCard) jaisa hi — agar server se "playerCard" screen na aaye to yeh chalta hai.
private fun defaultPlayerCardElements(): List<ScreenElCfg> {
    val dark = "#0B6B52"
    val mid = "#2F7F6A"
    return listOf(
        pcImage("pc_avatar", "{avatar}", 14, 32, 40, 40),
        pcImage("pc_gender", "{genderIcon}", 18, 34, 16, 16),
        pcText("pc_bio", "{bio}", 54, 27, 250, 34, 11, mid),
        pcText("pc_name", "{name}", 50, 31, 210, 20, 15, dark),
        pcText("pc_id", "ID: {id}", 50, 33, 160, 20, 10, mid),
        pcText("pc_flag", "{flag}", 88, 32, 30, 24, 18, dark),
        pcText("pc_row_label", "All games", 20, 45, 110, 22, 12, mid),
        pcText("pc_wins", "{wins}", 49, 45, 90, 26, 18, dark),
        pcText("pc_rate", "{winrate}", 79, 45, 90, 26, 18, dark),
        pcText("pc_played_row", "Played", 20, 49, 110, 22, 12, mid),
        pcText("pc_played_row_v", "{games}", 49, 49, 90, 24, 16, dark),
        pcText("pc_lost_row", "Lost", 20, 53, 110, 22, 12, mid),
        pcText("pc_lost_row_v", "{lose}", 49, 53, 90, 24, 16, dark),
        pcText("pc_rec_title", "Match record", 50, 58, 200, 22, 12, "#FFFFFF"),
        pcText("pc_played_v", "{games}", 23, 63, 80, 34, 24, dark),
        pcText("pc_won_v", "{wins}", 50, 63, 80, 34, 24, dark),
        pcText("pc_lost_v", "{lose}", 77, 63, 80, 34, 24, dark),
        pcText("pc_played_l", "Played", 23, 66, 80, 22, 12, mid),
        pcText("pc_won_l", "Won", 50, 66, 80, 22, 12, mid),
        pcText("pc_lost_l", "Lost", 77, 66, 80, 22, 12, mid),
        pcImage("pc_close", CLOSE_ICON_URL, 91, 22, 38, 35, action = "back")
    )
}

// Server/admin se aane wali (purani saved) layout mein agar kahin {id} nahi hai to ID ka ek item naam ke
// neeche apne aap jod dete hain — taake ID number hamesha card par nazar aaye. Jagah panel se badal sakte hain.
private fun withIdElement(list: List<ScreenElCfg>): List<ScreenElCfg> {
    if (list.any { it.text.contains("{id}") }) return list
    val n = list.firstOrNull { it.id == "pc_name" }
    val x = n?.x ?: 50
    val y = ((n?.y ?: 31) + 3).coerceAtMost(98)
    return list + pcText("pc_id", "ID: {id}", x, y, 160, 20, 10, "#2F7F6A")
}

// DP, male/female icon, bio aur close button hamesha hon — purani saved layout mein na hon to default jagah par jod do
// (chhupana ho to panel mein visible band karo). Server bhi yahi karta hai; yeh puraane server ke liye bachav hai.
private fun withEssentials(list: List<ScreenElCfg>): List<ScreenElCfg> {
    val d = defaultPlayerCardElements()
    val add = ArrayList<ScreenElCfg>()
    fun need(has: Boolean, id: String) { if (!has) d.firstOrNull { it.id == id }?.let { add.add(it) } }
    need(list.any { it.src == "{avatar}" }, "pc_avatar")
    need(list.any { it.src == "{genderIcon}" }, "pc_gender")
    need(list.any { it.text.contains("{bio}") }, "pc_bio")
    need(list.any { it.action == "back" }, "pc_close")
    return if (add.isEmpty()) list else list + add
}

private fun fillTokens(t: String, c: PlayerCardData): String {
    if (!t.contains('{')) return t
    // Server se abhi data nahi aaya to stats ki jagah "-".
    val num = { v: Long -> if (c.loaded) v.toString() else "-" }
    return t
        .replace("{name}", c.name)
        .replace("{bio}", c.bio)
        .replace("{gender}", if (c.gender == "female") "Female" else "Male")
        .replace("{flag}", c.flagIcon)
        .replace("{id}", if (c.gameId > 0) c.gameId.toString() else if (!c.loaded) "-" else "")
        .replace("{wins}", num(c.wins))
        .replace("{lose}", num(c.losses))
        .replace("{games}", num(c.games))
        .replace("{winrate}", if (c.loaded) "${c.winRate}%" else "-")
}

@Composable
fun PlayerCardDialog(card: PlayerCardData, onDismiss: () -> Unit) {
    val cfg = AppConfigStore.screen("playerCard")
    val elements = remember(cfg) { withEssentials(withIdElement(cfg?.elements ?: defaultPlayerCardElements())) }
    val bgUrl = cfg?.bgImage.orEmpty()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x99000000))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() }
        ) {
            val scale = maxWidth.value / 360f
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .requiredSize(360.dp, 800.dp)
                    .graphicsLayer(scaleX = scale, scaleY = scale)
            ) {
                // Card ki tasveer — card par tap karne se band nahi hota (bahar tap se hota hai).
                Box(
                    modifier = Modifier
                        .offset(CARD_LEFT.dp, CARD_TOP.dp)
                        .size(CARD_W.dp, CARD_H.dp)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                ) {
                    // Card ki tasveer server se (APK mein bundle nahi) — panel mein alag lagao to wahi, warna server ki default.
                    RemoteArt(bgUrl.ifBlank { CARD_BG_URL }, Modifier.fillMaxSize(), ContentScale.FillBounds)
                }
                elements.filter { it.visible }.forEach { e -> CardItem(e, card, onDismiss) }
            }
        }
    }
}

@Composable
private fun CardItem(e: ScreenElCfg, card: PlayerCardData, onDismiss: () -> Unit) {
    val w = e.w.dp
    val h = e.h.dp
    val tap = if (e.action == "back") {
        Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() }
    } else Modifier
    Box(
        modifier = Modifier
            .offset(x = (e.x * 3.6f).dp - w / 2, y = (e.y * 8f).dp - h / 2)
            .size(w, h)
            .graphicsLayer(rotationZ = e.rotation.toFloat(), alpha = e.opacity / 100f)
            .cfgAnimation(e.animation)
            .then(tap),
        contentAlignment = Alignment.Center
    ) {
        val density = LocalDensity.current
        when {
            e.src == "{avatar}" -> {
                // DP na ho ya load na ho paye to naam ka pehla harf gol rang-birange circle mein (khali nahi chhodte).
                val letter = card.name.trim().let { n ->
                    if (n.isEmpty()) "?" else String(Character.toChars(n.codePointAt(0))).uppercase()
                }
                val palette = listOf(0xFFE91E63, 0xFF8E24AA, 0xFF3949AB, 0xFF00897B, 0xFFF57C00, 0xFFD32F2F)
                val bg = Color(palette[(card.name.hashCode() and 0x7fffffff) % palette.size])
                val fallback = @Composable {
                    Box(Modifier.fillMaxSize().background(bg), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Text(
                            letter, color = Color.White, fontWeight = FontWeight.Bold,
                            fontSize = with(density) { (e.h * 0.5f).dp.toSp() }
                        )
                    }
                }
                Box(Modifier.fillMaxSize().clip(CircleShape).border(2.dp, Color.White, CircleShape)) {
                    if (card.avatar.isBlank()) fallback() else SubcomposeAsyncImage(
                        model = card.avatar,
                        contentDescription = card.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = { fallback() },
                        error = { fallback() }
                    )
                }
                // Laga hua profile frame (server se) DP ke ird gird
                com.voiceludo.app.ui.voiceparty.FrameOverlay(card.frame, minOf(w, h))
            }
            e.src == "{genderIcon}" -> AsyncImage(
                model = if (card.gender == "female") FEMALE_ICON_URL else MALE_ICON_URL,
                contentDescription = card.gender,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
            e.type == "text" || (e.type == "button" && e.src.isBlank()) -> {
                // Font scale se layout na bigde — dp ko sp mein badal kar.
                val fs = with(density) { e.fontSize.coerceAtLeast(6).dp.toSp() }
                // "ID: {id}" wala item aur chhota ID (ID badge GIF) — "ID:" ki jagah GIF + rangeen number (baaki app jaisa)
                if (e.text.contains("{id}") && card.gameId > 0L &&
                    com.voiceludo.app.ui.voiceparty.idBadgeTier(card.gameId, needImage = true) > 0
                ) {
                    com.voiceludo.app.ui.voiceparty.TextWithGameId(
                        fillTokens(e.text, card), card.gameId, parseConfigColor(e.color, Color.White), fs
                    )
                } else androidx.compose.material3.Text(
                    fillTokens(e.text, card),
                    color = parseConfigColor(e.color, Color.White),
                    fontSize = fs,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            e.src.isNotBlank() -> RemoteArt(e.src, Modifier.fillMaxSize())
        }
    }
}
