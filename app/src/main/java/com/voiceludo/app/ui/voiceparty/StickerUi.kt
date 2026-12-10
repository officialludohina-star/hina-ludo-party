package com.voiceludo.app.ui.voiceparty

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import com.voiceludo.app.net.ServerMessage
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.voiceludo.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voiceludo.app.ui.common.AsyncImage
import com.voiceludo.app.ui.common.OfficialLogo
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.AppConfigStore
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.ui.ludo.coinIconUrl
import com.voiceludo.app.ui.ludo.formatCoins
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ============================================================================
// Room GIFTS — gift icon dabao -> neeche sheet: har gift ka naam + price (diamond/coin icon ke saath).
// Gift select karo -> uske gird ring ghoomti hai + icon dhadakta hai. Neeche Send dabao ->
// room ke sab logon ki screen par woh gift animation ke saath aata hai.
//
//   Tasveerein : app/src/main/assets/stickers/s001.webp ... s144.webp (transparent)
//   Bhejna     : BackendClient.partySticker("s017", count) -> server -> "party_sticker" sab ko
//   Naam / price badalna ho : neeche GIFTS list mein (order = s001, s002, ... s144)
//   Naya gift jodna ho: file s145.webp assets/stickers mein rakho, GIFTS mein ek Gift(...) jodo,
//                       STICKER_COUNT 145 karo aur backend party.go mein partyStickerCount bhi 145 karo.
// ============================================================================

const val STICKER_COUNT = 144

data class PartyStickerEvent(val id: Long, val name: String, val stickerId: String, val count: Int = 1, val toName: String = "")

// Bade gift ki patti (upar chalti hai)
data class GiftBannerEvent(val id: Long, val name: String, val toName: String, val giftId: String, val giftName: String, val count: Int = 1, val roomId: String = "", val officialUser: Boolean = false)

// Gift kis ko bheja ja sakta hai (mic par baithe DUSRE log)
data class GiftRecipient(val gameId: Long, val name: String, val avatar: String)

// "Everyone" chunne par onSend ko yahi gameId milta hai: room ke saare active log (apne aap ko chhod kar) ko gift jata hai
const val GIFT_EVERYONE = -1L

// Server ki asli gift list + prices. Khali ho to neeche ki local list dikhti hai; katta HAMESHA server ke price par hai.
val giftPrices = mutableStateMapOf<String, ServerMessage.PartyGiftInfo>()

// Gift sheet ke 3 tab ki hadd (server / admin panel Settings se): Small <= giftTabSmallMax, Big >= giftTabBigMin, baaki Popular
var giftTabSmallMax by mutableStateOf(999)
var giftTabBigMin by mutableStateOf(6000)

// Backpack (CDK se mile gifts) — server "bag" message se bharta hai (cdk.go). Gift sheet ka "Bag" tab yahi dikhata hai.
val bagItems = mutableStateListOf<ServerMessage.BagItem>()
// Gift sheet ki yaad (app chalne tak): pichli dafa jis ko bheja / jo gift / jo tab — dobara kholo to wahi chuna hua
// (har dafa banda dhoondna na pade).
@Volatile var lastGiftTo = 0L
@Volatile var lastGiftSel = -1
@Volatile var lastGiftTab = 0
var bagDays by mutableStateOf(15)

fun stickerId(n: Int): String = "s" + n.toString().padStart(3, '0')
fun stickerUrl(id: String): String = "file:///android_asset/stickers/$id.webp"

// price: diamond mein (coin = true ho to coin mein). Naam wahi jo gift-list mein dikhta hai.
private data class Gift(val name: String, val price: Int, val coin: Boolean = false)

// Hataye gaye gifts (list mein nahi dikhte)
private val REMOVED_GIFTS = setOf("s077", "s079", "s104", "s107", "s116", "s118", "s140", "s142")

