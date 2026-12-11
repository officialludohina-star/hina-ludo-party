package com.voiceludo.app.ui.voiceparty

import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.foundation.interaction.collectIsPressedAsState

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import com.voiceludo.app.ui.common.safeNavigate
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import com.opensource.svgaplayer.SVGACallback
import com.opensource.svgaplayer.SVGAImageView
import com.opensource.svgaplayer.SVGAParser
import com.opensource.svgaplayer.SVGAVideoEntity
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.SkinDrop
import com.voiceludo.app.net.SkinStore
import com.voiceludo.app.ui.common.AsyncImage
import com.voiceludo.app.ui.common.safePop

// ============================================================================
// Store > Ludo Skin: 4 hisse — Dice, Token, Bubble, Theme (isi tarteeb se).
//   - Har skin ke chhote hare tukde (fragments) Events ke Gold Chest se nikalte hain. skin_frag_need (20) poore = Unlock.
//   - Dice: game mein lagana "Coming soon". Dice par tap -> preview: dice screen par pada, us par tap = 6 aane wali animation.
//   - Theme: abhi LOCKED (server skin_board_open = 1 se khulega).
// Tasveerein: assets/skins/<id>.png, tukda <id>_frag.png, dice ki 6 wali animation <id>_fx.svga. Backend list: skins.go.
// ============================================================================

private const val SKIN_ASSET = "file:///android_asset/skins/"

internal data class SkinDef(val id: String, val kind: String, val name: String)

internal val SkinList = listOf(
    SkinDef("10000", "dice", "Classic"),
    SkinDef("10001", "dice", "Pyramid"), SkinDef("10002", "dice", "Football"), SkinDef("10003", "dice", "Candy"),
    SkinDef("10004", "dice", "Wooden Box"), SkinDef("10005", "dice", "Airdrop Box"), SkinDef("10006", "dice", "Lion King"),
    SkinDef("10007", "dice", "Electronic"), SkinDef("10008", "dice", "Crystal"), SkinDef("10009", "dice", "Dragon Ball"),
    SkinDef("10010", "dice", "Diamond"), SkinDef("10011", "dice", "Silver"), SkinDef("10012", "dice", "Ice"),
    SkinDef("11000", "token", "Classic"),
    SkinDef("11001", "token", "Pyramid"), SkinDef("11002", "token", "Football"), SkinDef("11003", "token", "Candy"),
    SkinDef("11004", "token", "Crown"), SkinDef("11005", "token", "Egg"),
    SkinDef("12000", "bubble", "Classic"),
    SkinDef("12001", "bubble", "Pyramid"), SkinDef("12002", "bubble", "Football"), SkinDef("12003", "bubble", "Candy"),
    SkinDef("12004", "bubble", "Balloon"), SkinDef("12005", "bubble", "Beach"), SkinDef("12006", "bubble", "Crown"),
    SkinDef("13000", "board", "Classic"),
    SkinDef("13001", "board", "Pyramid"), SkinDef("13002", "board", "Football"), SkinDef("13003", "board", "Candy"),
)

internal fun skinName(id: String): String {
    val d = SkinList.firstOrNull { it.id == id } ?: return "Skin"
    val k = when (d.kind) { "dice" -> "Dice"; "token" -> "Token"; "bubble" -> "Bubble"; else -> "Theme" }
    return "${d.name} $k"
}

private val SkinTabs = listOf("dice" to "Dice", "token" to "Token", "bubble" to "Bubble", "board" to "Theme")
private val SkinGreen = Color(0xFF177656)
private val SkinGold = Color(0xFFFFD54A)
private val SkBg = Brush.verticalGradient(listOf(Color(0xFF145A45), Color(0xFF0D3F31), Color(0xFF082A21)))
private val SkTabBar = Color(0xFF3DBF8E)
private val SkTabOn = Brush.verticalGradient(listOf(Color(0xFF62F2C4), Color(0xFF2FD39E)))
private val SkTabTextOff = Color(0xFF1C7A57)
private val SkChipLine = Color(0xFF1B6E50)
private val SkShelfTop = Color(0xFF3CCB95)
private val SkShelfBot = Color(0xFF1F9A6E)
private val SkCardHead = Brush.verticalGradient(listOf(Color(0xFF8ED3EE), Color(0xFF6BBFE2)))
private val SkCardBody = Brush.radialGradient(listOf(Color(0xFFD9F8FF), Color(0xFF8ADBF7), Color(0xFF4FB9EA)))
private val SkCardEdge = Color(0xFFA9E9FF)

