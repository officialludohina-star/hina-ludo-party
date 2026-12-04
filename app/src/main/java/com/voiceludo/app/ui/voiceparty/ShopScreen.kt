package com.voiceludo.app.ui.voiceparty
import com.voiceludo.app.ui.common.safeNavigate
import com.voiceludo.app.ui.common.safePop

import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.voiceludo.app.R
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.net.ShopItem
import com.voiceludo.app.net.ShopOrderRow
import com.voiceludo.app.net.RoyalState
import com.voiceludo.app.net.ShopState
import com.voiceludo.app.ui.common.CfgBgArt
import com.voiceludo.app.ui.common.CfgIcon
import com.voiceludo.app.ui.common.CfgItem
import com.voiceludo.app.ui.common.ConfigScreenBackground
import com.voiceludo.app.ui.common.ConfigScreenElements
import com.voiceludo.app.ui.common.RemoteArt
import com.voiceludo.app.ui.common.cfgFont
import com.voiceludo.app.ui.common.cfgLabel
import com.voiceludo.app.ui.ludo.coinIconUrl
import com.voiceludo.app.ui.ludo.gemIconUrl
import kotlinx.coroutines.delay

// Shop (Yalla Ludo jaisa): Golds / Diamonds / Subscriptions (VIP Knight + Baron, 30 din).
// Payment: Google Play Billing. Pack dabate hi Play ka payment sheet khulta hai; payment ke baad server (billing.go)
// Google se purchase pakki karta hai aur coins / diamonds / VIP khud de deta hai.
// (Pehle wala manual order — "Confirm order", Transaction ID, "Order placed", "My orders" — game se hata diya gaya hai.)
// Admin panel: Screens > Shop (wallpaper + extra icons / buttons).

// Original Voice Party ka font Poppins (Bold) se match hota hai. Ab text phone ke system font (MiSans / Samsung wagera)
// par nahi, balki app ke apne font par dikhta hai — isliye har phone par screenshot jaisa hi lagta hai. (res/font/)
private val ShopFont = FontFamily(
    Font(R.font.poppins_medium, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_bold, FontWeight.SemiBold),
    Font(R.font.poppins_bold, FontWeight.Bold),
    Font(R.font.poppins_bold, FontWeight.ExtraBold),
    Font(R.font.poppins_bold, FontWeight.Black)
)

object ShopStore {
    // 0 = Golds, 1 = Diamonds, 2 = Subscriptions (kahin se kholne par pehle se chuna ja sakta hai)
    var tab by mutableStateOf(0)
}

private fun shopShort(n: Long): String = when {
    n >= 1_000_000L -> String.format("%.1fM", n / 1_000_000.0)
    n >= 10_000L -> String.format("%.1fK", n / 1_000.0)
    else -> n.toString()
}

private fun shopPriceText(cur: String, p: Double): String = cur + " " + String.format("%.2f", p)

// Pack ki qeemat: Google Play ki local qeemat (user ke mulk ki currency) mil gayi ho to wohi, warna server wali
private fun shopItemPrice(it: ShopItem, cur: String): String =
    com.voiceludo.app.billing.PlayBillingManager.prices[it.playId] ?: shopPriceText(cur, it.price)

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun shopLabel(it: ShopItem): String = when (it.kind) {
    "coins" -> shopShort(it.amount) + " Coins"
    "diamonds" -> shopShort(it.amount) + " Diamonds"
    else -> "VIP " + (if (it.tier == "baron") "Baron" else "Knight") + " (" + it.days + " days)"
}

