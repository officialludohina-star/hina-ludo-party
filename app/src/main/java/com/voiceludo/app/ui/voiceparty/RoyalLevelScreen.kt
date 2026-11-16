package com.voiceludo.app.ui.voiceparty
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
            Text(
                "\u2715", color = RoyalTitle, fontSize = 28.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).clickable { navController.safePop() }
            )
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
            RoyalBenefitGrid(info)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun RoyalBanner(info: RoyalLevelInfo, royal: RoyalState, canPrev: Boolean, canNext: Boolean, onPrev: () -> Unit, onNext: () -> Unit) {
    val reached = royal.level >= info.level
    Box(
        Modifier.fillMaxWidth().height(230.dp).background(Brush.verticalGradient(royalBannerColors(info.level)))
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(18.dp))
            // Jo Royal khula hai uska crown chalta hua (tap karo to Congratulations dobara); baaki par crown image
            if (reached && info.level in 1..5) {
                RoyalCrownLive(info.level, 118.dp, Modifier.clickable { RoyalCongratsStore.play(info.level) })
            } else {
                RemoteArt(royalCrownUrl(info.level), Modifier.size(118.dp), ContentScale.Fit)
            }
            Text("ROYAL ${info.level}", color = Color(0xFFE9C96A), fontSize = 20.sp, fontWeight = FontWeight.Black)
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
                }
            }
        }
        if (canPrev) {
            Text(
                "\u00AB", color = Color(0xCCFFFFFF), fontSize = 34.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 10.dp, bottom = 40.dp).clickable { onPrev() }
            )
        }
        if (canNext) {
            Text(
                "\u00BB", color = Color(0xCCFFFFFF), fontSize = 34.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp, bottom = 40.dp).clickable { onNext() }
            )
        }
    }
}

@Composable
private fun RoyalBenefitGrid(info: RoyalLevelInfo) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        info.benefits.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (b in row) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        RemoteArt(royalIconUrl(b.id), Modifier.size(62.dp), ContentScale.Fit)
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