// Neeche ki chhanti (filter): sirf woh jo game mein hai
private val SkinFilters = listOf("all" to "All", "owned" to "Owned", "collect" to "Collecting")

@Composable
fun LudoSkinScreen(navController: NavController) {
    val context = LocalContext.current
    BackHandler { navController.safePop() }
    var tab by remember { mutableStateOf("dice") }
    var filter by remember { mutableStateOf("all") }
    var preview by remember { mutableStateOf<SkinDef?>(null) }
    var help by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        BackendClient.skinsGet()
        onDispose { }
    }
    val notice = SkinStore.notice
    LaunchedEffect(notice) {
        if (notice != null) {
            Toast.makeText(context, notice, Toast.LENGTH_SHORT).show()
            SkinStore.notice = null
        }
    }
    val locked = tab == "board" && !SkinStore.boardOpen
    val items = SkinList.filter { it.kind == tab }.filter { d ->
        when (filter) {
            "owned" -> SkinStore.has(d.id)
            "collect" -> !SkinStore.has(d.id) && SkinStore.fragsOf(d.id) > 0
            else -> true
        }
    }
    preview?.let { p ->
        SkinPreview(p, items.ifEmpty { listOf(p) }, onMove = { preview = it }) { preview = null }
    }
    if (help) SkinHelpDialog { help = false }

    Box(Modifier.fillMaxSize().background(SkBg)) {
    StoreAmbient()
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        // ---- Upar: heere (balance + "+"), madad (?), band (X) ----
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            // Heere: neela heera baayein upar chadha hua, beech mein ginti, daayein "+" (Diamond shop)
            Box(
                Modifier.height(44.dp).width(170.dp)
                    .clickable { ShopStore.tab = 1; navController.safeNavigate("vp_shop") { launchSingleTop = true } },
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    Modifier.padding(start = 16.dp).fillMaxWidth().height(34.dp).clip(RoundedCornerShape(17.dp)).background(Color(0xFF14523C))
                ) {
                    Text(
                        com.voiceludo.app.ui.ludo.formatCoins(BackendClient.diamonds), color = Color.White, fontSize = 16.sp,
                        fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.Center)
                    )
                    AsyncImage(
                        model = "file:///android_asset/img/plus-coin.webp", contentDescription = "Add", contentScale = ContentScale.Fit,
                        modifier = Modifier.align(Alignment.CenterEnd).padding(end = 3.dp).size(28.dp)
                    )
                }
                GameGemIcon(40.dp)
            }
            Spacer(Modifier.width(14.dp))
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.lg_help), "Help",
                Modifier.size(34.dp).clickable { help = true }
            )
            Spacer(Modifier.width(12.dp))
            GameCloseIcon(38.dp, Modifier.clickable { navController.safePop() })
        }
        // ---- Tabs: Dice | Token | Bubble | Theme (har ek par game ki apni classic tasveer) ----
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp).shadow(6.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(Color(0x2EFFFFFF), Color(0x14FFFFFF))))
                .border(1.dp, Brush.verticalGradient(listOf(Color(0x66FFFFFF), Color(0x14FFFFFF))), RoundedCornerShape(16.dp)).height(86.dp)
        ) {
            SkinTabs.forEachIndexed { i, (k, label) ->
                val on = tab == k
                if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 14.dp).background(Color(0x22FFFFFF)))
                Column(
                    Modifier.weight(1f).fillMaxHeight().then(
                        if (on) Modifier.padding(4.dp).clip(RoundedCornerShape(12.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF2FBF8C), Color(0xFF168A62))))
                            .border(1.dp, Color(0x88FFE27A), RoundedCornerShape(12.dp))
                            .drawWithContent {
                                drawContent()
                                drawRect(Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color(0x00FFFFFF)), endY = size.height * 0.5f))
                            }
                        else Modifier
                    )
                        .clickable { SoundManagerClick(); tab = k },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                ) {
                    Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                        AsyncImage(
                            model = SKIN_ASSET + k.let { when (it) { "dice" -> "10000"; "token" -> "11000"; "bubble" -> "12000"; else -> "13000" } } + ".png",
                            contentDescription = null, contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().alpha(if (on) 1f else 0.75f)
                        )
                        if (k == "board" && !SkinStore.boardOpen) androidx.compose.foundation.Image(
                            androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.seat_lock_yellow), "Locked",
                            Modifier.align(Alignment.BottomEnd).size(18.dp)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        label, color = if (on) Color.White else Color(0xB3D9FFEE), fontSize = 17.sp, fontWeight = FontWeight.Black,
                        style = androidx.compose.ui.text.TextStyle(shadow = if (on) androidx.compose.ui.graphics.Shadow(Color(0x66000000), androidx.compose.ui.geometry.Offset(0f, 2f), 3f) else null)
                    )
                }
            }
        }
        // ---- Chhanti: All / Owned / Collecting ----
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SkinFilters.forEach { (k, label) ->
                val on = filter == k
                Box(
                    Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(19.dp))
                        .background(if (on) Brush.verticalGradient(listOf(Color(0xFFFFE58A), Color(0xFFE0A100))) else Brush.verticalGradient(listOf(Color(0x24FFFFFF), Color(0x10FFFFFF))))
                        .border(1.dp, if (on) Color(0xFFFFF3C4) else Color(0x33FFFFFF), RoundedCornerShape(19.dp))
                        .clickable { SoundManagerClick(); filter = k },
                    contentAlignment = Alignment.Center
                ) { Text(label, color = if (on) Color(0xFF4A2E00) else Color(0xCCE6FFF5), fontSize = 15.sp, fontWeight = FontWeight.Black) }
            }
        }
        // ---- Section ka naam patti par (Dice / Token ...) ----
        SkinSectionTitle(SkinTabs.first { it.first == tab }.second)
        if (locked || tab == "dice") {
            Text(
                if (locked) "Themes are locked for now. Coming soon!" else "Unlocked dice can be used in your games. Collect ${SkinStore.need} fragments from the Gold Chest to unlock.",
                color = if (locked) SkinGold else Color(0xDDFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        // ---- Shelf: har qatar mein 4 (Theme mein 3), neeche hari patti ----
        val perRow = if (tab == "board") 3 else 4
        if (items.isEmpty()) {
            Text(
                if (filter == "owned") "No skins owned yet" else "No fragments collected yet — open the Gold Chest in Events",
                color = Color(0xCCFFFFFF), fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(30.dp)
            )
        }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            items(items.chunked(perRow).size) { r ->
                val row = items.chunked(perRow)[r]
                // Card shelf ke upar RAKHE hue: peeche shelf (upar ki satah + saamne ka hissa + saaya), card us ki satah par
                Box(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                    SkinShelf(Modifier.align(Alignment.BottomCenter))
                    Row(
                        Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom
                    ) {
                        row.forEach { d ->
                            Box(Modifier.weight(1f)) {
                                SkinCard(d, locked) {
                                    SoundManagerClick()
                                    if (locked) Toast.makeText(context, "Themes are locked for now", Toast.LENGTH_SHORT).show()
                                    else preview = d
                                }
                            }
                        }
                        repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
    }
}

private fun SoundManagerClick() = com.voiceludo.app.audio.SoundManager.playClick()

// Beech mein naam: dono taraf teer wali patti
@Composable
internal fun SkinSectionTitle(title: String) {
    // Beech mein naam, dono taraf patli sunehri lakeer (premium store jaisa) — pehle cartoon jaisi teer wali patti thi
    Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.5.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xCCFFD86A)))))
        Box(Modifier.padding(horizontal = 6.dp).size(6.dp).graphicsLayer { rotationZ = 45f }.background(Color(0xFFFFD86A)))
        Text(
            title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp,
            modifier = Modifier.padding(horizontal = 8.dp),
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0x99000000), androidx.compose.ui.geometry.Offset(0f, 2f), 5f))
        )
        Box(Modifier.padding(horizontal = 6.dp).size(6.dp).graphicsLayer { rotationZ = 45f }.background(Color(0xFFFFD86A)))
        Box(Modifier.weight(1f).height(1.5.dp).background(Brush.horizontalGradient(listOf(Color(0xCCFFD86A), Color.Transparent))))
    }
}

