package com.voiceludo.app.ui.voiceparty
import androidx.compose.animation.core.animateFloat
import com.voiceludo.app.ui.common.safePop

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.voiceludo.app.net.RoyalBenefit
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import com.voiceludo.app.ui.common.AsyncImage
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.HTTP_BASE
import com.voiceludo.app.net.RoyalLevelInfo
import com.voiceludo.app.net.RoyalState
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.ui.common.RemoteArt
import kotlinx.coroutines.launch

// Royal Level (Royal 1..5): crown, fayde (benefits) aur user kis level par hai.
// Sab kuch server se aata hai (royal.go): points, level, har level ke fayde, crown / icon images.
// Shop mein Royal Level card ya upar ke Royal badge par tap karne se yeh screen khulti hai.

object RoyalStore {
    // Aakhri mila hua Royal hal (shop_state / royal_state se). Level 0 = abhi koi Royal nahi.
    var state by mutableStateOf(RoyalState())

    // Kya mere Royal level ko yeh fayda (benefit id, jaise "enlarge", "bio") milta hai?
    // Fayde sirf tab chalte hain jab Royal khula ho: level 0 par hamesha false.
    fun has(id: String): Boolean {
        val s = state
        if (s.level < 1) return false
        val lv = s.levels.firstOrNull { it.level == s.level } ?: return false
        return lv.benefits.any { it.id == id }
    }

    // Kisi bhi Royal level (doosre user ka bhi) ko yeh fayda milta hai? (room chat mein Shining Nickname wagaira)
    fun levelHas(level: Int, id: String): Boolean {
        if (level < 1) return false
        val lv = state.levels.firstOrNull { it.level == level.coerceAtMost(5) }
            ?: return when (id) { "shining" -> level >= 4; else -> false } // list abhi nahi aayi: server ka default
        return lv.benefits.any { it.id == id }
    }

    private var installed = false

    // App start par ek baar: shop_state / royal_state kahin bhi aaye, yahan save ho jaye
    // (taake fayde har screen par chalein, sirf Shop kholne par nahi).
    fun install() {
        if (installed) return
        installed = true
        BackendClient.addListener { m ->
            when (m) {
                is ServerMessage.ShopStateMsg -> { state = m.s.royal }
                is ServerMessage.RoyalStateMsg -> { state = m.r }
                else -> {}
            }
        }
    }
}

// ---- Fayda: Photo Enlarge (Royal 1 se) — kisi bhi user ki DP par tap se badi photo ----
fun royalEnlargeTap(context: Context, url: String, open: (String) -> Unit) {
    if (url.isBlank()) return
    if (RoyalStore.has("enlarge")) open(url)
    else Toast.makeText(context, "Photo Enlarge unlocks at Royal 1", Toast.LENGTH_SHORT).show()
}

@Composable
fun RoyalPhotoViewer(url: String?, onDismiss: () -> Unit) {
    if (url.isNullOrBlank()) return
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Color(0xE6000000)).clickable { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = absAvatarUrl(url), contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            )
        }
    }
}

// Royal points ka number Indian tareeqe se: 7,500 / 21,000 / 1,50,000 / 3,00,000
fun royalNum(n: Long): String = java.text.NumberFormat.getInstance(java.util.Locale("en", "IN")).format(n)

fun royalCrownUrl(level: Int): String = "$HTTP_BASE/royal/crown_${level.coerceIn(0, 5)}.png"
fun royalIconUrl(id: String): String = "$HTTP_BASE/royal/ic_$id.png"

private val RoyalListBg = Color(0xFF176B50)
private val RoyalBarTop = Color(0xFF0F5A49)
private val RoyalBarBottom = Color(0xFF16705A)
private val RoyalTitle = Color(0xFF7FE8B0)

// Har level ke banner ke rang (crown ke rang se milte hue)
private fun royalBannerColors(level: Int): List<Color> = when (level) {
    1 -> listOf(Color(0xFF3FCB9A), Color(0xFF0E6A50))
    2 -> listOf(Color(0xFF2CC0E6), Color(0xFF0B4F70))
    3 -> listOf(Color(0xFF3FB59B), Color(0xFF4B2F86))
    4 -> listOf(Color(0xFF2DC46A), Color(0xFF0A5A34))
    else -> listOf(Color(0xFFD7B22A), Color(0xFF6E2A14))
}