private val GIFTS = listOf(
    Gift("Balloons", 1000, true), Gift("Racing Hearts", 5999), Gift("Sleepy Lamb", 1299), Gift("Evening Date", 2999), Gift("Avocado", 9), Gift("Honey Jar", 19), Gift("Candle Dinner", 5999), Gift("Cheeky Rooster", 29),
    Gift("Watermelon", 3), Gift("Moon Dolphin", 5999), Gift("Crystal Goblet", 5999), Gift("Cola Bottle", 9), Gift("Beach Walk", 3999), Gift("Tomato Splat", 1099), Gift("Surfing", 3999), Gift("Golden Glove", 199),
    Gift("Winged Trophy", 1299), Gift("Sunset Love", 2999), Gift("Dancing Bear", 1099), Gift("Blazing Car", 5999), Gift("Cold Drinks", 9), Gift("Heart Gem", 29), Gift("Teddy Car", 29), Gift("Gold Medal", 399),
    Gift("Ferris Wheel", 169999), Gift("Taco", 47500, true), Gift("Jet Squad", 169999), Gift("Carousel", 34999), Gift("Royal Throne", 54999), Gift("Hand Heart", 1999), Gift("Wolf & Moon", 43999), Gift("Beach Island", 169999),
    Gift("Forever Love", 2999), Gift("Night Yacht", 6999), Gift("Neon Love", 199999), Gift("Donkey", 399), Gift("Dream Castle", 199999), Gift("Hi", 9), Gift("Fire Bike", 7999), Gift("Helicopter", 6999),
    Gift("Hologram Hand", 13999), Gift("Blue Rose", 199), Gift("Cute Croc", 9), Gift("Finger Heart", 9), Gift("Fire Lion", 43999), Gift("Cupid's Arrow", 1999), Gift("Neon Racer", 13999), Gift("Candy Bowl", 1099),
    Gift("Love Gift", 1299), Gift("Kiss", 399), Gift("Pink Supercar", 13999), Gift("Crow", 9), Gift("Butterfly", 19), Gift("Yellow Racer", 6999), Gift("Golden Limo", 8999), Gift("Heart Teddy", 3999),
    Gift("Bubble Gun", 4999), Gift("Pegasus", 6999), Gift("Crystal Heart", 1999), Gift("Golden Racer", 5999), Gift("Night Racer", 169999), Gift("Heart Ring", 15999), Gift("Castle Love", 9999), Gift("White Tiger", 6999),
    Gift("Polar Bear", 5999), Gift("Peacock", 2999), Gift("Heart for You", 5999), Gift("Golden Crown", 2999), Gift("Gold Yacht", 7999), Gift("Black Panther", 8999), Gift("Couple Hug", 5999), Gift("Red Supercar", 5999),
    Gift("Moon Dance", 5999), Gift("Winner Cards", 2999), Gift("Football Star", 6999), Gift("Black Sedan", 5999), Gift("Phoenix", 6999), Gift("Ferris Date", 5999), Gift("Treasure Chest", 5999), Gift("Chocolate Heart", 1299),
    Gift("Rose Letter", 399), Gift("Wedding Couple", 8999), Gift("Red Rose", 19), Gift("Blue Moon Love", 5999), Gift("Sunset Yacht", 5999), Gift("Rose Bouquet", 3999), Gift("Blue SUV", 5999), Gift("Muscle Car", 5999),
    Gift("Lion King", 8999), Gift("Red Superbike", 6999), Gift("Golden Eagle", 8999), Gift("Rose Embrace", 5999), Gift("Royal Crown", 6999), Gift("Fire Dragon", 7999), Gift("Private Jet", 6999), Gift("Love Bear", 399),
    Gift("Jet Ski", 6999), Gift("Gold Bars", 5999), Gift("Thunder Mech", 6999), Gift("I LOVE YOU!", 5999), Gift("Love Birds", 399), Gift("Love Rings", 5999), Gift("Diamond Swan", 99), Gift("Galaxy Rose", 5999),
    Gift("Golden Trophy", 999), Gift("Fireworks", 4999), Gift("Flying Carpet", 5999), Gift("Blue Necklace", 199), Gift("Dubai Wheel", 5999), Gift("Skyline Show", 5999), Gift("Mini Carousel", 99), Gift("Flower Tram", 6999),
    Gift("Sorry Letter", 999), Gift("Heart Shake", 999), Gift("Leopard King", 8999), Gift("Flame Dragon", 5999), Gift("Cute Snowman", 99), Gift("Night Chopper", 5999), Gift("Tea Time", 399), Gift("Surprise Gift", 399),
    Gift("Winged Heart", 13999), Gift("Choco Shake", 699), Gift("Speed Racer", 5999), Gift("Extinguisher", 699), Gift("Double Hearts", 2999), Gift("Green Deer", 399), Gift("Love Envelope", 999), Gift("Thank You Note", 999),
    Gift("Golden Deer", 4999), Gift("Gold Supercar", 5999), Gift("Mystery Box", 299), Gift("Desert Camels", 1299), Gift("Love Cruise", 4999), Gift("Golden Lion", 699), Gift("Magic Castle", 5999), Gift("Disco Ball", 999),
    Gift("Blue Star", 799), Gift("Baby Dragon", 69), Gift("Gala Couple", 5999), Gift("Palm Tree", 3999), Gift("Fire Phoenix", 5999), Gift("Sky Fleet", 5999), Gift("Love Jeep", 8999), Gift("Heartbeat", 29)
)

private val GIFT_COUNTS = listOf(1, 5, 10, 20, 50, 99)

