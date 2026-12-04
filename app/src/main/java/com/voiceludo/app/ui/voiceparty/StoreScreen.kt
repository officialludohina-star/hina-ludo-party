package com.voiceludo.app.ui.voiceparty

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.ui.common.AsyncImage
import com.voiceludo.app.ui.common.safeNavigate
import com.voiceludo.app.ui.common.safePop

// Store screen (home par shop-cart tap karne se khulti hai) — Yalla Ludo wali "shelf" screen:
//   - upar user ke diamonds + "+" (diamond khareedne wali ShopScreen yahin se khulti hai) aur X (band)
//   - sale banner NAHI (sirf background); shelf par: Ludo Skin, Sticker, Profile Card, Ornament, Unique ID, Theme, Royal Vehicle, Entry Effects
//   - sab kuch reference screenshot se kata hua (assets/img/shop_*.png / shop_bg.jpg), background rang wahi.
// Saari positions reference screenshot (720 px chaurai) ke hisaab se hain aur screen ki chaurai ke saath scale hoti hain.

private const val REF_W = 720f
private const val ASSET = "file:///android_asset/img/"

private class StoreItem(val file: String, val label: String, val x: Float, val row: Int)

// 3 items ek row mein, har sprite 236 x 243 (reference px). Row 1 ka upar (y) 436, aage har row +243.
private val StoreItems = listOf(
    StoreItem("shop_ludo_skin.png", "Ludo Skin", 4f, 0),
    StoreItem("shop_sticker.png", "Sticker", 244f, 0),
    StoreItem("shop_profile_card.png", "Profile Card", 484f, 0),
    StoreItem("shop_ornament.png", "Ornament", 4f, 1),
    StoreItem("shop_unique_id.png", "Unique ID", 244f, 1),
    StoreItem("shop_theme.png", "Theme", 484f, 1),
    StoreItem("shop_royal_vehicle.png", "Royal Vehicle", 4f, 2),
    StoreItem("shop_entry_effects.png", "Entry Effects", 244f, 2)
)
private const val ITEM_Y = 436f
private const val ROW_STEP = 243f
private const val ITEM_W = 236f
private const val ITEM_H = 243f

@Composable
fun StoreScreen(navController: NavController) {
    val context = LocalContext.current
    var diamonds by remember { mutableStateOf(BackendClient.diamonds) }

    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            when (m) {
                is ServerMessage.Wallet -> main.post { m.diamonds?.let { diamonds = it } }
                is ServerMessage.Auth -> main.post { diamonds = m.diamonds }
                else -> {}
            }
        }
        BackendClient.addListener(l)
        onDispose { BackendClient.removeListener(l) }
    }
    BackHandler { navController.safePop() }

    val diamondText = BackendClient.diamondsText.ifBlank { com.voiceludo.app.ui.ludo.formatCoins(diamonds) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF177656))) {
        val s = maxWidth.value / REF_W
        fun d(v: Float): Dp = (v * s).dp

        // Background (1920 ref px lambi, chaurai screen ke barabar)
        AsyncImage(
            model = ASSET + "shop_bg.jpg",
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxWidth().height(d(1920f))
        )

        // ---- Upar: diamonds + "+" ----
        AsyncImage(
            model = ASSET + "shop_diamond_pill.png",
            contentDescription = "diamonds",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.offset(x = d(262f), y = d(92f)).size(d(204f), d(66f))
        )
        Box(
            Modifier.offset(x = d(330f), y = d(92f)).size(d(76f), d(66f)),
            contentAlignment = Alignment.Center
        ) {
            val fs = when {
                diamondText.length <= 3 -> 30f
                diamondText.length <= 5 -> 26f
                diamondText.length <= 7 -> 21f
                else -> 17f
            }
            // Dabbe (76 x 66 ref) ke andar hi rahe — lamba ho to font aur chhota (FitText)
            com.voiceludo.app.ui.common.FitText(
                diamondText, color = Color.White, maxFontSize = (fs * s).sp,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
            )
        }
        // "+" : diamond khareedne wali screen
        Box(
            Modifier.offset(x = d(402f), y = d(92f)).size(d(58f), d(66f))
                .clickable { ShopStore.tab = 1; navController.safeNavigate("vp_shop") { launchSingleTop = true } }
        )
        // X : band
        AsyncImage(
            model = ASSET + "shop_close_x.png",
            contentDescription = "close",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.offset(x = d(642f), y = d(92f)).size(d(66f), d(66f)).clickable { navController.safePop() }
        )

        // ---- Shelf: 8 items ----
        StoreItems.forEach { item ->
            AsyncImage(
                model = ASSET + item.file,
                contentDescription = item.label,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.offset(x = d(item.x), y = d(ITEM_Y + ROW_STEP * item.row)).size(d(ITEM_W), d(ITEM_H))
                    .clickable {
                        if (item.label == "Entry Effects") navController.safeNavigate("vp_entry_fx") { launchSingleTop = true }
                        else if (item.label == "Profile Card") navController.safeNavigate("vp_profile_cards") { launchSingleTop = true }
                        else if (item.label == "Royal Vehicle") navController.safeNavigate("vp_royal_vehicles") { launchSingleTop = true }
                        else if (item.label == "Ludo Skin") navController.safeNavigate("vp_ludo_skin") { launchSingleTop = true }
                        else Toast.makeText(context, item.label + ": coming soon", Toast.LENGTH_SHORT).show()
                    }
            )
        }
    }
}
