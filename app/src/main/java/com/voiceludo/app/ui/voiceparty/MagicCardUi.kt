package com.voiceludo.app.ui.voiceparty

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voiceludo.app.R
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.MagicItem
import com.voiceludo.app.net.MagicStore
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.ui.common.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ============================================================================
// Magic Card
//   Room mein kisi ki DP par tap -> "Magic Card" -> card chuno -> "Use" -> diamonds katte hain (server) ->
//   card us user ki MIC SEAT ki DP par laga sab ko dikhta hai (jab tak wo mic par baitha hai).
//   Apne par bhi laga sakte ho. Jo mic par nahi, us par nahi lagta.
// Images: assets/magic/m001.webp .. m071.webp (transparent, square, DP ka gol hissa beech mein; MagicCatalog.inner = us gol hisse ka size).
// ============================================================================
object MagicCatalog {
    // Gol hissa (DP ki jagah) card ki chaudai ka kitna hissa. Kai cards ke purane naap chhote the (upar ka "I Love U" /
    // "Me too" / "Sister" jaisa banner gol hisse ka naap kaat deta tha) — DP ring ke andar chhoti aur ird gird khali
    // jagah dikhti thi. Ab har card ki image se dobara naapa: ring ke andar ki asli chaurai (banner wali taraf chhod kar).
    private val innerById: Map<String, Float> = mapOf(
        "m001" to 0.562f,
        "m002" to 0.601f,
        "m003" to 0.617f,
        "m004" to 0.604f,
        "m005" to 0.473f,
        "m006" to 0.57f,
        "m007" to 0.62f,
        "m008" to 0.59f,
        "m009" to 0.473f,
        "m010" to 0.661f,
        "m011" to 0.527f,
        "m012" to 0.556f,
        "m013" to 0.59f,
        "m014" to 0.496f,
        "m015" to 0.543f,
        "m016" to 0.66f,
        "m017" to 0.508f,
        "m018" to 0.566f,
        "m019" to 0.547f,
        "m020" to 0.64f,
        "m021" to 0.619f,
        "m022" to 0.508f,
        "m023" to 0.559f,
        "m024" to 0.613f,
        "m025" to 0.562f,
        "m026" to 0.502f,
        "m027" to 0.477f,
        "m028" to 0.62f,
        "m029" to 0.598f,
        "m030" to 0.522f,
        "m031" to 0.492f,
        "m032" to 0.62f,
        "m033" to 0.49f,
        "m034" to 0.465f,
        "m035" to 0.57f,
        "m036" to 0.515f,
        "m037" to 0.62f,
        "m038" to 0.539f,
        "m039" to 0.657f,
        "m040" to 0.62f,
        "m041" to 0.559f,
        "m042" to 0.509f,
        "m043" to 0.652f,
        "m044" to 0.523f,
        "m045" to 0.617f,
        "m046" to 0.594f,
        "m047" to 0.574f,
        "m048" to 0.614f,
        "m049" to 0.568f,
        "m050" to 0.531f,
        "m051" to 0.531f,
        "m052" to 0.527f,
        "m053" to 0.555f,
        "m054" to 0.564f,
        "m055" to 0.695f,
        "m056" to 0.609f,
        "m057" to 0.547f,
        "m058" to 0.689f,
        "m059" to 0.594f,
        "m060" to 0.551f,
        "m061" to 0.545f,
        "m062" to 0.638f,
        "m063" to 0.602f,
        "m064" to 0.648f,
        "m065" to 0.383f,
        "m066" to 0.706f,
        "m067" to 0.634f,
        "m068" to 0.531f,
        "m069" to 0.57f,
        "m070" to 0.57f,
        "m071" to 0.633f
    )

    fun asset(id: String) = "file:///android_asset/magic/$id.webp"
    // Card ke beech ki gol jagah (DP) card ke poore size ka kitna hissa hai
    fun inner(id: String): Float = innerById[id] ?: 0.58f

    // Card ka poora size (maxTotal se bada kabhi nahi). Pehle card DP ke hisaab se ~95dp tak ban jata tha
    // aur neeche naam + aas paas ki seat par chadh jata tha.
    fun total(id: String, photoSize: Dp, maxTotal: Dp): Dp = minOf(photoSize / inner(id), maxTotal)

