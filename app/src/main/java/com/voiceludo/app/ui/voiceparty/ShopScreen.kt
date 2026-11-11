package com.voiceludo.app.ui.voiceparty

import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.net.ShopItem
import com.voiceludo.app.net.ShopOrderRow
import com.voiceludo.app.net.ShopState
import com.voiceludo.app.ui.common.ConfigScreenBackground
import com.voiceludo.app.ui.common.ConfigScreenElements
import com.voiceludo.app.ui.common.RemoteArt
import kotlinx.coroutines.delay

// Shop (Yalla Ludo jaisa): Golds / Diamonds / Subscriptions (VIP Knight + Baron, 30 din).
// Payment: order dete hain, owner ka bataya hua tareeqa (Settings: shop_pay_info) se paise bhejte hain,
// admin /admin/orders par Approve karta hai to coins / diamonds / VIP khud mil jate hain (shop.go).
// Admin panel: Screens > Shop (wallpaper + extra icons / buttons).

object ShopStore {
    // 0 = Golds, 1 = Diamonds, 2 = Subscriptions (kahin se kholne par pehle se chuna ja sakta hai)
    var tab by mutableStateOf(0)
}

private val ShopTop = Color(0xFF1E8A6A)
private val ShopBottom = Color(0xFF0E4F3D)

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

    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            when (m) {
                is ServerMessage.ShopStateMsg -> main.post { shop = m.s }
                is ServerMessage.ShopOrderOk -> main.post {
                    busy = false
                    confirm = null
                    note = ""
                    orderOk = m
                }
                is ServerMessage.ShopOrders -> main.post { orders = m.orders }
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
    BackHandler(enabled = confirm != null || orderOk != null || showOrders) {
        if (orderOk != null) orderOk = null else if (confirm != null) confirm = null else showOrders = false
    }

    val s = shop
    val tab = ShopStore.tab
    val cur = s?.currency ?: "USD"

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(ShopTop, ShopBottom)))) {
        ConfigScreenBackground("shop")
        ConfigScreenElements("shop", navController, "back")

        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // ---- upar: coins, diamonds, orders, band karo ----
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                EvPill(coinText = evNum(coins), isCoin = true)
                Spacer(Modifier.width(8.dp))
                EvPill(coinText = evNum(diamonds), isCoin = false)
                Spacer(Modifier.weight(1f))
                Text(
                    "My orders", color = Color(0xFFD6F5EA), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x44000000))
                        .clickable { showOrders = true; orders = null; BackendClient.shopOrders() }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text("\u2715", color = Color(0xFFB8FFD8), fontSize = 28.sp, fontWeight = FontWeight.Black, modifier = Modifier.clickable { navController.popBackStack() }.padding(4.dp))
            }

            // ---- tabs ----
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("\uD83E\uDE99 Golds", EV_GEM + " Diamonds", "\uD83D\uDC51 Subscriptions").forEachIndexed { i, label ->
                    val sel = tab == i
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (sel) Brush.verticalGradient(listOf(Color(0xFF3DF5C0), Color(0xFF1FBF8F))) else Brush.verticalGradient(listOf(Color(0xFF1A6B55), Color(0xFF145443))))
                            .clickable { ShopStore.tab = i }.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (sel) Color.White else Color(0xFF7FC9B3), fontSize = 13.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            if (s == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Loading...", color = Color(0xFFD6F5EA), fontSize = 15.sp) }
            } else if (tab == 2) {
                ShopVipTab(s, cur, vipTab, { vipTab = it }) { confirm = it }
            } else {
                val kind = if (tab == 0) "coins" else "diamonds"
                val list = s.items.filter { it.kind == kind }
                val img = if (tab == 0) "coin" else "diamond"
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp)) {
                    for (rowStart in list.indices step 3) {
                        Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (k in 0 until 3) {
                                val idx = rowStart + k
                                if (idx < list.size) {
                                    ShopPackCard(Modifier.weight(1f), list[idx], cur, kind == "coins", "file:///android_asset/img/shop/" + img + "_" + (idx + 1) + ".webp") { confirm = it }
                                } else {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    Text(
                        "Payment ke baad admin approve karta hai, phir " + (if (tab == 0) "coins" else "diamonds") + " apne aap mil jate hain.",
                        color = Color(0xFFB8E8D6), fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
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
                Text("Payment kaise karni hai:", color = Color(0xFFD6F5EA), fontSize = 12.sp)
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
                Text("2. Payment ka screenshot aur apni Game ID owner ko bhejo.", color = Color(0xFFD6F5EA), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                Text("3. Approve hote hi aap ko item mil jayega.", color = Color(0xFFD6F5EA), fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    val wa = s?.whatsapp?.filter { it.isDigit() } ?: ""
                    if (wa.isNotEmpty()) {
                        EvButton("WhatsApp", EvGreenBtn, Color.White) {
                            val text = "Hi, I placed an order: " + ok.label + " (" + shopPriceText(ok.currency, ok.price) + "). My Game ID: " + ok.gameId
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + wa + "?text=" + Uri.encode(text))))
                            } catch (e: Exception) {
                                Toast.makeText(context, "WhatsApp nahi khul saka", Toast.LENGTH_SHORT).show()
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
                    Text("Abhi koi order nahi.", color = Color(0xFFD6F5EA), fontSize = 14.sp)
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

        ConfigScreenElements("shop", navController, "front")
    }
}

// ---------------- Golds / Diamonds ka ek pack ----------------

@Composable
private fun ShopPackCard(modifier: Modifier, it: ShopItem, cur: String, isCoin: Boolean, img: String, onBuy: (ShopItem) -> Unit) {
    Box(
        modifier.height(196.dp).clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF9BE3F7), Color(0xFF3FA8DD))))
            .border(2.dp, Color(0xCCFFFFFF), RoundedCornerShape(16.dp))
    ) {
        Column(Modifier.fillMaxSize().padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // amount patti
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF3C86B8)).padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                if (isCoin) EvCoin(16.dp) else Text(EV_GEM, fontSize = 14.sp)
                Spacer(Modifier.width(4.dp))
                Text(shopShort(it.amount), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                RemoteArt(img, Modifier.size(78.dp), ContentScale.Fit)
            }
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF8BE02B), Color(0xFF4FA60F))))
                    .border(1.5.dp, Color(0x88FFFFFF), RoundedCornerShape(10.dp))
                    .clickable { onBuy(it) }.padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(shopPriceText(cur, it.price), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
            }
        }
        if (it.tag.isNotBlank()) {
            val tagBg = when (it.tag.lowercase()) {
                "best" -> Color(0xFFD62F3A)
                "hot" -> Color(0xFFFF8A1F)
                else -> Color(0xFFE64CC8)
            }
            Text(
                it.tag, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 30.dp).background(tagBg).padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

// ---------------- Subscriptions: VIP Knight / Baron ----------------

@Composable
private fun ShopVipTab(s: ShopState, cur: String, vipTab: Int, onTab: (Int) -> Unit, onBuy: (ShopItem) -> Unit) {
    val tier = if (vipTab == 1) "baron" else "knight"
    val item = s.items.firstOrNull { it.kind == "vip" && it.tier == tier }
    val active = s.vipActive && s.vipTier == tier
    val tierName = if (vipTab == 1) "BARON" else "KNIGHT"
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("\uD83D\uDEE1\uFE0F KNIGHT", "\u2694\uFE0F BARON").forEachIndexed { i, label ->
                val sel = vipTab == i
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                        .background(if (sel) Color(0xFF2BB58E) else Color(0xFF16684F))
                        .clickable { onTab(i) }.padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (sel) Color.White else Color(0xFF7FC9B3), fontSize = 14.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(10.dp))
            Text(
                if (active) "VIP " + tierName.lowercase().replaceFirstChar { it.uppercase() } + " active \u2022 " + s.vipDaysLeft + " days left"
                else "You are not a VIP " + tierName.lowercase().replaceFirstChar { it.uppercase() } + " yet.",
                color = if (active) EvGold else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(if (vipTab == 1) "\u2694\uFE0F" else "\uD83D\uDEE1\uFE0F", fontSize = 84.sp)
            Text(tierName, color = EvGold, fontSize = 30.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(14.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x33000000)).padding(14.dp)
            ) {
                Text("Exclusive Privileges", color = Color(0xFFB8E8D6), fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Text("\uD83C\uDF81  Daily Benefits", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                Text(
                    "Subscribe karo aur " + (item?.days ?: 30L) + " din tak roz coins aur diamonds lo (Events > VIP Subscription par collect karo).",
                    color = Color(0xFFB8E8D6), fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp)
                )
            }
            Spacer(Modifier.height(16.dp))
        }
        // neeche ki patti: daily benefits + price button
        Row(
            Modifier.fillMaxWidth().background(Color(0xFF0C4A3A)).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Subscribe to get daily benefits", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EvCoin(22.dp)
                    Spacer(Modifier.width(4.dp))
                    Text(evNum(item?.dailyC ?: 0L), color = EvGold, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.width(14.dp))
                    Text(EV_GEM, fontSize = 18.sp)
                    Spacer(Modifier.width(4.dp))
                    Text(evNum(item?.dailyD ?: 0L), color = Color(0xFF6FE3FF), fontSize = 14.sp, fontWeight = FontWeight.Black)
                }
            }
            if (item != null) {
                Column(
                    Modifier.clip(RoundedCornerShape(14.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFFFFD84D), Color(0xFFE59A00))))
                        .border(1.5.dp, Color(0xAAFFFFFF), RoundedCornerShape(14.dp))
                        .clickable { onBuy(item) }.padding(horizontal = 18.dp, vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(shopPriceText(cur, item.price), color = Color(0xFF5A3A00), fontSize = 17.sp, fontWeight = FontWeight.Black)
                    Text(if (active) "Renew for " + item.days + " days" else "Subscribe for " + item.days + " days", color = Color(0xFF7A5200), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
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