// Store ka peeche: halki roshni + bahut halke uthte zarre + kinaron par andhera (asli gehrai)
@Composable
internal fun StoreAmbient() {
    StageFx(
        androidx.compose.runtime.remember { StageFxStyle(Color(0xFF8CFFD6), Color(0xFFE9FFF7), rays = false, pedestal = false, vignette = true, particles = 14, cx = 0.5f, cy = 0.05f, strength = 0.45f) },
        Modifier.fillMaxSize()
    )
}

// Shelf: upar ki roshan satah (jis par card rakhe hain), saamne ka gehra hissa, neeche saaya — asli takhta jaisa
@Composable
internal fun SkinShelf(modifier: Modifier = Modifier) {
    // Asli sheeshe ka patla takhta: upar roshni ki lakeer, halka sheesha, neeche narm saaya (pehle mota hara cartoon shelf tha)
    androidx.compose.foundation.Canvas(modifier.fillMaxWidth().height(30.dp)) {
        val w = size.width; val h = size.height
        val top = h * 0.42f
        val slab = h * 0.22f
        val inset = 8f
        // card ke neeche roshni ka halka gola (spot)
        drawOval(
            Brush.radialGradient(listOf(Color(0x33BFFFE6), Color.Transparent), center = androidx.compose.ui.geometry.Offset(w / 2f, top), radius = w * 0.55f),
            topLeft = androidx.compose.ui.geometry.Offset(inset, top - h * 0.3f), size = androidx.compose.ui.geometry.Size(w - inset * 2, h * 0.6f)
        )
        // sheeshe ki satah
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0x59FFFFFF), Color(0x1AFFFFFF)), startY = top, endY = top + slab),
            topLeft = androidx.compose.ui.geometry.Offset(inset, top), size = androidx.compose.ui.geometry.Size(w - inset * 2, slab),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f)
        )
        drawLine(Color(0xCCFFFFFF), androidx.compose.ui.geometry.Offset(inset + 6f, top), androidx.compose.ui.geometry.Offset(w - inset - 6f, top), strokeWidth = 1.6f)
        // neeche narm saaya
        drawRect(
            Brush.verticalGradient(listOf(Color(0x66000000), Color.Transparent), startY = top + slab, endY = h),
            topLeft = androidx.compose.ui.geometry.Offset(inset, top + slab), size = androidx.compose.ui.geometry.Size(w - inset * 2, h - top - slab)
        )
    }
}