@Composable
fun RoyalLevelScreen(navController: NavController) {
    val royal = RoyalStore.state

    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            when (m) {
                is ServerMessage.ShopStateMsg -> main.post { RoyalStore.state = m.s.royal }
                is ServerMessage.RoyalStateMsg -> main.post { RoyalStore.state = m.r }
                else -> {}
            }
        }
        BackendClient.addListener(l)
        BackendClient.shopGet() // taaza points / level
        onDispose { BackendClient.removeListener(l) }
    }

    Column(Modifier.fillMaxSize().background(RoyalListBg)) {
        // ---- upar ki patti: title + band karo ----
        Box(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(RoyalBarTop, RoyalBarBottom))).statusBarsPadding()
                .padding(vertical = 12.dp)
        ) {
            Text(
                "Royal Level", color = RoyalTitle, fontSize = 26.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.Center)
            )
            com.voiceludo.app.ui.voiceparty.GameCloseIcon(35.dp, Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).clickable { navController.safePop() })
        }

        if (royal.levels.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Loading...", color = Color(0xFFD6F5EA), fontSize = 15.sp)
            }
        } else {
            RoyalPages(royal)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RoyalPages(royal: RoyalState) {
    val count = royal.levels.size
    val startPage = if (royal.level <= 0) 0 else (royal.level - 1).coerceIn(0, count - 1)
    val pager = rememberPagerState(initialPage = startPage) { count }
    val scope = rememberCoroutineScope()

    // Pehli baar jab data aaye to user ke apne level par le jao
    var jumped by remember { mutableStateOf(false) }
    LaunchedEffect(royal.level) {
        if (!jumped) {
            jumped = true
            pager.scrollToPage(startPage)
        }
    }

    HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
        val info = royal.levels[page]
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            RoyalBanner(
                info = info, royal = royal,
                canPrev = page > 0, canNext = page < count - 1,
                onPrev = { scope.launch { pager.animateScrollToPage(page - 1) } },
                onNext = { scope.launch { pager.animateScrollToPage(page + 1) } }
            )
            if (info.level == royal.level && royal.keepUntilMs > 0L) RoyalKeepCard(royal)
            RoyalBenefitGrid(info, royal.level)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun RoyalBanner(info: RoyalLevelInfo, royal: RoyalState, canPrev: Boolean, canNext: Boolean, onPrev: () -> Unit, onNext: () -> Unit) {
    val reached = royal.level >= info.level
    Box(
        Modifier.fillMaxWidth().height(if (info.level == royal.level && royal.untilMs > 0L) 250.dp else 230.dp)
            .background(Brush.verticalGradient(royalBannerColors(info.level)))
    ) {
        // Asli stage jaisi roshni: crown ke peeche ghoomti kirnein, dhadakti roshni, neeche chabutra, uthte sunehre zarre
        StageFx(royalStageStyle(info.level, pedestal = true, cy = 0.34f).let {
            if (reached) it else StageFxStyle(it.glow, it.particle, rays = true, pedestal = true, vignette = true, particles = 10, cy = 0.34f, strength = 0.45f)
        }, Modifier.matchParentSize())
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(18.dp))
            // Jo Royal khula hai uska crown chalta hua (tap karo to Congratulations dobara); baaki par crown image
            if (reached && info.level in 1..5) {
                val fl = androidx.compose.animation.core.rememberInfiniteTransition(label = "crownFloat")
                val dy by fl.animateFloat(-4f, 4f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1600), androidx.compose.animation.core.RepeatMode.Reverse), label = "dy")
                RoyalCrownLive(info.level, 118.dp, Modifier.graphicsLayer { translationY = dy * density }.clickable { RoyalCongratsStore.play(info.level) })
            } else {
                RemoteArt(royalCrownUrl(info.level), Modifier.size(118.dp), ContentScale.Fit)
            }
            // Crown halka sa tairta hai (upar-neeche), naam sunehri dhaat jaisa + gehri kinari (saaf nazar aaye)
            RoyalTitleText("ROYAL ${info.level}")
            Spacer(Modifier.weight(1f))
            Box(Modifier.fillMaxWidth().background(Color(0x66000000)).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (reached) "You have reached this level." else "You haven't reached this level.",
                        color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                    )
                    // Har level par uske points: khula hua = kitne points par khula; agla = ho chuke / chahiye; baaki = kitne chahiye
                    val needTxt = royalNum(info.need)
                    Text(
                        when {
                            reached -> "Unlocked at $needTxt points"
                            info.level == royal.level + 1 -> "${royalNum(royal.points)} / $needTxt points"
                            else -> "Needs $needTxt points"
                        },
                        color = Color(0xFFD4EE72), fontSize = 13.sp, fontWeight = FontWeight.Black
                    )
                    // Waqt wala Royal (admin / Official ne 12h / 24h ... ke liye lagaya): kitna waqt bacha. Waqt poora = server khud hata deta hai.
                    if (info.level == royal.level && royal.untilMs > 0L) {
                        var now by remember { mutableStateOf(System.currentTimeMillis()) }
                        LaunchedEffect(royal.untilMs) {
                            while (true) {
                                now = System.currentTimeMillis()
                                kotlinx.coroutines.delay(30_000L)
                            }
                        }
                        Text(
                            "\u23F3 Ends in " + royalLeftText(royal.untilMs - now),
                            color = Color(0xFFFFD84A), fontSize = 13.sp, fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        // Game ke apne teer (VIP screen wale) — pehle «» akshar the
        if (canPrev) {
            RemoteArt(
                "file:///android_asset/img/vip/arrow_l.webp",
                Modifier.align(Alignment.CenterStart).padding(start = 8.dp, bottom = 40.dp).size(30.dp, 40.dp).clickable { onPrev() },
                ContentScale.Fit
            )
        }
        if (canNext) {
            RemoteArt(
                "file:///android_asset/img/vip/arrow_r.webp",
                Modifier.align(Alignment.CenterEnd).padding(end = 8.dp, bottom = 40.dp).size(30.dp, 40.dp).clickable { onNext() },
                ContentScale.Fit
            )
        }
    }
}

@Composable
private fun RoyalTitleText(text: String) {
    val strokePx = with(androidx.compose.ui.platform.LocalDensity.current) { 3.dp.toPx() }
    Box(contentAlignment = Alignment.Center) {
        Text(
            text, color = Color(0xFF3A1A00),
            style = androidx.compose.ui.text.TextStyle(
                fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp,
                drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = strokePx, join = androidx.compose.ui.graphics.StrokeJoin.Round),
                shadow = androidx.compose.ui.graphics.Shadow(Color(0x99000000), androidx.compose.ui.geometry.Offset(0f, 3f), 5f)
            )
        )
        Text(
            text,
            style = androidx.compose.ui.text.TextStyle(
                fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp,
                brush = Brush.verticalGradient(listOf(Color(0xFFFFFBE0), Color(0xFFFFDA6A), Color(0xFFE59A0C)))
            )
        )
    }
}