@Composable
fun ShopScreen(navController: NavController) {
    val context = LocalContext.current
    var shop by remember { mutableStateOf<ShopState?>(null) }
    var coins by remember { mutableStateOf(BackendClient.coins) }
    var diamonds by remember { mutableStateOf(BackendClient.diamonds) }
    var vipTab by remember { mutableStateOf(0) } // 0 = Knight, 1 = Baron
    var busy by remember { mutableStateOf(false) }
    // Pack kharido: seedha Google Play ka payment sheet (koi order / transaction screen nahi)
    val buy: (ShopItem) -> Unit = { item ->
        val act = context.findActivity()
        when {
            item.playId.isBlank() -> Toast.makeText(context, "This pack is not available right now", Toast.LENGTH_SHORT).show()
            act == null -> Toast.makeText(context, "Could not open Google Play", Toast.LENGTH_SHORT).show()
            else -> com.voiceludo.app.billing.PlayBillingManager.buy(act, item.playId)
        }
    }
    var rewardPopup by remember { mutableStateOf<Triple<String, Long, Long>?>(null) } // VIP daily bonus collect

    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            when (m) {
                is ServerMessage.ShopStateMsg -> main.post { shop = m.s; RoyalStore.state = m.s.royal }
                is ServerMessage.RoyalStateMsg -> main.post { RoyalStore.state = m.r }
                is ServerMessage.VipActivated -> main.post { BackendClient.shopGet() } // popup MainActivity ka global hai
                is ServerMessage.EvStateMsg -> main.post {
                    busy = false
                    if (m.s.claimKind.startsWith("vip_bonus") && (m.s.claimC > 0L || m.s.claimD > 0L)) {
                        rewardPopup = Triple(m.s.claimKind, m.s.claimC, m.s.claimD)
                    }
                    BackendClient.shopGet()
                }
                is ServerMessage.EvError -> main.post {
                    busy = false
                    Toast.makeText(context, m.message, Toast.LENGTH_SHORT).show()
                }
                is ServerMessage.ShopError -> main.post {
                    busy = false
                    Toast.makeText(context, m.message, Toast.LENGTH_SHORT).show()
                }
                is ServerMessage.Wallet -> main.post {
                    m.coins?.let { coins = it }
                    m.diamonds?.let { diamonds = it }
                }
                is ServerMessage.Auth -> main.post { coins = m.coins; diamonds = m.diamonds }
                else -> {}
            }
        }
        BackendClient.addListener(l)
        BackendClient.shopGet()
        com.voiceludo.app.billing.PlayBillingManager.start(context)
        onDispose { BackendClient.removeListener(l) }
    }
    // Shop ke packs ke Play product IDs -> Play se local qeemat / details
    LaunchedEffect(shop) {
        shop?.let { st -> com.voiceludo.app.billing.PlayBillingManager.setProducts(st.items.map { it.playId }) }
    }
    // Play / server ka jawab (kamyab, cancel, pending, error) toast mein
    val billNotice = com.voiceludo.app.billing.PlayBillingManager.notice
    LaunchedEffect(billNotice) {
        if (billNotice != null) {
            Toast.makeText(context, billNotice, Toast.LENGTH_LONG).show()
            com.voiceludo.app.billing.PlayBillingManager.clearNotice()
        }
    }
    // Kharid kamyab: VIP / shop taza (coins / diamonds wallet message se khud badalte hain)
    val billOk = com.voiceludo.app.billing.PlayBillingManager.successCount
    LaunchedEffect(billOk) { if (billOk > 0) BackendClient.shopGet() }
    LaunchedEffect(busy) {
        if (busy) {
            delay(8000L)
            busy = false
        }
    }
    LaunchedEffect(rewardPopup) {
        if (rewardPopup != null) {
            delay(3000L)
            rewardPopup = null
        }
    }
    BackHandler(enabled = rewardPopup != null) { rewardPopup = null }

    val s = shop
    val tab = ShopStore.tab
    val cur = s?.currency ?: "USD"
    val royal = RoyalStore.state

    ProvideTextStyle(TextStyle(fontFamily = ShopFont)) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(ShpBgTop, ShpBgBottom)))) {
        ConfigScreenBackground("shop")
        ConfigScreenElements("shop", navController, "back")

        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            ShopHeader(coins, diamonds, royal.level, onRoyal = { navController.safeNavigate("vp_royal") }) { navController.safePop() }
            ShopTabs(tab)
            Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(3.dp).background(Color(0xFF2BA583)))

            if (s == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Loading...", color = Color(0xFFD6F5EA), fontSize = 15.sp) }
            } else if (tab == 2) {
                ShopVipTab(s, cur, vipTab, { vipTab = it }, buy, busy, { busy = true; BackendClient.eventsClaim("vip_bonus:" + it) }) {
                    Toast.makeText(context, "Purchases are made with Google Play. You can see them in Play Store > Payments & subscriptions.", Toast.LENGTH_LONG).show()
                }
            } else {
                val kind = if (tab == 0) "coins" else "diamonds"
                ShopPackGrid(s.items.filter { it.kind == kind }, cur, tab == 0, royal, { navController.safeNavigate("vp_royal") }, buy)
            }
        }

        // (Neeche ki "Golds / Diamonds Details >>" patti, "Confirm order" / Transaction ID, "Order placed" aur "My orders"
        //  hata diye — ab payment sirf Google Play se hoti hai, koi manual transaction screen nahi.)

        val rp = rewardPopup
        if (rp != null) EvRewardPopup("\uD83C\uDF89", "You got", "", rp.second, rp.third) { rewardPopup = null }

        ConfigScreenElements("shop", navController, "front")
    }
    }
}

// ---------------- Shop ke rang ----------------

private val ShpBgTop = Color(0xFF23956F)
private val ShpBgBottom = Color(0xFF187055)
private val ShpPill = Color(0xFF0F3D33)
private val ShpTabDim = Color(0xFF0C694C)
private val ShpPrivDesc = Color(0xFF27C18F)

private fun shopVipPrice(cur: String, p: Double): String =
    if (cur.equals("USD", ignoreCase = true)) "$" + String.format("%.2f", p) else cur + " " + String.format("%.2f", p)

// Chhota text jo admin se badla ja sake (naam, font size, jagah, size, animation, image se replace).
// defSp ab Float hai (reference screenshot ke pixel-size se nikale: 1 sp = 2 px, 720 px wali screen).
@Composable
private fun ShopText(
    key: String, default: String, color: Color, defSp: Float,
    modifier: Modifier = Modifier, weight: FontWeight = FontWeight.Black, align: TextAlign = TextAlign.Center,
    shadow: Shadow? = null, underline: Boolean = false
) {
    CfgItem(key, modifier) {
        val fs = cfgFont(key, 0).let { if (it > 0) it.toFloat() else defSp }
        Text(
            cfgLabel(key, default), color = color, fontSize = fs.sp, fontWeight = weight, textAlign = align,
            textDecoration = if (underline) TextDecoration.Underline else null,
            style = TextStyle(shadow = shadow)
        )
    }
}