// Ek card: chamakdar kinari, upar naam ki patti (upar chamak), roshan dabba aur skin, neeche halka saaya.
// Band (jo khula nahi) par sirf taala; tukde (7/20) popup mein dikhte hain.
@Composable
private fun SkinCard(d: SkinDef, locked: Boolean, onClick: () -> Unit) {
    // Asli display case: gehra sheesha, upar se spotlight, skin ke neeche chamakti zameen (reflection), patli kinari
    // (khuli hui = sunehri). Naam neeche saaf safed. Pehle chamakdar neela cartoon card tha.
    val has = SkinStore.has(d.id)
    val shape = RoundedCornerShape(14.dp)
    val owned = has && !SkinStore.isDefault(d.id)
    val press = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val sc by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.95f else 1f, label = "skc")
    Column(
        Modifier.fillMaxWidth().graphicsLayer { scaleX = sc; scaleY = sc }
            .shadow(8.dp, shape, ambientColor = Color(0x99000000), spotColor = Color(0xAA000000))
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF1E5546), Color(0xFF113428), Color(0xFF0B241C))))
            .border(
                if (owned) 1.5.dp else 1.dp,
                if (owned) Brush.verticalGradient(listOf(Color(0xFFFFF3B0), Color(0xFFE0A100))) else Brush.verticalGradient(listOf(Color(0x66FFFFFF), Color(0x14FFFFFF))),
                shape
            )
            .clickable(interactionSource = press, indication = null) { onClick() }
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(if (d.kind == "board") 0.72f else 0.95f)
                .drawWithContent {
                    // spotlight (upar se)
                    drawRect(Brush.radialGradient(listOf(Color(0x40FFFFFF), Color(0x00FFFFFF)),
                        center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * 0.35f), radius = size.width * 0.7f))
                    // chamakti zameen
                    drawOval(
                        Brush.radialGradient(listOf(Color(0x55BFFFE6), Color.Transparent),
                            center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * 0.86f), radius = size.width * 0.42f),
                        topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.12f, size.height * 0.78f),
                        size = androidx.compose.ui.geometry.Size(size.width * 0.76f, size.height * 0.16f)
                    )
                    drawContent()
                    // upar sheeshe ki chamak
                    drawRect(Brush.verticalGradient(listOf(Color(0x1FFFFFFF), Color.Transparent), endY = size.height * 0.35f))
                },
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = SKIN_ASSET + d.id + ".png", contentDescription = d.name, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(if (d.kind == "board") 6.dp else 12.dp).alpha(if (locked) 0.5f else if (!has) 0.85f else 1f)
            )
            when {
                owned -> Text(
                    "Owned", color = Color(0xFF4A2E00), fontSize = 9.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).clip(RoundedCornerShape(5.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFFFFE58A), Color(0xFFE0A100)))).padding(horizontal = 4.dp, vertical = 1.dp)
                )
                !has -> androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.seat_lock_yellow), "Locked",
                    Modifier.align(Alignment.TopEnd).padding(4.dp).size(18.dp)
                )
            }
        }
        // naam (neeche, saaf) + patli lakeer upar
        Box(Modifier.fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0x33FFFFFF), Color.Transparent))))
        Text(
            d.name, color = if (owned) Color(0xFFFFE27A) else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun SkinPill(text: String, bg: Color) {
    Text(text, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 10.dp, vertical = 3.dp))
}