// Maintenance: "Keep Royal 1 — buy 2,250 points (~25,700 diamonds) by 3 Mar 2027" + patti (kitne ho gaye)
@Composable
private fun RoyalKeepCard(royal: RoyalState) {
    val left = royal.keepUntilMs - System.currentTimeMillis()
    val days = (left / 86_400_000L).coerceAtLeast(0L)
    val date = java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.ENGLISH).format(java.util.Date(royal.keepUntilMs))
    val done = royal.keepNeed > 0L && royal.keepHave >= royal.keepNeed
    val warn = !done && days <= 30
    val nf = java.text.NumberFormat.getIntegerInstance(java.util.Locale.US)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp).clip(RoundedCornerShape(14.dp))
            .background(if (warn) Color(0x66B3261E) else Color(0x44000000)).padding(12.dp)
    ) {
        Text(
            if (done) "\u2705 Royal ${royal.level} kept for the next ${royal.keepDays} days" else "\u23F3 Keep Royal ${royal.level}: $days days left (until $date)",
            color = if (done) Color(0xFF9BFFC8) else if (warn) Color(0xFFFFD0C8) else Color(0xFFFFD84A),
            fontSize = 14.sp, fontWeight = FontWeight.Black
        )
        if (royal.keepNeed > 0L) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(9.dp)).background(Color(0x55000000))) {
                val f = (royal.keepHave.toFloat() / royal.keepNeed.toFloat()).coerceIn(0f, 1f)
                if (f > 0f) Box(Modifier.fillMaxWidth(f).height(18.dp).clip(RoundedCornerShape(9.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFFE27A), Color(0xFFE0A100)))))
                Text("${nf.format(royal.keepHave.coerceAtMost(royal.keepNeed))} / ${nf.format(royal.keepNeed)} points",
                    color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.Center))
            }
            Spacer(Modifier.height(6.dp))
            val moreD = (royal.keepNeedD - royal.keepHaveD).coerceAtLeast(0L)
            Text(
                if (done) "Done! A new ${royal.keepDays}-day round starts on $date."
                else "Buy about ${nf.format(moreD)} more diamonds (or coins) before $date to keep your Royal. " +
                    "If not, the crown is removed.",
                color = Color(0xFFE8FBEF), fontSize = 12.5.sp
            )
        }
    }
}