// Apna V coin / diamond icon (admin ki image ho to wohi, warna app ka coin-v.png / diamond.png).
@Composable
private fun ShopCoinArt(modifier: Modifier = Modifier) = RemoteArt(coinIconUrl(), modifier, ContentScale.Fit)

@Composable
private fun ShopGemArt(modifier: Modifier = Modifier) = RemoteArt(gemIconUrl(), modifier, ContentScale.Fit)

// ---------------- Upar ki patti: Royal avatar, coins, diamonds, band karo ----------------

@Composable
private fun ShopHeader(coins: Long, diamonds: Long, royalLevel: Int, onRoyal: () -> Unit, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        CfgIcon("shpAvatar", 46.dp, 48.dp) {
            Box(Modifier.fillMaxSize()) {
                // gol dabba (crown) — reference jaisa gehra hara, patla kinara
                Box(
                    Modifier.size(37.dp).align(Alignment.TopCenter).clip(CircleShape).background(Color(0xFF0C3C2E))
                        .border(1.dp, Color(0xFF0A2E24), CircleShape)
                        .clickable { onRoyal() },
                    contentAlignment = Alignment.Center
                ) { RemoteArt(royalCrownUrl(royalLevel), Modifier.size(30.dp), ContentScale.Fit) }
                // R5 wali patti: ab alag, saaf dikhne wali pill — gol dabbe ke neeche, letter-spacing ke saath (reference "R 0" jaisi).
                // Width text ke hisaab se badhti hai, isliye R5 / R15 / R100 kabhi kat-ta ya chhupta nahi.
                Box(
                    Modifier.align(Alignment.BottomCenter).widthIn(min = 38.dp)
                        .clip(RoundedCornerShape(6.dp)).background(Color(0xFF0B4F3F))
                        .border(1.dp, Color(0xFF0A3C30), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "R$royalLevel", color = Color(0xFF93E0B6), fontSize = 8.sp, lineHeight = 12.sp, letterSpacing = 1.6.sp,
                        fontWeight = FontWeight.Black, maxLines = 1, softWrap = false, textAlign = TextAlign.Center
                    )
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        ShopPill(Modifier.weight(1f), "shpCoinPill", com.voiceludo.app.ui.ludo.formatCoins(coins), true)
        Spacer(Modifier.width(12.dp))
        ShopPill(Modifier.weight(1f), "shpGemPill", com.voiceludo.app.ui.ludo.formatCoins(diamonds), false)
        Spacer(Modifier.width(10.dp))
        CfgIcon("shpClose", 36.dp, 36.dp, onTap = onClose) {
            com.voiceludo.app.ui.voiceparty.GameCloseIcon(30.dp)
        }
    }
}

@Composable
private fun ShopPill(modifier: Modifier, key: String, text: String, isCoin: Boolean) {
    Box(modifier.height(36.dp), contentAlignment = Alignment.CenterStart) {
        Box(
            Modifier.padding(start = 16.dp).fillMaxWidth().height(26.dp).clip(RoundedCornerShape(13.dp)).background(ShpPill),
            contentAlignment = Alignment.Center
        ) {
            // Rakam kitni bhi badi ho, pill ke andar hi rahe (font khud chhota hota hai)
            com.voiceludo.app.ui.common.FitText(
                text, color = Color.White, maxFontSize = 11.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp)
            )
        }
        CfgIcon(key, 36.dp, 36.dp) { if (isCoin) ShopCoinArt(Modifier.fillMaxSize()) else ShopGemArt(Modifier.fillMaxSize()) }
    }
}

// ---------------- Golds / Diamonds / Subscriptions tabs ----------------

@Composable
private fun ShopTabs(tab: Int) {
    val keys = listOf(Triple("shpTabGolds", "Golds", "shpTabIconGolds"), Triple("shpTabDiamonds", "Diamonds", "shpTabIconDiamonds"), Triple("shpTabSubs", "Subscriptions", "shpTabIconSubs"))
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 9.dp).clip(RoundedCornerShape(12.dp))
            .border(2.dp, Color(0xFF63E2B4), RoundedCornerShape(12.dp)).height(48.dp)
    ) {
        keys.forEachIndexed { i, d ->
            val sel = tab == i
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .background(
                        if (sel) Brush.verticalGradient(listOf(Color(0xFF3FF0BC), Color(0xFF22C494)))
                        else Brush.verticalGradient(listOf(Color(0xFF22987A), Color(0xFF1B8266)))
                    )
                    .clickable { ShopStore.tab = i },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CfgIcon(d.third, 20.dp, 20.dp) {
                        val a = Modifier.fillMaxSize().alpha(if (sel) 1f else 0.5f)
                        when (i) {
                            0 -> ShopCoinArt(a)
                            1 -> ShopGemArt(a)
                            else -> com.voiceludo.app.ui.common.AsyncImage(model = "file:///android_asset/royal/crown_5.png", contentDescription = null, modifier = a) // game ka Royal crown
                        }
                    }
                    ShopText(d.first, d.second, if (sel) Color.White else ShpTabDim, 11.5f,
                        shadow = if (sel) Shadow(Color(0x66004D33), Offset(0f, 2f), 3f) else Shadow(Color(0x40FFFFFF), Offset(0f, 1.5f), 1.5f))
                }
            }
            if (i < 2) Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0x33000000)))
        }
    }
}