private fun giftAt(idx: Int): Gift {
    val g0 = GIFTS[idx]
    val sg = giftPrices[stickerId(idx + 1)] ?: return g0
    return Gift(sg.name.ifBlank { g0.name }, sg.price.toInt(), sg.coins)
}
// 0 = Small, 1 = Popular, 2 = Big (coins wale gifts hamesha Small mein)
private fun giftTier(idx: Int): Int {
    val g = giftAt(idx)
    return when {
        g.coin -> 0
        g.price <= giftTabSmallMax -> 0
        g.price >= giftTabBigMin -> 2
        else -> 1
    }
}
private val GEM_TEXT = Color(0xFF3FC3FF)
private val COIN_TEXT = Color(0xFFFFD700)

// ---- Icons: diamond = wohi jo home/profile par hai (admin panel "gemPill"), coin = "coinPill" ----
@Composable
private fun CoinIcon(size: Dp) {
    val url = coinIconUrl()
    AsyncImage(model = url, contentDescription = null, modifier = Modifier.size(size))
}

// internal: CDK ke Rewards screen (YallaHomeScreen) par bhi yahi ASLI diamond lagta hai
@Composable
internal fun GemIcon(size: Dp) {
    val url = AppConfigStore.element("gemPill").image
    if (url.isNotBlank()) {
        AsyncImage(model = url, contentDescription = null, modifier = Modifier.size(size))
    } else {
        // Panel mein image na ho to game ka apna heera (pf_diamond — wahi jo profile / home par hai)
        GameGemIcon(size)
    }
}

@Composable
private fun PriceTag(price: Int, coin: Boolean, iconSize: Dp, fontSize: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (coin) CoinIcon(iconSize) else GemIcon(iconSize)
        Spacer(Modifier.width(3.dp))
        Text(
            price.toString(), color = if (coin) COIN_TEXT else GEM_TEXT,
            fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold, maxLines = 1
        )
    }
}

@Composable
private fun BalancePill(coin: Boolean) {
    val text = if (coin) BackendClient.coinsText.ifBlank { formatCoins(BackendClient.coins) }
    else BackendClient.diamondsText.ifBlank { formatCoins(BackendClient.diamonds) }
    // Pill zyada se zyada 110dp; rakam kitni bhi badi ho, andar hi rahe (font khud chhota hota hai)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(30.dp).widthIn(max = 110.dp).clip(RoundedCornerShape(15.dp))
            .background(Color(0x33FFFFFF)).padding(horizontal = 9.dp)
    ) {
        if (coin) CoinIcon(16.dp) else GemIcon(16.dp)
        Spacer(Modifier.width(4.dp))
        com.voiceludo.app.ui.common.FitText(
            text, color = if (coin) COIN_TEXT else GEM_TEXT, maxFontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

// Select hue gift ke gird ghoomti rangeen ring + halki chamak
private fun Modifier.selectedRing(angle: Float, glow: Float): Modifier = drawBehind {
    val r = 16.dp.toPx()
    val bw = 2.5.dp.toPx()
    drawRoundRect(
        brush = Brush.radialGradient(
            listOf(Color(0xFF4FA3FF).copy(alpha = 0.16f + 0.22f * glow), Color.Transparent),
            center = center, radius = size.maxDimension * 0.8f
        ),
        cornerRadius = CornerRadius(r, r)
    )
    val outer = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r, r))) }
    val inner = Path().apply {
        addRoundRect(RoundRect(bw, bw, size.width - bw, size.height - bw, CornerRadius(r - bw, r - bw)))
    }
    val ring = Path.combine(PathOperation.Difference, outer, inner)
    clipPath(ring) {
        rotate(angle, pivot = center) {
            drawCircle(
                brush = Brush.sweepGradient(
                    listOf(
                        Color(0xFF4FA3FF), Color(0xFF00E5FF), Color(0xFFFFD700),
                        Color(0xFFFF4FD8), Color(0xFF4FA3FF)
                    ),
                    center = center
                ),
                radius = size.maxDimension, center = center
            )
        }
    }
}