// Tukde: [hara tukda] 7/20 + patti
@Composable
private fun FragProgress(id: String, got: Long, need: Long) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        AsyncImage(model = SKIN_ASSET + id + "_frag.png", contentDescription = "fragment", contentScale = ContentScale.Fit, modifier = Modifier.size(20.dp, 18.dp))
        Spacer(Modifier.width(3.dp))
        Box(Modifier.weight(1f).height(13.dp).clip(RoundedCornerShape(50)).background(Color(0x66003040))) {
            val f = (got.toFloat() / need.toFloat()).coerceIn(0f, 1f)
            if (f > 0f) Box(Modifier.fillMaxWidth(f).height(13.dp).clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(listOf(Color(0xFF9BEA2E), Color(0xFF5DB80C)))))
            Text("${got.coerceAtMost(need)}/$need", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.Center))
        }
    }
}

// "?" — tukde kaise milte hain
@Composable
private fun SkinHelpDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.clip(RoundedCornerShape(20.dp)).background(Brush.verticalGradient(listOf(Color(0xFF2FB98A), Color(0xFF167252))))
                .border(2.dp, Color(0xFF7CF5C8), RoundedCornerShape(20.dp)).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("How to get skins", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(10.dp))
            Text(
                "1. Open the Gold Chest in Events — green fragments of a skin can come out.\n" +
                    "2. Collect ${SkinStore.need} fragments of the same skin.\n" +
                    "3. Tap the skin and press Unlock. It is yours forever.\n\n" +
                    "Tap a dice and press ▶ to watch it roll a 6.",
                color = Color(0xFFE8FFF6), fontSize = 14.sp, lineHeight = 20.sp
            )
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(Brush.verticalGradient(listOf(Color(0xFFFFE15A), Color(0xFFF5B400))))
                    .clickable { onDismiss() }.padding(horizontal = 40.dp, vertical = 10.dp)
            ) { Text("OK", color = Color(0xFF7A4A00), fontSize = 16.sp, fontWeight = FontWeight.Black) }
        }
    }
}