// ---------------- Royal Level card ----------------

@Composable
private fun ShopRoyalCard(royal: RoyalState, onClick: () -> Unit) {
    val royalShine by androidx.compose.animation.core.rememberInfiniteTransition(label = "rcs").animateFloat(
        0f, 1f, androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(3200, easing = androidx.compose.animation.core.LinearEasing)
        ), label = "rcsh"
    )
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 16.dp).height(109.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF45D6A6), Color(0xFF2DB58A))))
            .border(2.5.dp, Brush.verticalGradient(listOf(Color(0xFFFFF3B0), Color(0xFFC3E36E), Color(0xFFD9A62E))), RoundedCornerShape(12.dp))
            .drawWithContent {
                drawContent()
                val w = size.width; val h = size.height
                val x = -w * 0.3f + royalShine * w * 1.6f
                drawPath(Path().apply {
                    moveTo(x, 0f); lineTo(x + w * 0.08f, 0f); lineTo(x - w * 0.02f, h); lineTo(x - w * 0.10f, h); close()
                }, Color(0x44FFFFFF))
            }
            .clickable { onClick() }
    ) {
        CfgBgArt("shpRoyalBg")
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(112.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                // Royal 1..5 par panel ki image ignore: jo Royal khula hai uska chalta hua crown (server se SVGA).
                // Royal 0 par panel ki image / default crown image pehle jaisa.
                CfgIcon("shpRoyalCrown", 74.dp, 66.dp, useImage = royal.level !in 1..5) {
                    if (royal.level in 1..5) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { RoyalCrownLive(royal.level, 72.dp) }
                    } else {
                        RemoteArt(royalCrownUrl(royal.level), Modifier.fillMaxSize(), ContentScale.Fit)
                    }
                }
                ShopText("shpRoyalLv", "LV.${royal.level}", Color(0xFFE6D96B), 15f)
            }
            Column(Modifier.weight(1f).padding(end = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                ShopText("shpRoyalTitle", "Royal Level ${royal.level}", Color(0xFFD4EE72), 21f)
                Spacer(Modifier.height(10.dp))
                // Patti jitne points mile utni bharti hai (points / agle level ke poore points); MAX par poori.
                val royalFill = if (royal.next > 0L) (royal.points.toFloat() / royal.next.toFloat()).coerceIn(0f, 1f) else 1f
                Box(
                    Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF0E4A3A)),
                    contentAlignment = Alignment.Center
                ) {
                    if (royalFill > 0f) {
                        Box(
                            Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(royalFill)
                                .background(Brush.horizontalGradient(listOf(Color(0xFF3FAE5A), Color(0xFFB7DD4A))))
                        )
                    }
                    ShopText("shpRoyalProgress", if (royal.next > 0L) "${royalNum(royal.points)}/${royalNum(royal.next)}" else "MAX", Color.White, 16f)
                }
            }
        }
    }
}

// ---------------- Golds / Diamonds ke packs (3 x 2) ----------------