@Composable
private fun GiftCell(idx: Int, selected: Boolean, onClick: () -> Unit) {
    val g = giftAt(idx)
    var pulse = 1f
    var angle = 0f
    if (selected) {
        val t = rememberInfiniteTransition(label = "giftSel")
        val s by t.animateFloat(
            1f, 1.08f, infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse"
        )
        val a by t.animateFloat(
            0f, 360f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "ring"
        )
        pulse = s
        angle = a
    }
    @Suppress("UNUSED_VARIABLE") val glow = ((pulse - 1f) / 0.08f).coerceIn(0f, 1f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) Brush.verticalGradient(listOf(Color(0x40FFC93C), Color(0x14FFC93C)))
                else Brush.verticalGradient(listOf(Color(0x14FFFFFF), Color(0x08FFFFFF)))
            )
            .border(
                if (selected) 1.6.dp else 1.dp,
                if (selected) Brush.verticalGradient(listOf(Color(0xFFFFE27A), Color(0xFFE0A400))) else Brush.verticalGradient(listOf(Color(0x22FFFFFF), Color(0x0AFFFFFF))),
                RoundedCornerShape(14.dp)
            )
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() }
            .padding(horizontal = 3.dp, vertical = 6.dp)
    ) {
        AsyncImage(
            model = stickerUrl(stickerId(idx + 1)), contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).padding(8.dp)
                .graphicsLayer { scaleX = pulse; scaleY = pulse }
        )
        Text(
            g.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(2.dp))
        PriceTag(g.price, g.coin, 13.dp, 12)
    }
}