// Tap par: neeli patti par naam, roshan dabbe mein bari skin, kone mein ▶ (dice: 6 aane wali animation),
// dono taraf teer (agla / pichhla), neeche haal aur peela button.
@Composable
private fun SkinPreview(d: SkinDef, list: List<SkinDef>, onMove: (SkinDef) -> Unit, onDismiss: () -> Unit) {
    val has = SkinStore.has(d.id)
    val need = SkinStore.need
    val got = SkinStore.fragsOf(d.id)
    var rolling by remember(d.id) { mutableStateOf(0) } // 0 = dice pada hai; >0 = animation chal rahi
    val idx = list.indexOfFirst { it.id == d.id }.coerceAtLeast(0)
    val noTap = remember { MutableInteractionSource() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Color(0xB3000000)).clickable(interactionSource = noTap, indication = null) { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    // Card
                    Column(
                        Modifier.fillMaxWidth(0.8f).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(Modifier.fillMaxWidth().aspectRatio(if (d.kind == "board") 0.68f else 1.33f)) {
                            Box(
                                Modifier.fillMaxSize().padding(top = 26.dp, start = 10.dp, end = 10.dp).clip(RoundedCornerShape(18.dp))
                                    .background(Brush.radialGradient(listOf(Color(0xFFE6FBFF), Color(0xFF8EE0FA), Color(0xFF35B4E8))))
                                    .border(3.dp, Color(0xFF5CC8F2), RoundedCornerShape(18.dp))
                            ) {
                                // Peeche ki roshni ki kirnein
                                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                                    val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * 0.5f)
                                    val r = size.maxDimension
                                    for (i in 0 until 16) {
                                        val a0 = Math.toRadians(i * 22.5).toFloat(); val a1 = Math.toRadians(i * 22.5 + 9).toFloat()
                                        drawPath(androidx.compose.ui.graphics.Path().apply {
                                            moveTo(c.x, c.y)
                                            lineTo(c.x + r * kotlin.math.cos(a0), c.y + r * kotlin.math.sin(a0))
                                            lineTo(c.x + r * kotlin.math.cos(a1), c.y + r * kotlin.math.sin(a1)); close()
                                        }, Color(0x22FFFFFF))
                                    }
                                }
                                val imgBox = when (d.kind) {
                                    "board" -> Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 34.dp, bottom = 14.dp)
                                    else -> Modifier.align(Alignment.Center).padding(top = 18.dp).fillMaxHeight(0.78f).aspectRatio(1f)
                                }
                                Box(
                                    imgBox.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                        if (d.kind == "dice") rolling++
                                    },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (d.kind == "dice" && rolling > 0) {
                                        key(rolling) { SvgaAssetOnce("skins/${d.id}_fx.svga", Modifier.fillMaxSize().scale(1.5f)) { rolling = 0 } }
                                    } else {
                                        AsyncImage(
                                            model = SKIN_ASSET + d.id + ".png", contentDescription = d.name, contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize().padding(if (d.kind == "dice") 14.dp else 0.dp)
                                        )
                                    }
                                }
                                // ▶ Play: dice ki 6 wali animation
                                if (d.kind == "dice") {
                                    Box(
                                        Modifier.align(Alignment.BottomEnd).padding(10.dp).size(46.dp).clip(CircleShape)
                                            .background(Brush.verticalGradient(listOf(Color(0xFFE9FAFF), Color(0xFF9BDDF5))))
                                            .border(2.dp, Color(0xFF5CC8F2), CircleShape)
                                            .clickable { SoundManagerClick(); rolling++ },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        androidx.compose.foundation.Canvas(Modifier.size(18.dp)) {
                                            drawPath(androidx.compose.ui.graphics.Path().apply {
                                                moveTo(size.width * 0.18f, 0f); lineTo(size.width, size.height / 2f); lineTo(size.width * 0.18f, size.height); close()
                                            }, Color(0xFF2A8FD0))
                                        }
                                    }
                                }
                            }
                            // Neeli patti (ribbon) par naam
                            SkinRibbon(d.name, Modifier.align(Alignment.TopCenter))
                        }
                    }
                    // Teer: pichhla / agla (game ke apne teer)
                    if (list.size > 1) {
                        AsyncImage(
                            model = "file:///android_asset/img/vip/arrow_l.webp", contentDescription = "Previous", contentScale = ContentScale.Fit,
                            modifier = Modifier.align(Alignment.CenterStart).padding(start = 6.dp).size(40.dp, 52.dp)
                                .clickable { SoundManagerClick(); onMove(list[(idx - 1 + list.size) % list.size]) }
                        )
                        AsyncImage(
                            model = "file:///android_asset/img/vip/arrow_r.webp", contentDescription = "Next", contentScale = ContentScale.Fit,
                            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp).size(40.dp, 52.dp)
                                .clickable { SoundManagerClick(); onMove(list[(idx + 1) % list.size]) }
                        )
                    }
                }
                // Dice ke 1-6 chehre (game mein yahi dikhte hain; 6 par upar wali animation chalti hai)
                if (d.kind == "dice" && com.voiceludo.app.ui.ludo.DiceSkins.isSkin(d.id)) {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (n in 1..6) {
                            AsyncImage(
                                model = com.voiceludo.app.ui.ludo.DiceSkins.face(d.id, n), contentDescription = "$n",
                                contentScale = ContentScale.Fit, modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                // Haal + button
                val title: String
                val btn: String
                val canPress: Boolean
                when {
                    // Dice: sirf KHULA dice game mein lagta hai (server bhi check karta hai). Classic sab ke paas.
                    d.kind == "dice" && SkinStore.isDefault(d.id) -> {
                        title = "Default Dice\nEveryone has it"
                        btn = if (SkinStore.dice.isBlank()) "In use" else "Use"; canPress = SkinStore.dice.isNotBlank()
                    }
                    d.kind == "dice" && has -> {
                        title = "Owned forever"
                        btn = if (SkinStore.dice == d.id) "In use" else "Use"; canPress = SkinStore.dice != d.id
                    }
                    SkinStore.isDefault(d.id) -> { title = "Default ${skinName(d.id).substringAfterLast(' ')}\nEveryone has it"; btn = "In use"; canPress = false }
                    has -> { title = "Owned forever"; btn = if (SkinStore.useOpen) "Use" else "Use (coming soon)"; canPress = false }
                    got >= need -> { title = "All $need fragments collected!"; btn = "Unlock"; canPress = true }
                    else -> { title = "\"Gold Chest\" fragments\n$got / $need"; btn = "Locked"; canPress = false }
                }
                Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, lineHeight = 26.sp)
                if (!has) {
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.width(220.dp)) { FragProgress(d.id, got, need) }
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.width(220.dp).height(56.dp).clip(RoundedCornerShape(14.dp))
                        .background(
                            if (canPress || btn == "In use" || has) Brush.verticalGradient(listOf(Color(0xFFFFE15A), Color(0xFFF5B400)))
                            else Brush.verticalGradient(listOf(Color(0xFFB9B9B9), Color(0xFF8C8C8C)))
                        )
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            if (canPress) {
                                if (d.kind == "dice" && has) {
                                    SoundManagerClick()
                                    BackendClient.skinsEquip(if (SkinStore.isDefault(d.id)) "" else d.id)
                                } else BackendClient.skinsUnlock(d.id)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) { Text(btn, color = Color(0xFF8A5600), fontSize = 19.sp, fontWeight = FontWeight.Black) }
            }
        }
    }
}