@Composable
private fun ShopPackGrid(list: List<ShopItem>, cur: String, isCoin: Boolean, royal: RoyalState, onRoyal: () -> Unit, onBuy: (ShopItem) -> Unit) {
    val img = if (isCoin) "coin" else "diamond"
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 64.dp)) {
        ShopRoyalCard(royal, onRoyal)
        for (rowStart in list.indices step 3) {
            // Cards asli takhte (shelf) par rakhe hue: peeche shelf (upar ki satah + saamne ka hissa + saaya)
            Box(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp)) {
                SkinShelf(Modifier.align(Alignment.BottomCenter))
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(34.dp)) { CfgBgArt("shpShelf") } // admin ki shelf image ho to
                Row(
                    Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    for (k in 0 until 3) {
                        val idx = rowStart + k
                        if (idx < list.size) {
                            ShopPackCard(Modifier.weight(1f), list[idx], cur, isCoin, idx + 1, "file:///android_asset/img/shop/" + img + "_" + (idx + 1) + ".webp", onBuy)
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShopPackCard(modifier: Modifier, it: ShopItem, cur: String, isCoin: Boolean, n: Int, defImg: String, onBuy: (ShopItem) -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    // Halki zindagi: pack ki tasveer dheere upar-neeche tairti hai (har card thora alag waqt par), peeche roshni dhadakti hai,
    // price button par chamak guzarti hai.
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "pack$n")
    val float by inf.animateFloat(
        0f, 1f, androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(1600 + (n % 3) * 250, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            androidx.compose.animation.core.RepeatMode.Reverse
        ), label = "float"
    )
    val shine by inf.animateFloat(
        0f, 1f, androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(2600, delayMillis = (n % 3) * 400, easing = androidx.compose.animation.core.LinearEasing)
        ), label = "shine"
    )
    Box(modifier.height(156.dp)) {
        // Kinari (roshan -> neela) + saaya
        Box(
            Modifier.fillMaxSize().shadow(6.dp, shape, ambientColor = Color(0xFF00321F), spotColor = Color(0xFF00321F)).clip(shape)
                .background(Brush.verticalGradient(listOf(Color(0xFFF2FCFF), Color(0xFF7CCBEE))))
                .padding(2.5.dp).clip(RoundedCornerShape(10.dp))
                .background(Brush.radialGradient(listOf(Color(0xFFE2FAFF), Color(0xFF8AD5F5), Color(0xFF4AA8DE))))
        ) {
            CfgBgArt("shpCardBg")
            // upar ki chamak
            Box(Modifier.fillMaxWidth().height(46.dp).background(Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color.Transparent))))
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 7.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // amount patti (chamakdar)
            Row(
                Modifier.fillMaxWidth().height(23.dp).clip(RoundedCornerShape(7.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF6CB7E3), Color(0xFF3F86BA))))
                    .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(7.dp)),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                if (isCoin) CfgIcon("shpCoinIcon", 16.dp, 16.dp) { ShopCoinArt(Modifier.fillMaxSize()) }
                else CfgIcon("shpGemIcon", 16.dp, 16.dp) { ShopGemArt(Modifier.fillMaxSize()) }
                Spacer(Modifier.width(3.dp))
                Text(
                    shopShort(it.amount), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black,
                    style = TextStyle(shadow = Shadow(Color(0x88003355), Offset(0f, 1.5f), 2f))
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                // peeche dhadakti roshni
                Box(
                    Modifier.size((58 + 10 * float).dp).clip(CircleShape)
                        .background(Brush.radialGradient(listOf(if (isCoin) Color(0x88FFE27A) else Color(0x88B8F2FF), Color.Transparent)))
                )
                val ik = (if (isCoin) "shpCoinImg" else "shpGemImg") + n
                Box(Modifier.offset(y = (-3f * float).dp)) {
                    CfgIcon(ik, 74.dp, 66.dp) { RemoteArt(defImg, Modifier.fillMaxSize(), ContentScale.Fit) }
                }
            }
            // Price: 3D hara button (neeche gehra kinara) + guzarti chamak
            Box(
                Modifier.fillMaxWidth().height(34.dp).clickable { onBuy(it) }
            ) {
                Box(Modifier.fillMaxWidth().height(31.dp).align(Alignment.BottomCenter).clip(RoundedCornerShape(9.dp)).background(Color(0xFF3E8A07)))
                Box(
                    Modifier.fillMaxWidth().height(31.dp).align(Alignment.TopCenter).clip(RoundedCornerShape(9.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFFC6F25A), Color(0xFF7FCC1A), Color(0xFF5DB80C))))
                        .border(1.dp, Color(0xAAFFFFFF), RoundedCornerShape(9.dp))
                        .drawWithContent {
                            drawContent()
                            val w = size.width; val h = size.height
                            val x = -w * 0.3f + shine * w * 1.6f
                            drawPath(Path().apply {
                                moveTo(x, 0f); lineTo(x + w * 0.14f, 0f); lineTo(x + w * 0.04f, h); lineTo(x - w * 0.10f, h); close()
                            }, Color(0x77FFFFFF))
                        },
                    contentAlignment = Alignment.Center
                ) {
                    CfgBgArt("shpPriceBtn")
                    Text(
                        shopItemPrice(it, cur), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black,
                        style = TextStyle(shadow = Shadow(Color(0x88205A00), Offset(0f, 1.5f), 2f))
                    )
                }
            }
        }
        if (it.tag.isNotBlank()) ShopTag(it.tag, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun ShopTag(tag: String, modifier: Modifier) {
    when (tag.lowercase()) {
        "hot" -> CfgItem("shpTagHot", modifier.offset(x = 4.dp, y = (-4).dp)) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                SvgaAssetBadge("svga/hot.svga", 40.dp) // game ka apna chalta hua "hot" nishan
            }
        }
        "best" -> CfgItem("shpTagBest", modifier.offset(x = 4.dp, y = 31.dp)) {
            Text(
                cfgLabel("shpTagBest", "BEST"), color = Color.White, fontSize = cfgFont("shpTagBest", 13).sp, fontWeight = FontWeight.Black,
                modifier = Modifier.background(Color(0xFFD93A44)).padding(horizontal = 10.dp, vertical = 1.dp)
            )
        }
        else -> CfgItem("shpTagPopular", modifier.offset(x = 4.dp, y = 31.dp)) {
            Text(
                cfgLabel("shpTagPopular", tag), color = Color.White, fontSize = cfgFont("shpTagPopular", 13).sp, fontWeight = FontWeight.Black,
                modifier = Modifier.background(Color(0xFFE85BDD)).padding(horizontal = 8.dp, vertical = 1.dp)
            )
        }
    }
}