// ---- Neeche ka sheet: 4 gifts ek line mein (naam + price), upar-neeche scroll, neeche Send bar ----
@Composable
fun StickerSheet(
    recipients: List<GiftRecipient>, onSend: (String, Int, Long) -> Unit, onDismiss: () -> Unit, initialTo: Long = 0L,
    everyoneCount: Int = 0,   // room mein apne ilawa kitne log hain; 0 ho to "Everyone" option nahi dikhta
    onSendBag: ((String, Int, Long) -> Unit)? = null // Backpack se bhejna (null = "Bag" tab nahi dikhta)
) {
    BackHandler { onDismiss() }
    LaunchedEffect(Unit) { BackendClient.partyGifts(); if (onSendBag != null) BackendClient.bagList() } // server se asli prices + bag
    // Bag ki list server se aaye to yahan bharo (sheet khuli ho tab)
    DisposableEffect(Unit) {
        val l: com.voiceludo.app.net.ServerListener = { m ->
            if (m is ServerMessage.Bag) { bagItems.clear(); bagItems.addAll(m.items); bagDays = m.days }
        }
        BackendClient.addListener(l)
        onDispose { BackendClient.removeListener(l) }
    }
    var sel by remember { mutableStateOf(lastGiftSel) }
    var selBag by remember { mutableStateOf("") } // Bag tab mein chuna hua gift id
    var tab by remember { mutableStateOf(if (lastGiftTab == 3 && onSendBag == null) 0 else lastGiftTab) } // 0 Small, 1 Popular, 2 Big, 3 Bag
    // Pehle se chuna banda: return-gift / user card se aaya ho to wo, warna PICHLI DAFA wala (lastGiftTo)
    var toId by remember { mutableStateOf(if (initialTo != 0L) initialTo else lastGiftTo) }
    LaunchedEffect(toId) { if (toId != 0L) lastGiftTo = toId }
    LaunchedEffect(sel, tab) { lastGiftSel = sel; lastGiftTab = tab }
    val to = when {
        toId == GIFT_EVERYONE && everyoneCount > 0 -> GIFT_EVERYONE
        recipients.any { it.gameId == toId } -> toId
        else -> recipients.firstOrNull()?.gameId ?: 0L
    }
    var countIdx by remember { mutableStateOf(0) }
    val count = GIFT_COUNTS[countIdx]
    Box(Modifier.fillMaxSize()) {
        // Piche andhera — us par tap = sheet band
        Box(
            Modifier.fillMaxSize().background(Color(0x66000000)).clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null
            ) { onDismiss() }
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.6f)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF2A1F55), Color(0xFF1A1438), Color(0xFF110D26))))
                .border(1.dp, Brush.verticalGradient(listOf(Color(0x66B9A6FF), Color(0x00B9A6FF))), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .pointerInput(Unit) { detectTapGestures { } } // sheet par tap piche wale tak na jaye
                .navigationBarsPadding()
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 7.dp).size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x55FFFFFF)))
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Gifts", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.weight(1f)
                )
                BalancePill(coin = true)
                Spacer(Modifier.width(6.dp))
                BalancePill(coin = false)
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(Color(0x33FFFFFF)).clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) { com.voiceludo.app.ui.voiceparty.GameCloseIcon(18.dp) }
            }
            // 3 tab: Small / Popular / Big (gift ki list teen hisson mein)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                (if (onSendBag != null) listOf("Small", "Popular", "Big", "\uD83C\uDF92 Bag") else listOf("Small", "Popular", "Big")).forEachIndexed { t, label ->
                    val isBag = t == 3
                    Box(
                        Modifier.weight(1f).height(36.dp)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { SoundManager.playClick(); tab = t; if (isBag) BackendClient.bagList() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (tab == t) (if (isBag) Color(0xFFD9B8FF) else Color(0xFFFFD54A)) else Color(0xFF9C95C2),
                            fontSize = if (tab == t) 15.sp else 14.sp, fontWeight = FontWeight.Black, maxLines = 1)
                        // chuna hua tab: neeche chamakti lakeer
                        if (tab == t) Box(
                            Modifier.align(Alignment.BottomCenter).size(26.dp, 3.dp).clip(RoundedCornerShape(2.dp))
                                .background(Brush.horizontalGradient(if (isBag) listOf(Color(0xFFB06BFF), Color(0xFF7B3DFF)) else listOf(Color(0xFFFFE27A), Color(0xFFFFA000))))
                        )
                        // Bag mein gift hon to chhota laal nishan
                        if (isBag && bagItems.isNotEmpty() && tab != 3) {
                            Box(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 10.dp).size(8.dp).clip(CircleShape).background(Color(0xFFFF3B5C)))
                        }
                    }
                }
            }
            if (tab == 3) {
                BagGrid(selBag, Modifier.weight(1f).fillMaxWidth()) { id -> SoundManager.playClick(); selBag = if (selBag == id) "" else id }
            } else key(tab) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                // Server ne jo gift band kar diye wo na dikhein (list aane ke baad)
                val visible = (0 until GIFTS.size).filter { stickerId(it + 1) !in REMOVED_GIFTS && (giftPrices.isEmpty() || giftPrices.containsKey(stickerId(it + 1))) && giftTier(it) == tab }
                items(visible.size) { k ->
                    val i = visible[k]
                    GiftCell(i, selected = sel == i) {
                        SoundManager.playClick()
                        sel = if (sel == i) -1 else i
                    }
                }
            }
            }
            // ---- Kisko bhejna hai: room ke log (apne aap ko bhi — "Me" naam se) ----
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("To", color = Color(0xFFBBC6E0), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                if (recipients.isEmpty()) {
                    Text("No one is in this room yet", color = Color(0xFF8E9AB8), fontSize = 12.sp)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Sab se pehle "Everyone": room ke saare active logon ko (har ek ko gift, har ek ki price katti hai)
                        if (everyoneCount > 0) item {
                            val on = to == GIFT_EVERYONE
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.width(56.dp).clickable(
                                    interactionSource = remember { MutableInteractionSource() }, indication = null
                                ) { SoundManager.playClick(); toId = GIFT_EVERYONE }
                            ) {
                                Box(
                                    Modifier.size(42.dp).clip(CircleShape)
                                        .background(Color(0xFF2E2560))
                                        .border(2.dp, if (on) Color(0xFFFFC21A) else Color(0x33FFFFFF), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) { SvgaAssetBadge("svga/room_member_group_icon.svga", 34.dp) } // game ka "sab log" icon
                                Text(
                                    "Everyone", color = if (on) Color.White else Color(0xFFBBC6E0), fontSize = 10.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                                )
                            }
                        }
                        items(recipients.size) { k ->
                            val u = recipients[k]
                            val on = u.gameId == to
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.width(56.dp).clickable(
                                    interactionSource = remember { MutableInteractionSource() }, indication = null
                                ) { SoundManager.playClick(); toId = u.gameId }
                            ) {
                                Box(Modifier.size(44.dp)) {
                                    Box(
                                        Modifier.align(Alignment.Center).size(42.dp).clip(CircleShape)
                                            .border(2.dp, if (on) Brush.verticalGradient(listOf(Color(0xFFFFE27A), Color(0xFFE0A400))) else Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color(0x33FFFFFF))), CircleShape)
                                            .padding(2.dp).clip(CircleShape)
                                    ) { AvatarImage(u.avatar, 38.dp) }
                                    if (on) Box(
                                        Modifier.align(Alignment.BottomEnd).size(15.dp).clip(CircleShape).background(Color(0xFFFFC21A)).border(1.dp, Color(0xFF1A1438), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) { Text("\u2713", color = Color(0xFF3A2500), fontSize = 9.sp, fontWeight = FontWeight.Black) }
                                }
                                Text(
                                    u.name, color = if (on) Color.White else Color(0xFFBBC6E0), fontSize = 10.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
            // ---- Neeche bar: selected gift | quantity | Send ----
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(23.dp))
                        .background(Color(0x1AFFFFFF)).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(23.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    val bagSel = if (tab == 3) bagItems.firstOrNull { it.gift == selBag } else null
                    if (tab == 3) {
                        if (bagSel == null) {
                            Text(if (bagItems.isEmpty()) "Bag is empty" else "Pick a gift", color = Color(0xFFBBC6E0), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Text(
                                bagSel.name.ifBlank { bagSel.gift }, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(8.dp))
                            val need = count.toLong() * (if (to == GIFT_EVERYONE) everyoneCount.coerceAtLeast(1) else 1)
                            Text(
                                if (need > bagSel.count) "Need $need \u00b7 have ${bagSel.count}" else "FREE \u00b7 ${bagSel.count} left",
                                color = if (need > bagSel.count) Color(0xFFFF8A95) else Color(0xFFD7B8FF), fontSize = 12.sp, fontWeight = FontWeight.Black
                            )
                        }
                    } else if (sel < 0) {
                        Text("--", color = Color(0xFFBBC6E0), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    } else {
                        val g = giftAt(sel)
                        Text(
                            g.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(8.dp))
                        // Everyone: har bande ko gift jata hai, isliye total = price x quantity x logon ki ginti
                        PriceTag(g.price * count * (if (to == GIFT_EVERYONE) everyoneCount else 1), g.coin, 14.dp, 13)
                    }
                }
                Row(
                    Modifier.height(46.dp).clip(RoundedCornerShape(23.dp))
                        .background(Color(0x1AFFFFFF)).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(23.dp))
                        .clickable { SoundManager.playClick(); countIdx = (countIdx + 1) % GIFT_COUNTS.size }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("x$count", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.width(6.dp))
                    Text("^", color = Color(0xFFBBC6E0), fontSize = 15.sp, fontWeight = FontWeight.Black)
                }
                // Bag tab: ek bande ko ya Everyone (har bande ko count) — bag mein utne gift hon
                val bagNeed = count.toLong() * (if (to == GIFT_EVERYONE) everyoneCount.coerceAtLeast(1) else 1)
                val bagOk = tab == 3 && onSendBag != null && to != 0L &&
                    (bagItems.firstOrNull { it.gift == selBag }?.count ?: 0L) >= bagNeed
                val canSend = if (tab == 3) bagOk else (sel >= 0 && to != 0L)
                Box(
                    Modifier.height(46.dp).width(92.dp).clip(RoundedCornerShape(23.dp))
                        .background(
                            Brush.horizontalGradient(
                                if (canSend && tab == 3) listOf(Color(0xFFB06BFF), Color(0xFF7B3DFF))
                                else if (canSend) listOf(Color(0xFFFFD54A), Color(0xFFFFA000))
                                else listOf(Color(0x55FFD54A), Color(0x55FFA000))
                            )
                        )
                        .clickable(enabled = canSend) {
                            SoundManager.playClick()
                            if (tab == 3) onSendBag?.invoke(selBag, count, to) else onSend(stickerId(sel + 1), count, to)
                        },
                    contentAlignment = Alignment.Center
                ) { Text("Send", color = if (tab == 3) Color.White else Color(0xFF4A2C00), fontSize = 17.sp, fontWeight = FontWeight.Black) }
            }
        }
    }
}