@Composable
private fun RoyalBenefitGrid(info: RoyalLevelInfo, myLevel: Int) {
    var open by remember { mutableStateOf<RoyalBenefit?>(null) }
    open?.let { b -> RoyalBenefitDialog(b, myLevel) { open = null } }
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        info.benefits.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (b in row) {
                    Column(Modifier.weight(1f).clickable { open = b }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(62.dp)) {
                            RemoteArt(royalIconUrl(b.id), Modifier.size(62.dp).alpha(if (b.ready) 1f else 0.45f), ContentScale.Fit)
                            // Jo fayda abhi game mein nahi bana: "Soon" (dikhta hai magar kisi ko nahi milta)
                            if (!b.ready) Text(
                                "Soon", color = Color(0xFF3A2800), fontSize = 10.sp, fontWeight = FontWeight.Black,
                                modifier = Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFFFFD84A)).padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            b.name, color = Color(0xFFE8FBEF), fontSize = 14.sp, fontWeight = FontWeight.Black,
                            textAlign = TextAlign.Center, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
                // Aakhri adhuri row mein khali jagah (taake icons barabar chaurai mein rahen)
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// "23h 10m" / "2d 5h" / "8m" — waqt wale Royal ka bacha hua waqt
internal fun royalLeftText(leftMs: Long): String {
    val totalMin = (leftMs.coerceAtLeast(0L) / 60_000L)
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h >= 48 -> "${h / 24}d ${h % 24}h"
        h > 0 -> "${h}h ${m}m"
        totalMin > 0 -> "${m}m"
        else -> "less than a minute"
    }
}

// Fayde par tap: icon, naam, kya milta hai, kis Royal se, aur mere liye chalu hai ya nahi
@Composable
private fun RoyalBenefitDialog(b: RoyalBenefit, myLevel: Int, onDismiss: () -> Unit) {
    val active = RoyalStore.has(b.id)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.clip(RoundedCornerShape(22.dp)).background(Brush.verticalGradient(listOf(Color(0xFF1F8A63), Color(0xFF0F5A40))))
                .border(2.dp, Color(0xFFFFD84A), RoundedCornerShape(22.dp)).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RemoteArt(royalIconUrl(b.id), Modifier.size(84.dp), ContentScale.Fit)
            Spacer(Modifier.height(8.dp))
            Text(b.name, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(b.desc.ifBlank { b.name }, color = Color(0xFFE8FBEF), fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 19.sp)
            Spacer(Modifier.height(12.dp))
            if (b.from > 0) Text("Unlocks at Royal ${b.from}", color = Color(0xFFFFD84A), fontSize = 13.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(6.dp))
            if (!b.ready) Text(
                "\u23F3 Coming soon — not in the game yet",
                color = Color(0xFFFFD84A), fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
            ) else Text(
                if (active) "\u2705 Active for you" else if (myLevel < 1) "\uD83D\uDD12 Locked — get a Royal level to use it" else "\uD83D\uDD12 Not in your Royal level",
                color = if (active) Color(0xFF9BFFC8) else Color(0xFFFFC0B8), fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x55FFFFFF)).clickable { onDismiss() }
                    .padding(horizontal = 26.dp, vertical = 8.dp)
            ) { Text("OK", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black) }
        }
    }
}