// ---------------- Subscriptions: VIP Knight / Baron ----------------

// Original Voice Party ke icons (transparent webp) — assets/img/vip/. icon khali ho to emoji dikhta hai.
private const val VipImg = "file:///android_asset/img/vip/"

private class ShopPriv(val key: String, val title: String, val desc: String, val emoji: String, val icon: String = "")

private val ShopKnightPrivs = listOf(
    ShopPriv("shpPrivBadge", "VIP Badge", "Exclusive Logo and Display", "\uD83C\uDFC5", "priv_badge"),
    ShopPriv("shpPrivRoom", "VIP Room", "The right to create or join a VIP room", "\uD83D\uDC51", "priv_room"),
    ShopPriv("shpPrivDaily", "Daily Benefits", "Subscribe to get daily benefits", "\uD83C\uDF81", "priv_daily"),
    ShopPriv("shpPrivSticky", "Sticky on Top", "Priority display on the friend list", "\uD83D\uDC64", "priv_sticky"),
    ShopPriv("shpPrivRank", "Ranking Surprise", "Front row on the online user list in room", "\uD83C\uDFC6", "priv_rank"),
    ShopPriv("shpPrivFrame", "Profile Frame", "Use exclusive profile frame to decorate your profile photo", "\u2B55", "priv_frame")
)
private val ShopBaronPrivs = ShopKnightPrivs + listOf(
    ShopPriv("shpPrivPics", "Send Pictures", "Send pictures in the chat room", "\uD83D\uDDBC\uFE0F"),
    ShopPriv("shpPrivEnter", "Enter Room Effects", "Make your entry dazzling", "\uD83D\uDC34"),
    ShopPriv("shpPrivBubbles", "Exclusive Bubbles", "Enjoy the exclusive VIP chat bubbles", "\uD83D\uDCAC", "priv_bubbles"),
    ShopPriv("shpPrivBubbleRoom", "Use Bubble in Room", "Your messages can be noticed easily", "\uD83C\uDFE0", "priv_bubbleroom"),
    ShopPriv("shpPrivCard", "Special Profile Card", "Make your profile card distinctive", "\uD83E\uDEAA", "priv_card"),
    ShopPriv("shpPrivFriends", "Friend Ceiling", "Increase friend list limit to 400", "\uD83D\uDC65", "priv_friends"),
    ShopPriv("shpPrivGif", "Send GIF", "Send interesting GIFs in the chat room", "GIF", "priv_gif"),
    ShopPriv("shpPrivDice", "Dice Skin Sync", "Dice skins can be used in the room", "\uD83C\uDFB2", "priv_dice")
)