// ---- Backpack grid: CDK se mile gifts — tasveer, naam, "xN", aur kitne din baqi ----
@Composable
private fun BagGrid(selected: String, modifier: Modifier, onPick: (String) -> Unit) {
    if (bagItems.isEmpty()) {
        Column(
            modifier.padding(vertical = 34.dp, horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("\uD83C\uDF92", fontSize = 40.sp)
            Spacer(Modifier.height(8.dp))
            Text("Your Backpack is empty", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(4.dp))
            Text(
                "Redeem a CDK code in Settings to get free gifts. Gifts stay here for $bagDays days.",
                color = Color(0xFF9AA6C4), fontSize = 12.sp, textAlign = TextAlign.Center
            )
        }
        return
    }
    val now = System.currentTimeMillis()
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
    ) {
        items(bagItems.size) { k ->
            val it = bagItems[k]
            val on = it.gift == selected
            val daysLeft = (((it.exp - now) / 86_400_000L) + 1).coerceAtLeast(0L)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (on) Color(0x337B3DFF) else Color(0x14FFFFFF))
                    .border(1.5.dp, if (on) Color(0xFFB06BFF) else Color.Transparent, RoundedCornerShape(16.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onPick(it.gift) }
                    .padding(horizontal = 3.dp, vertical = 6.dp)
            ) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                    AsyncImage(
                        model = stickerUrl(it.gift), contentDescription = null, contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(8.dp)
                    )
                    Text(
                        "x${it.count}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black,
                        modifier = Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF7B3DFF)).padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
                Text(
                    it.name.ifBlank { it.gift }, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                )
                Text(
                    if (daysLeft <= 1) "Last day" else "$daysLeft days left",
                    color = if (daysLeft <= 2) Color(0xFFFF8A9B) else Color(0xFFB8C2E0), fontSize = 10.sp, fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// ---- Bade gift ki patti: dayen se bayen chalti hai (sab rooms mein, server bhejta hai) ----
// Poori patti (gift icon + text + gift icon + laal "Go" icon) EK saath chalti hai: Go icon patti ke ANDAR, uske aakhir (end) mein,
// patti ke sath hi jata hai. Patti screen ke right kinare se shuru hoti hai aur left kinare se bahar jakar khatam.
// Tap Go -> user usi room mein pahunch jata hai jahan gift laga (agar pehle se usi room mein hai to Go nahi dikhta).
// Patti mic ke NEECHE (chat ke upar) chalti hai: topPx = chat area ka top (room se aata hai); na mile to panel Settings "gift_banner_top_dp".
@Composable
fun GiftBannerOverlay(queue: List<GiftBannerEvent>, topPx: Float = 0f) {
    val current = queue.firstOrNull() ?: return
    key(current.id) {
        var boxW by remember { mutableStateOf(0) }
        var contentW by remember { mutableStateOf(0) }
        val x = remember { Animatable(0f) }
        val dens = androidx.compose.ui.platform.LocalDensity.current
        val topDp = if (topPx > 0f) with(dens) { topPx.toDp() } + 4.dp
        else (AppConfigStore.setting("gift_banner_top_dp", "140").trim().toIntOrNull()?.coerceIn(0, 600) ?: 140).dp
        val showGo = current.roomId.isNotBlank() && PartyStore.state?.roomId != current.roomId
        val gold = Brush.horizontalGradient(listOf(Color(0xFFFFE08A), Color(0xFFFFA726), Color(0xFFFFE08A)))
        val shape = RoundedCornerShape(23.dp)
        LaunchedEffect(boxW, contentW) {
            if (boxW > 0 && contentW > 0) {
                x.snapTo(boxW.toFloat())                     // right kinare se shuru
                x.animateTo(-contentW.toFloat(), tween(durationMillis = 8000, easing = LinearEasing)) // left kinare se bahar
                PartyStore.bannerQueue.removeAll { it.id == current.id }
            }
        }
        Box(Modifier.fillMaxSize().onSizeChanged { boxW = it.width }) {
            Row(
                Modifier.align(Alignment.TopStart).padding(top = topDp)
                    .wrapContentWidth(Alignment.Start, unbounded = true)
                    .onSizeChanged { contentW = it.width }
                    .offset { IntOffset(x.value.toInt(), 0) }
                    .graphicsLayer { this.alpha = if (boxW > 0 && contentW > 0) 1f else 0f }
                    .height(46.dp)
                    .clip(shape)
                    .background(Brush.horizontalGradient(listOf(Color(0xF22A0A5E), Color(0xF2B4005A), Color(0xF22A0A5E))))
                    .border(1.5.dp, gold, shape)
                    .padding(start = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = stickerUrl(current.giftId), contentDescription = null,
                    contentScale = ContentScale.Fit, modifier = Modifier.size(34.dp)
                )
                Spacer(Modifier.width(8.dp))
                if (current.officialUser) { // Official ID wale ka OFFICIAL tag naam ke aage, patti ke sath chalta hai
                    OfficialLogo(height = 22.dp)
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = Color(0xFFFFD84A))) { append(current.name) }
                        append(" sent ")
                        withStyle(SpanStyle(color = Color(0xFFFF8AD8))) {
                            append(current.giftName + (if (current.count > 1) " x" + current.count else ""))
                        }
                        append(" to ")
                        withStyle(SpanStyle(color = Color(0xFFFFD84A))) { append(current.toName) }
                    },
                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false
                )
                Spacer(Modifier.width(8.dp))
                AsyncImage(
                    model = stickerUrl(current.giftId), contentDescription = null,
                    contentScale = ContentScale.Fit, modifier = Modifier.size(34.dp)
                )
                if (showGo) {
                    Spacer(Modifier.width(6.dp))
                    // Go icon: patti ke andar, uske end mein, patti ke sath chalta hai
                    Image(
                        painter = painterResource(R.drawable.icon_go_red), contentDescription = "Go",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(40.dp).clickable(
                            interactionSource = remember { MutableInteractionSource() }, indication = null
                        ) {
                            SoundManager.playClick()
                            BackendClient.partyJoin(current.roomId)
                            PartyStore.bannerQueue.removeAll { it.id == current.id }
                        }
                    )
                } else {
                    Spacer(Modifier.width(6.dp))
                }
            }
        }
    }
}