// Neeli patti: beech mein naam, dono kinaron par mude hue sire
@Composable
internal fun SkinRibbon(title: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            val fold = w * 0.05f
            // peeche ke mude sire (gehre)
            drawPath(androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, h * 0.22f); lineTo(fold * 1.6f, h * 0.22f); lineTo(fold * 1.6f, h * 0.95f); lineTo(0f, h * 0.95f); lineTo(fold * 0.6f, h * 0.58f); close()
            }, Color(0xFF1C7CC9))
            drawPath(androidx.compose.ui.graphics.Path().apply {
                moveTo(w, h * 0.22f); lineTo(w - fold * 1.6f, h * 0.22f); lineTo(w - fold * 1.6f, h * 0.95f); lineTo(w, h * 0.95f); lineTo(w - fold * 0.6f, h * 0.58f); close()
            }, Color(0xFF1C7CC9))
            // beech ki patti
            drawRoundRect(
                Brush.verticalGradient(listOf(Color(0xFF8FD8FF), Color(0xFF4DAEF0), Color(0xFF2E8EDC))),
                topLeft = androidx.compose.ui.geometry.Offset(fold, 0f), size = androidx.compose.ui.geometry.Size(w - fold * 2, h * 0.82f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f)
            )
            // chamak ki lakeer
            drawRect(Color(0x55FFFFFF), topLeft = androidx.compose.ui.geometry.Offset(fold + 6f, 5f), size = androidx.compose.ui.geometry.Size(w - fold * 2 - 12f, h * 0.12f))
            drawRect(Color(0xFF2479C2), topLeft = androidx.compose.ui.geometry.Offset(fold, h * 0.78f), size = androidx.compose.ui.geometry.Size(w - fold * 2, h * 0.06f))
        }
        Text(
            title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(bottom = 10.dp, start = 40.dp, end = 40.dp),
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0xFF1B5E9E), androidx.compose.ui.geometry.Offset(0f, 3f), 2f))
        )
    }
}

