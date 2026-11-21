package com.voiceludo.app.ui.voiceparty
import com.voiceludo.app.ui.common.safeNavigate
import com.voiceludo.app.ui.common.safePop

import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
// Payment: order dete hain, owner ka bataya hua tareeqa (Settings: shop_pay_info) se paise bhejte hain,
// admin /admin/orders par Approve karta hai to coins / diamonds / VIP khud mil jate hain (shop.go).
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
    var confirm by remember { mutableStateOf<ShopItem?>(null) }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var orderOk by remember { mutableStateOf<ServerMessage.ShopOrderOk?>(null) }
    var orders by remember { mutableStateOf<List<ShopOrderRow>?>(null) }
    var showOrders by remember { mutableStateOf(false) }
    var rewardPopup by remember { mutableStateOf<Triple<String, Long, Long>?>(null) } // VIP daily bonus collect

    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            when (m) {
                is ServerMessage.ShopStateMsg -> main.post { shop = m.s; RoyalStore.state = m.s.royal }
                is ServerMessage.RoyalStateMsg -> main.post { RoyalStore.state = m.r }
                is ServerMessage.ShopOrderOk -> main.post {
                    busy = false
                    confirm = null
                    note = ""
                    orderOk = m
                }
                is ServerMessage.ShopOrders -> main.post { orders = m.orders }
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
        onDispose { BackendClient.removeListener(l) }
    }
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
    BackHandler(enabled = confirm != null || orderOk != null || showOrders || rewardPopup != null) {
        if (rewardPopup != null) rewardPopup = null
        else if (orderOk != null) orderOk = null else if (confirm != null) confirm = null else showOrders = false
    }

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
                ShopVipTab(s, cur, vipTab, { vipTab = it }, { confirm = it }, busy, { busy = true; BackendClient.eventsClaim("vip_bonus:" + it) }) { showOrders = true; orders = null; BackendClient.shopOrders() }
            } else {
                val kind = if (tab == 0) "coins" else "diamonds"
                ShopPackGrid(s.items.filter { it.kind == kind }, cur, tab == 0, royal, { navController.safeNavigate("vp_royal") }) { confirm = it }
            }
        }

        // ---- neeche ki "Golds / Diamonds Details >>" patti (Golds / Diamonds tab par) ----
        if (s != null && tab != 2) {
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp)) {
                CfgItem("shpDetailsBtn") {
                    Text(
                        cfgLabel("shpDetailsBtn", if (tab == 0) "Golds Details >>" else "Diamonds Details >>"),
                        color = Color(0xFF3AA883), fontSize = cfgFont("shpDetailsBtn", 16).sp, fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(188.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF1B7C60))
                            .border(1.dp, Color(0xFF2B9A78), RoundedCornerShape(18.dp))
                            .clickable { showOrders = true; orders = null; BackendClient.shopOrders() }
                            .padding(vertical = 5.dp)
                    )
                }
            }
        }

        // ---- order confirm ----
        val ci = confirm
        if (ci != null && s != null) {
            ShopDialog(onClose = { if (!busy) confirm = null }) {
                Text("Confirm order", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(10.dp))
                Text(shopLabel(ci), color = EvGold, fontSize = 18.sp, fontWeight = FontWeight.Black)
                Text(shopPriceText(cur, ci.price), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Text("How to make a payment:", color = Color(0xFFD6F5EA), fontSize = 12.sp)
                Text(
                    if (s.payInfo.isBlank()) "Order ke baad owner aap se rabta karega." else s.payInfo,
                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 4.dp)
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x44000000))
                        .border(1.5.dp, Color(0x55FFFFFF), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (note.isEmpty()) Text("Transaction ID / note (optional)", color = Color(0xFF9CC9BA), fontSize = 14.sp)
                    BasicTextField(
                        value = note, onValueChange = { if (it.length <= 120) note = it }, singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp), modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    EvButton("Cancel", Color(0xFF5E7F75), Color.White, enabled = !busy) { confirm = null }
                    EvButton(if (busy) "..." else "Place order", EvGold, Color(0xFF5A3A00), enabled = !busy) {
                        busy = true
                        BackendClient.shopOrder(ci.id, note.trim())
                    }
                }
            }
        }

        // ---- order ho gaya ----
        val ok = orderOk
        if (ok != null) {
            ShopDialog(onClose = { orderOk = null }) {
                Text("\u2714 Order placed", color = Color(0xFF7CFFA1), fontSize = 20.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(10.dp))
                Text(ok.label, color = EvGold, fontSize = 17.sp, fontWeight = FontWeight.Black)
                Text(shopPriceText(ok.currency, ok.price), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("Your Game ID: " + ok.gameId, color = Color(0xFFD6F5EA), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(10.dp))
                Text("1. Payment karo:", color = Color(0xFFD6F5EA), fontSize = 12.sp)
                Text(
                    if (s == null || s.payInfo.isBlank()) "Owner ke bataye hue tareeqe se." else s.payInfo,
                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 3.dp)
                )
                Text("2. Send the payment screenshot and your Game ID to the owner.", color = Color(0xFFD6F5EA), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                Text("3. You will get the item as soon as it is approved.", color = Color(0xFFD6F5EA), fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    val wa = s?.whatsapp?.filter { it.isDigit() } ?: ""
                    if (wa.isNotEmpty()) {
                        EvButton("WhatsApp", EvGreenBtn, Color.White) {
                            val text = "Hi, I placed an order: " + ok.label + " (" + shopPriceText(ok.currency, ok.price) + "). My Game ID: " + ok.gameId
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + wa + "?text=" + Uri.encode(text))))
                            } catch (e: Exception) {
                                Toast.makeText(context, "Could not open WhatsApp", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    EvButton("OK", EvGold, Color(0xFF5A3A00)) { orderOk = null }
                }
            }
        }

        // ---- mere orders ----
        if (showOrders) {
            EvSheet("My orders", onClose = { showOrders = false }) {
                val list = orders
                if (list == null) {
                    Text("Loading...", color = Color(0xFFD6F5EA), fontSize = 14.sp)
                } else if (list.isEmpty()) {
                    Text("No orders yet.", color = Color(0xFFD6F5EA), fontSize = 14.sp)
                } else {
                    for (o in list) {
                        val col = when (o.status) {
                            "approved" -> Color(0xFF7CFFA1)
                            "rejected" -> Color(0xFFFF9B9B)
                            else -> Color(0xFFFFE08A)
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x33000000)).padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(o.label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
                                Text(shopPriceText(o.currency, o.price), color = Color(0xFFD6F5EA), fontSize = 12.sp)
                                if (o.note.isNotBlank()) Text(o.note, color = Color(0xFFB8E8D6), fontSize = 11.sp)
                            }
                            Text(o.status.replaceFirstChar { it.uppercase() }, color = col, fontSize = 13.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }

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
        ShopPill(Modifier.weight(1f), "shpCoinPill", coins.toString(), true)
        Spacer(Modifier.width(12.dp))
        ShopPill(Modifier.weight(1f), "shpGemPill", diamonds.toString(), false)
        Spacer(Modifier.width(10.dp))
        CfgIcon("shpClose", 36.dp, 36.dp, onTap = onClose) {
            Text("\u2715", color = Color(0xFF7BE8A0), fontSize = 30.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun ShopPill(modifier: Modifier, key: String, text: String, isCoin: Boolean) {
    Box(modifier.height(36.dp), contentAlignment = Alignment.CenterStart) {
        Box(
            Modifier.padding(start = 16.dp).fillMaxWidth().height(26.dp).clip(RoundedCornerShape(13.dp)).background(ShpPill),
            contentAlignment = Alignment.Center
        ) { Text(text, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 12.dp)) }
        CfgIcon(key, 36.dp, 36.dp) { if (isCoin) ShopCoinArt(Modifier.fillMaxSize()) else ShopGemArt(Modifier.fillMaxSize()) }
    }
}

// ---------------- Golds / Diamonds / Subscriptions tabs ----------------

@Composable
private fun ShopTabs(tab: Int) {
    val keys = listOf(Triple("shpTabGolds", "Golds", "shpTabIconGolds"), Triple("shpTabDiamonds", "Diamonds", "shpTabIconDiamonds"), Triple("shpTabSubs", "Subscriptions", "shpTabIconSubs"))
    Row(Modifier.fillMaxWidth().padding(horizontal = 9.dp).clip(RoundedCornerShape(10.dp)).height(44.dp)) {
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
                            else -> Text("\uD83D\uDC51", fontSize = 15.sp, modifier = Modifier.alpha(if (sel) 1f else 0.5f))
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
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 16.dp).height(109.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF45D6A6), Color(0xFF2DB58A))))
            .border(2.dp, Color(0xFFC3E36E), RoundedCornerShape(12.dp))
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
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (k in 0 until 3) {
                    val idx = rowStart + k
                    if (idx < list.size) {
                        ShopPackCard(Modifier.weight(1f), list[idx], cur, isCoin, idx + 1, "file:///android_asset/img/shop/" + img + "_" + (idx + 1) + ".webp", onBuy)
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
            // patri (shelf) jis par cards rakhe hain
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp).offset(y = (-2).dp).height(20.dp)
                    .clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF2FB08C), Color(0xFF1C7E62))))
            ) { CfgBgArt("shpShelf") }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun ShopPackCard(modifier: Modifier, it: ShopItem, cur: String, isCoin: Boolean, n: Int, defImg: String, onBuy: (ShopItem) -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(modifier.height(148.dp)) {
        Box(
            Modifier.fillMaxSize().clip(shape)
                .background(Brush.radialGradient(listOf(Color(0xFFBDF1FF), Color(0xFF72C6EE), Color(0xFF4BA6DC))))
                .border(2.dp, Color(0xFFE3F7FF), shape)
        ) { CfgBgArt("shpCardBg") }
        Column(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // amount patti
            Row(
                Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF4B93C2)),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                if (isCoin) CfgIcon("shpCoinIcon", 16.dp, 16.dp) { ShopCoinArt(Modifier.fillMaxSize()) }
                else CfgIcon("shpGemIcon", 16.dp, 16.dp) { ShopGemArt(Modifier.fillMaxSize()) }
                Spacer(Modifier.width(3.dp))
                Text(shopShort(it.amount), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val ik = (if (isCoin) "shpCoinImg" else "shpGemImg") + n
                CfgIcon(ik, 72.dp, 64.dp) { RemoteArt(defImg, Modifier.fillMaxSize(), ContentScale.Fit) }
            }
            Box(
                Modifier.fillMaxWidth().height(31.dp).clip(RoundedCornerShape(8.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFFA6EA2E), Color(0xFF5DB80C))))
                    .border(1.dp, Color(0x99FFFFFF), RoundedCornerShape(8.dp))
                    .clickable { onBuy(it) },
                contentAlignment = Alignment.Center
            ) {
                CfgBgArt("shpPriceBtn")
                Text(shopPriceText(cur, it.price), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
            }
        }
        if (it.tag.isNotBlank()) ShopTag(it.tag, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun ShopTag(tag: String, modifier: Modifier) {
    when (tag.lowercase()) {
        "hot" -> CfgItem("shpTagHot", modifier.offset(x = 4.dp, y = (-4).dp)) {
            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                Text("\uD83D\uDD25", fontSize = 32.sp)
                Text("HOT", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.BottomCenter))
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
            Box(Modifier.offset(x = (bLeft * sc).dp, y = ((bTop - 290f) * sc).dp)) {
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
                            Text(shopVipPrice(cur, item.price), color = Color(0xFFA47509), fontSize = 14.5.sp, fontWeight = FontWeight.Black)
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