// ---- Room ki screen par aata hua gift (pop-in, ruk kar, halka upar ja kar gayab) ----
// Combo ginti: 1 se N tak aram aram chalti hai (17 diya to 1,2,3 ... 17).
// N bada ho (20 se zyada) to chhote qadam lagate hain (100 ke liye 1, 4, 7 ... 100, kul ~34 qadam) taake ginti
// dheere dheere barhti dikhe; aakhri number hamesha N hi hota hai.
internal fun comboSteps(n: Int): List<Int> {
    val total = n.coerceAtLeast(1)
    if (total <= 20) return (1..total).toList()
    val step = ((total + 39) / 40).coerceAtLeast(1)
    val out = ArrayList<Int>()
    var cur = 1
    out.add(cur)
    while (cur < total) {
        cur = minOf(cur + step, total)
        out.add(cur)
    }
    return out
}

@Composable
fun StickerOverlay(queue: List<PartyStickerEvent>) {
    val current = queue.firstOrNull() ?: return
    key(current.id) {
        val scale = remember { Animatable(0.2f) }
        val alpha = remember { Animatable(0f) }
        val lift = remember { Animatable(0f) }
        // Combo ginti (x1 se xN tak) — har number par chhota sa "pop"
        val steps = remember { comboSteps(current.count) }
        val shown = remember { mutableStateOf(steps.first()) }
        val pop = remember { Animatable(1f) }
        val busy = queue.size > 2
        val tick = if (busy) 40L else if (steps.size > 12) 110L else 90L
        LaunchedEffect(Unit) {
            launch { scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) }
            launch { alpha.animateTo(1f, tween(180)) }
            launch {
                for (v in steps) {
                    shown.value = v
                    launch { pop.snapTo(1.4f); pop.animateTo(1f, tween(110)) }
                    delay(tick)
                }
            }
            // Ginti poori hone tak ruko; bahut gifts line mein hon to jaldi jaldi dikhao
            delay(maxOf(if (busy) 900L else 2300L, steps.size * tick + (if (busy) 500L else 1200L)))
            launch { lift.animateTo(-60f, tween(450)) }
            alpha.animateTo(0f, tween(450))
            PartyStore.stickerQueue.removeAll { it.id == current.id }
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.offset(y = (-40).dp).graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                    this.alpha = alpha.value
                    translationY = lift.value
                }
            ) {
                AsyncImage(
                    model = stickerUrl(current.stickerId), contentDescription = null,
                    contentScale = ContentScale.Fit, modifier = Modifier.size(120.dp)
                )
                Text(
                    "x" + shown.value, color = Color(0xFFFFD84A), fontSize = 30.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                )
                Text(
                    if (current.toName.isNotBlank()) current.name + " \u2192 " + current.toName else current.name,
                    color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x99000000))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
    }
}