private val svgaOnceCache = HashMap<String, SVGAVideoEntity>()

// assets ki .svga EK baar chalao, khatam hone par onDone (dice ka 6 wala roll)
@Composable
internal fun SvgaAssetOnce(asset: String, modifier: Modifier, onDone: () -> Unit) {
    val holder = remember { arrayOfNulls<SVGAImageView>(1) }
    DisposableEffect(asset) {
        onDispose {
            holder[0]?.stopAnimation(true)
            holder[0] = null
        }
    }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            SVGAImageView(ctx).apply {
                holder[0] = this
                loops = 1
                clearsAfterStop = true
                scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                callback = object : SVGACallback {
                    override fun onPause() {}
                    override fun onFinished() { post { onDone() } }
                    override fun onRepeat() {}
                    override fun onStep(frame: Int, percentage: Double) {}
                }
                val self = this
                val cached = svgaOnceCache[asset]
                if (cached != null) {
                    self.setVideoItem(cached)
                    self.startAnimation()
                } else runCatching {
                    SVGAParser(ctx).decodeFromAssets(asset, object : SVGAParser.ParseCompletion {
                        override fun onComplete(videoItem: SVGAVideoEntity) {
                            svgaOnceCache[asset] = videoItem
                            self.setVideoItem(videoItem)
                            self.startAnimation()
                        }
                        override fun onError() { self.post { onDone() } }
                    })
                }.onFailure { post { onDone() } }
            }
        }
    )
}

// Dabbe se tukde mile (1 ya 2 skins — Dice / Token / Bubble / Theme): har tukda uchhal kar nikalta hai, "+2",
// kism + naam, 7/20, "View" se Ludo Skin
@Composable
internal fun SkinDropPopup(drops: List<SkinDrop>, onOpen: () -> Unit, onDismiss: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.clip(RoundedCornerShape(24.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF1FB98A), Color(0xFF0E6B50))))
                .border(2.dp, SkinGold, RoundedCornerShape(24.dp))
                .padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Skin fragments found!", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                drops.take(2).forEachIndexed { idx, drop ->
                    val sc = remember(drop) { androidx.compose.animation.core.Animatable(0.2f) }
                    LaunchedEffect(drop) {
                        kotlinx.coroutines.delay(idx * 220L)
                        sc.animateTo(1.2f, androidx.compose.animation.core.tween(280))
                        sc.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.4f))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(130.dp)) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            AsyncImage(
                                model = SKIN_ASSET + drop.id + "_frag.png", contentDescription = "fragment", contentScale = ContentScale.Fit,
                                modifier = Modifier.size(96.dp, 84.dp).scale(sc.value)
                            )
                            Text("x${drop.n}", color = SkinGold, fontSize = 20.sp, fontWeight = FontWeight.Black)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(skinName(drop.id), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black,
                            textAlign = TextAlign.Center, maxLines = 2)
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.width(120.dp)) { FragProgress(drop.id, SkinStore.fragsOf(drop.id), SkinStore.need) }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(Brush.verticalGradient(listOf(Color(0xFFA6EA2E), Color(0xFF5DB80C))))
                        .clickable { onOpen() }.padding(horizontal = 20.dp, vertical = 8.dp)
                ) { Text("View", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black) }
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x55FFFFFF))
                        .clickable { onDismiss() }.padding(horizontal = 20.dp, vertical = 8.dp)
                ) { Text("OK", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black) }
            }
        }
    }
}