@Composable
private fun ShopVipTab(s: ShopState, cur: String, vipTab: Int, onTab: (Int) -> Unit, onBuy: (ShopItem) -> Unit, busy: Boolean, onCollect: (String) -> Unit, onManage: () -> Unit) {
    val baron = vipTab == 1
    val tier = if (baron) "baron" else "knight"
    val item = s.items.firstOrNull { it.kind == "vip" && it.tier == tier }
    // Knight aur Baron ALAG hain — har ka apna waqt; ek lene se doosre ka waqt nahi hilta
    val info = if (baron) s.vipBaron else s.vipKnight
    val active = info.active
    val tierName = if (baron) "Baron" else "Knight"
    val privs = if (baron) ShopBaronPrivs else ShopKnightPrivs
    val period = if ((item?.days ?: 30L) == 30L) "a month" else (item?.days ?: 30L).toString() + " days"
    // VIP lagi ho to payment button nahi — bacha hua waqt (din / ghante / minute) dikhta hai; khatam hote hi button wapas
    var leftSec by remember(info.leftSec, tier, info.active) { mutableStateOf(info.leftSec) }
    LaunchedEffect(info.leftSec, tier, info.active) {
        while (info.active && leftSec > 0L) {
            delay(1000L)
            leftSec -= 1L
        }
        if (info.active && info.leftSec > 0L) BackendClient.shopGet()
    }

    Column(Modifier.fillMaxSize()) {
        // ---- stage: ORIGINAL Voice Party ka background (assets/img/vip/stage_bg.webp); tabs, status, badge, arrows uske upar ----
        // Positions original screenshot (720 px chaude) se li hain: 1 original pixel = sc dp
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(720f / 362f)) {
            val sc = maxWidth.value / 720f
            RemoteArt(VipImg + "stage_bg.webp", Modifier.fillMaxSize(), ContentScale.FillBounds)
            CfgBgArt("shpVipStage")
            // Stage par asli roshni: badge ke peeche ghoomti kirnein + dhadakti roshni + chabutre ki chamak + uthte zarre
            // (Knight = hari-firozi roshni, Baron = sunehri). Admin ki stage image ke upar halka sa.
            StageFx(
                remember(baron) {
                    if (baron) StageFxStyle(Color(0xFFFFD54A), Color(0xFFFFF1B0), rays = true, pedestal = true, particles = 24, cx = 0.5f, cy = 0.60f, strength = 0.85f)
                    else StageFxStyle(Color(0xFF8CFFE0), Color(0xFFE6FFF7), rays = true, pedestal = true, particles = 20, cx = 0.5f, cy = 0.60f, strength = 0.75f)
                },
                Modifier.fillMaxSize()
            )
            // ---- Knight / Baron tabs + "?" ----
            Box(Modifier.fillMaxWidth().height(34.dp)) {
                Row(Modifier.padding(start = 59.dp).width(242.dp).fillMaxHeight().clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))) {
                    listOf(false, true).forEach { isBaron ->
                        val sel = baron == isBaron
                        Box(
                            Modifier.weight(1f).fillMaxHeight()
                                .background(if (sel) Brush.verticalGradient(listOf(Color(0xFF3FF0BC), Color(0xFF22C494))) else Brush.verticalGradient(listOf(Color(0xFF1B7E62), Color(0xFF16684F))))
                                .clickable { onTab(if (isBaron) 1 else 0) },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CfgIcon(if (isBaron) "shpVipIconBaron" else "shpVipIconKnight", 22.dp, 22.dp) {
                                    RemoteArt(VipImg + (if (isBaron) "tab_baron" else "tab_knight") + ".webp", Modifier.fillMaxSize().alpha(if (sel) 1f else 0.55f), ContentScale.Fit)
                                }
                                Spacer(Modifier.width(6.dp))
                                ShopText(if (isBaron) "shpVipTabBaron" else "shpVipTabKnight", if (isBaron) "BARON" else "KNIGHT", if (sel) Color.White else Color(0xFF0E6B4F), 14.5f,
                                    shadow = if (sel) Shadow(Color(0x66004D33), Offset(0f, 2f), 3f) else Shadow(Color(0x40FFFFFF), Offset(0f, 1.5f), 1.5f))
                            }
                        }
                    }
                }
                Box(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp)) {
                    CfgIcon("shpVipHelp", 30.dp, 30.dp, onTap = onManage) {
                        Box(Modifier.fillMaxSize().clip(CircleShape).background(Color(0x33FFFFFF)).border(2.dp, Color(0xFFD6F5EA), CircleShape), contentAlignment = Alignment.Center) {
                            Text("?", color = Color(0xFFD6F5EA), fontSize = 18.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
            Box(Modifier.align(Alignment.TopCenter).offset(y = (88f * sc - 10f).dp)) {
                Text(
                    if (active) "VIP " + tierName + " active \u2022 " + info.daysLeft + " days left" else "You are not a VIP " + tierName + " yet.",
                    color = if (active) EvGold else Color(0xFFE9FFFF), fontSize = 11.sp, fontWeight = FontWeight.Bold
                )
            }
            // badge: original mein jahan tha wahin (Knight 166x187 px, Baron 219x190 px)
            val bLeft = if (baron) 250f else 277f
            val bTop = if (baron) 406f else 412f
            val bw = if (baron) 219f else 166f
            val bh = if (baron) 190f else 187f
            // Badge dheere tairta hai (upar-neeche) aur halka sa saans leta hai
            val vipFloat = androidx.compose.animation.core.rememberInfiniteTransition(label = "vipBadge")
            val bDy by vipFloat.animateFloat(-5f, 5f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1700), androidx.compose.animation.core.RepeatMode.Reverse), label = "bdy")
            val bSc by vipFloat.animateFloat(0.98f, 1.03f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1700), androidx.compose.animation.core.RepeatMode.Reverse), label = "bsc")
            Box(Modifier.offset(x = (bLeft * sc).dp, y = ((bTop - 290f) * sc).dp).graphicsLayer { translationY = bDy * density; scaleX = bSc; scaleY = bSc }) {
                CfgIcon(if (baron) "shpVipBadgeBaron" else "shpVipBadgeKnight", (bw * sc).dp, (bh * sc).dp) { ShopTierBadge(baron) }
            }
            if (baron) {
                Box(Modifier.offset(x = (151f * sc).dp, y = ((463f - 290f) * sc).dp)) {
                    CfgIcon("shpVipArrowL", (46f * sc).dp, (59f * sc).dp, onTap = { onTab(0) }) { RemoteArt(VipImg + "arrow_l.webp", Modifier.fillMaxSize(), ContentScale.Fit) }
                }
            } else {
                Box(Modifier.offset(x = (523f * sc).dp, y = ((463f - 290f) * sc).dp)) {
                    CfgIcon("shpVipArrowR", (46f * sc).dp, (59f * sc).dp, onTap = { onTab(1) }) { RemoteArt(VipImg + "arrow_r.webp", Modifier.fillMaxSize(), ContentScale.Fit) }
                }
            }
        }

        // ---- Exclusive Privileges ----
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 6.dp).background(Color(0xFF176A50))) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 40.dp, bottom = 14.dp)) {
                for (rowStart in privs.indices step 2) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                        for (k in 0 until 2) {
                            val p = privs.getOrNull(rowStart + k)
                            if (p == null) Spacer(Modifier.weight(1f)) else ShopPrivCell(Modifier.weight(1f), p)
                        }
                    }
                }
            }
            Box(Modifier.align(Alignment.TopCenter).padding(top = 6.dp)) {
                ShopText(
                    "shpPrivTitle", "Exclusive Privileges", ShpPrivDesc, 8f,
                    Modifier.width(188.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xDD176651)).padding(vertical = 5.dp)
                )
            }
        }

        // ---- neeche ki patti: daily benefits + price ----
        Row(
            Modifier.fillMaxWidth().background(Color(0xFF12654C)).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                ShopText("shpBarText", "Subscribe to get daily benefits", Color.White, 9f, align = TextAlign.Start)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    ShopBenefitTile("shpBenCoin", (item?.dailyC ?: 0L).toString()) { RemoteArt(VipImg + "ben_coin.webp", Modifier.size(32.dp), ContentScale.Fit) }
                    ShopBenefitTile("shpBenGem", (item?.dailyD ?: 0L).toString()) { RemoteArt(VipImg + "ben_gem.webp", Modifier.size(32.dp), ContentScale.Fit) }
                    ShopBenefitTile("shpBenChest", "1") { RemoteArt(VipImg + "ben_chest.webp", Modifier.size(32.dp), ContentScale.Fit) }
                }
            }
            if (item != null && active && leftSec > 0L && info.bonusReady) {
                // Is VIP ka aaj ka bonus abhi baqi hai — Collect dabao (agle din dobara aayega)
                Column(Modifier.width(120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    EvButton(if (busy) "..." else "Collect bonus", EvGreenBtn, Color.White, enabled = !busy) { onCollect(tier) }
                    Spacer(Modifier.height(4.dp))
                    ShopText("shpManage", "Manage Subscription", Color(0xFF83FFCB), 9f, Modifier.clickable { onManage() }, underline = true)
                }
            } else if (item != null && active && leftSec > 0L) {
                Column(
                    Modifier.width(120.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x33000000))
                        .border(1.5.dp, Color(0x66FFFFFF), RoundedCornerShape(12.dp)).padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("VIP ends in", color = Color(0xFFD6F5EA), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Text(
                        (leftSec / 86400L).toString() + "d " + ((leftSec % 86400L) / 3600L) + "h " + ((leftSec % 3600L) / 60L) + "m",
                        color = EvGold, fontSize = 13.sp, fontWeight = FontWeight.Black
                    )
                }
            } else if (item != null) {
                Column(Modifier.width(120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFFFFD84D), Color(0xFFF2B000))))
                            .border(1.5.dp, Color(0xAAFFFFFF), RoundedCornerShape(12.dp))
                            .clickable { onBuy(item) }
                    ) {
                        CfgBgArt("shpSubBtn")
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(com.voiceludo.app.billing.PlayBillingManager.prices[item.playId] ?: shopVipPrice(cur, item.price), color = Color(0xFFA47509), fontSize = 14.5.sp, fontWeight = FontWeight.Black)
                            ShopText("shpSubText", (if (active) "Renew for " else "Subscribe for ") + period, Color(0xFFA77409), 8f)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    ShopText("shpManage", "Manage Subscription", Color(0xFF83FFCB), 9f, Modifier.clickable { onManage() }, underline = true)
                }
            }
        }
    }
}