// ---- Chat mein khadi gift ki line (card): [DP]  naam [return icon] / » lene wala / [gift ki tasveer] xN ----
// Return icon sirf us ke liye jise gift mila; tap karne par gift sheet khulti hai aur dene wala pehle se select hota hai.
// Teen alag lines ki wajah se line kabhi chaudai se bahar nahi jati (pehle tasveer aur xN kat jate the).
@Composable
fun GiftChatLine(line: PartyGiftLine, senderName: String, mine: Boolean, showReturn: Boolean, onReturn: () -> Unit) {
    Row(
        modifier = Modifier.widthIn(max = 250.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x66101030))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        AvatarImage(absAvatarUrl(line.fromAvatar), 36.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f, fill = false)) {
            // 1) dene wale ka naam (+ return icon, sirf jise gift mila)
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Naam ke aage VIP tag aur Royal crown (jo bhi lage hon) — jaise normal chat message mein
                val vipLower = line.vip.lowercase()
                if (vipLower == "knight" || vipLower == "baron") {
                    VipTag(vipLower, 24.dp)
                    Spacer(Modifier.width(2.dp))
                }
                if (line.royal in 1..5) {
                    RoyalCrown(line.royal, 24.dp)
                    Spacer(Modifier.width(2.dp))
                }
                Text(
                    senderName, color = if (mine) Color(0xFFFFD84A) else Color(0xFF8FD8FF),
                    fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (showReturn) {
                    Spacer(Modifier.width(6.dp))
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.icon_return_gift),
                        contentDescription = "Return gift",
                        modifier = Modifier.size(28.dp).clickable { onReturn() }
                    )
                }
            }
            // 2) lene wale ka naam
            Text(
                "\u00BB " + line.toName, color = Color(0xFFBBC6E0),
                fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            // 3) gift ki tasveer + kitne
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = stickerUrl(line.giftId), contentDescription = null,
                    contentScale = ContentScale.Fit, modifier = Modifier.size(46.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "x" + line.count, color = Color(0xFFFFD84A), fontSize = 22.sp, fontWeight = FontWeight.Black
                )
            }
        }
    }
}