    // Card laga ho to DP kitni badi dikhe: bilkul card ke beech wale gol hisse jitni.
    // Card chhota hua to DP bhi utni chhoti — taake card ki border DP ke upar na aaye (DP poori nazar aaye).
    fun photoInside(id: String, photoSize: Dp, maxTotal: Dp): Dp =
        if (id.isBlank()) photoSize else minOf(photoSize, total(id, photoSize, maxTotal) * inner(id))

    // Mic seat ke liye: DP HAR card par ek jitni (dpTarget) rehti hai, card us ke hisaab se bada hota hai.
    // Pehle card 70dp par ruk jata aur DP card ke gol hisse jitni ban jati — chhote gol hisse wale cards
    // (I Love U, Me too, sher, Sister/Brother ...) par DP 26-35dp reh jati thi. Ab card maxTotal tak bada ho sakta hai;
    // sirf bahut chhote gol hisse wale 2-3 cards par (maxTotal ki hadd lagne se) DP thodi si chhoti hoti hai.
    // fit = DP gol hisse se kitni badi (kinara frame ke neeche chhupe). Wapas: (card ka size, DP ka size)
    // Jis card ka gol hissa pehle se bada tha (purane hisaab mein DP dpTarget se badi aati thi) us par purana hisaab hi —
    // koi card DP ko pehle se chhota na kare. (seatSize = khali seat ki DP, oldMax = purani card hadd 70dp)
    fun seatSizes(id: String, dpTarget: Dp, maxTotal: Dp, fit: Float, seatSize: Dp, oldMax: Dp): Pair<Dp, Dp> {
        val hole = inner(id) * fit
        val oldCard = minOf(seatSize / hole, oldMax)
        val oldDp = minOf(seatSize, oldCard * hole)
        if (oldDp >= dpTarget) return oldCard to oldDp
        val card = minOf(dpTarget / hole, maxTotal)
        return card to minOf(dpTarget, card * hole)
    }
}

// DP ke gird laga Magic Card. photoSize = DP ka size; card uske ird gird bahar tak faila hota hai (maxTotal se bada nahi).
// Box ke andar centre mein rakho. Mic seat par card DP ke BAAD draw hota hai (DP ke UPAR / saamne); card ka beech
// transparent hai aur DP photoInside jitni rakhi jati hai taake frame ke andar fit ho.
@Composable
fun MagicCardOverlay(cardId: String, photoSize: Dp, maxTotal: Dp, modifier: Modifier = Modifier, size: Dp = Dp.Unspecified) {
    if (cardId.isBlank()) return
    // size diya ho (mic seat: MagicCatalog.seatSizes) to wahi, warna purana hisaab
    val total = if (size != Dp.Unspecified) size else MagicCatalog.total(cardId, photoSize, maxTotal)
    AsyncImage(
        model = MagicCatalog.asset(cardId), contentDescription = null,
        modifier = modifier.requiredSize(total), contentScale = ContentScale.Fit
    )
}

private val McPanelTop = Color(0xFF101D23)
private val McPanelBottom = Color(0xFF192844)
private val McTile = Color(0xFF173A5E)
private val McTileLine = Color(0xFF2C6AA3)
private val McGold = Color(0xFFFFD84A)

@Composable
private fun McPrice(price: Long) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.pf_diamond), null, Modifier.size(14.dp), contentScale = ContentScale.Fit)
        Spacer(Modifier.width(3.dp))
        Text("$price", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
    }
}