@Composable
private fun ShopPrivCell(modifier: Modifier, p: ShopPriv) {
    Column(modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CfgIcon(p.key, 52.dp, 52.dp) {
            if (p.icon.isNotBlank()) {
                RemoteArt(VipImg + p.icon + ".webp", Modifier.fillMaxSize(), ContentScale.Fit)
            } else if (p.emoji == "GIF") {
                Text(
                    "GIF", color = Color(0xFFFFC83D), fontSize = 16.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF1FBF8F)).padding(horizontal = 8.dp, vertical = 8.dp)
                )
            } else Text(p.emoji, fontSize = 40.sp)
        }
        Spacer(Modifier.height(4.dp))
        ShopText(p.key + "T", p.title, Color.White, 14f)
        Text(p.desc, color = ShpPrivDesc, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 12.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun ShopBenefitTile(key: String, num: String, icon: @Composable () -> Unit) {
    CfgIcon(key, 47.dp, 42.dp) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(Color(0xFF1B6B55)), contentAlignment = Alignment.Center) {
            icon()
            Text(
                num, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black, style = TextStyle(shadow = Shadow(Color(0xCC000000), Offset(0f, 2f), 4f)),
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 3.dp, bottom = 1.dp)
            )
        }
    }
}

// Badge (shield) ka default drawing — admin se apni image / SVG / animation laga sakte ho (shpVipBadgeKnight / Baron).
@Composable
private fun ShopTierBadge(baron: Boolean) {
    RemoteArt(VipImg + (if (baron) "badge_baron" else "badge_knight") + ".webp", Modifier.fillMaxSize(), ContentScale.Fit)
}

// ---------------- chhota popup box ----------------

@Composable
private fun ShopDialog(onClose: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0xAA000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.padding(horizontal = 24.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF1F8F6F), Color(0xFF0E4F3D))))
                .border(2.dp, Color(0x88FFE9A8), RoundedCornerShape(22.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .padding(20.dp),
            content = content
        )
    }
}