// Neeche se khulne wali Magic Card list. target = jis user par lagana hai (mic par baitha hua).
@Composable
internal fun MagicCardSheet(targetName: String, targetGameId: Long, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var picked by remember { mutableStateOf<MagicItem?>(null) }
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.7f).dp

    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            when {
                // Server ne mana kiya (diamonds kam / user mic se utar gaya ...) -> toast
                m is ServerMessage.Err -> main.post { Toast.makeText(context, m.message, Toast.LENGTH_SHORT).show() }
            }
        }
        BackendClient.addListener(l)
        BackendClient.magicList() // qeemat server se (100 / 170, panel se badal sakti hai)
        onDispose { BackendClient.removeListener(l) }
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xB0000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            Modifier.fillMaxWidth().background(McPanelTop).navigationBarsPadding()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .padding(horizontal = 12.dp).padding(top = 14.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Magic Card", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
            Text(
                "For $targetName", color = Color(0xFFB9BCE8), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text("Each card lasts 10 minutes", color = McGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            // Is user par pehle se laga card (agar hai): kaun sa + kitne minute baqi. Naya card lagao to purana hat jata hai.
            val activeCard = MagicStore.cardOf(targetGameId)
            if (activeCard.isNotBlank()) {
                val leftMin = ((MagicStore.secondsLeft(targetGameId) + 59L) / 60L).coerceAtLeast(1L)
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x332FA4FF)).padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(model = MagicCatalog.asset(activeCard), contentDescription = null, modifier = Modifier.size(28.dp), contentScale = ContentScale.Fit)
                    Spacer(Modifier.width(6.dp))
                    Text("Active now \u2022 $leftMin min left \u2022 a new card replaces it", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(10.dp))
            val cards = MagicStore.cards
            if (cards.isEmpty()) {
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    Text(if (MagicStore.loaded) "No Magic Cards right now" else "Loading...", color = Color(0xFFB9BCE8), fontSize = 14.sp)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxWidth().height(maxH),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(cards, key = { it.id }) { c ->
                        val sel = picked?.id == c.id
                        Column(
                            Modifier.clip(RoundedCornerShape(12.dp)).background(if (sel) Color(0xFF24518A) else McTile)
                                .border(if (sel) 2.dp else 1.dp, if (sel) McGold else McTileLine, RoundedCornerShape(12.dp))
                                .clickable { SoundManager.playClick(); picked = c }.padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AsyncImage(
                                model = MagicCatalog.asset(c.id), contentDescription = null,
                                modifier = Modifier.fillMaxWidth().aspectRatio(1f), contentScale = ContentScale.Fit
                            )
                            Spacer(Modifier.height(4.dp))
                            McPrice(c.price)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            // Use button: card chuna ho tabhi; qeemat dikhti hai
            val p = picked
            Box(
                Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp))
                    .background(if (p != null) Color(0xFF2FA4FF) else Color(0xFF3A4A5E))
                    .clickable(enabled = p != null) {
                        SoundManager.playClick()
                        if (p != null) {
                            BackendClient.magicUse(p.id, targetGameId)
                            onDismiss()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (p != null) "Use" else "Choose a card", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                    if (p != null) {
                        Spacer(Modifier.width(8.dp))
                        Image(painterResource(R.drawable.pf_diamond), null, Modifier.size(16.dp), contentScale = ContentScale.Fit)
                        Spacer(Modifier.width(3.dp))
                        Text("${p.price}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

// Magic Card lagte hi room mein SAB ke saamne bada card (kaun sa card, kis ne kis par, 10 min) — ~3.5 sec phir khud gayab.
// Tap ko nahi rokta (neeche room chalta rehta hai). Server: "party_magic" -> MagicStore.announce.
@Composable
fun MagicAnnounceOverlay() {
    val a = MagicStore.announce ?: return
    androidx.compose.runtime.key(a.nonce) {
        val scale = remember { androidx.compose.animation.core.Animatable(0.3f) }
        val alpha = remember { androidx.compose.animation.core.Animatable(0f) }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            launch { alpha.animateTo(1f, androidx.compose.animation.core.tween(250)) }
            scale.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 300f))
            delay(3000)
            alpha.animateTo(0f, androidx.compose.animation.core.tween(400))
            MagicStore.clearAnnounce(a.nonce)
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value; this.alpha = alpha.value }
                    .clip(RoundedCornerShape(18.dp)).background(Color(0xCC0B1530))
                    .border(1.5.dp, McGold, RoundedCornerShape(18.dp))
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Magic Card", color = McGold, fontSize = 16.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(6.dp))
                AsyncImage(
                    model = MagicCatalog.asset(a.card), contentDescription = null,
                    modifier = Modifier.size(170.dp), contentScale = ContentScale.Fit
                )
                Spacer(Modifier.height(6.dp))
                val who = when {
                    a.byName.isNotBlank() && a.toName.isNotBlank() -> "${a.byName}  \u2794  ${a.toName}"
                    a.toName.isNotBlank() -> a.toName
                    else -> ""
                }
                if (who.isNotBlank()) Text(
                    who, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                )
                val mins = (a.seconds / 60L).coerceAtLeast(1L)
                Text("for $mins minutes", color = Color(0xFFB9BCE8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
