package com.voiceludo.app.ui.voiceparty

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.ui.common.AsyncImage
import com.voiceludo.app.ui.common.safeNavigate
import com.voiceludo.app.ui.common.safePop

// ============================================================================
// Store ki andar wali screens (Profile Card, Entry Effects, Royal Vehicle) ka ek jaisa design — Ludo Skin jaisa:
//   hara roshan background, upar heere (+ = Diamond shop) aur game ka close, beech mein teer wali patti par naam,
//   har cheez ek chamakdar card mein (naam ki patti, roshan dabba, neeche "Tap to preview" + button), card shelf par rakha.
// Preview: neeli ribbon par naam, peeche ghoomti roshni ki kirnein.
// ============================================================================

private val StBg = Brush.verticalGradient(listOf(Color(0xFF145A45), Color(0xFF0D3F31), Color(0xFF082A21)))

@Composable
internal fun StoreInnerScreen(title: String, hint: String, navController: NavController, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(StBg)) {
    StoreAmbient()
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.height(44.dp).width(170.dp)
                    .clickable { ShopStore.tab = 1; navController.safeNavigate("vp_shop") { launchSingleTop = true } },
                contentAlignment = Alignment.CenterStart
            ) {
                Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(34.dp).clip(RoundedCornerShape(17.dp)).background(Color(0xFF14523C))) {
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
            GameCloseIcon(38.dp, Modifier.clickable { navController.safePop() })
        }
        SkinSectionTitle(title)
        if (hint.isNotBlank()) {
            Text(
                hint, color = Color(0xE6FFFFFF), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)
            )
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 6.dp, bottom = 24.dp),
            content = content
        )
    }
    }
}

// Choti peeli patti: "Coming soon" / "Available" waghera (section ke upar)
@Composable
internal fun StoreSubHeader(text: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(2.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xAAFFE27A)))))
        Text(
            text, color = Color(0xFFFFE27A), fontSize = 16.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 10.dp),
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0x66003322), androidx.compose.ui.geometry.Offset(0f, 2f), 3f))
        )
        Box(Modifier.weight(1f).height(2.dp).background(Brush.horizontalGradient(listOf(Color(0xAAFFE27A), Color.Transparent))))
    }
}

// Poori chaurai ka card (Entry Effects / Profile Card / Vehicle): asli display case — gehra sheesha, upar naam (saaf safed),
// beech mein spotlight wala dabba (art), neeche "Tap to preview" + button. Laga hua = sunehri kinari. Sheeshe ke takhte par rakha.
@Composable
internal fun StoreShowcaseCard(
    title: String, inUse: Boolean, locked: Boolean, onClick: () -> Unit,
    sub: String = "Tap to preview",
    art: @Composable BoxScope.() -> Unit,
    action: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Box(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        SkinShelf(Modifier.align(Alignment.BottomCenter))
        Column(
            Modifier.padding(start = 14.dp, end = 14.dp, bottom = 20.dp).fillMaxWidth()
                .shadow(9.dp, shape, ambientColor = Color(0x99000000), spotColor = Color(0xAA000000)).clip(shape)
                .background(Brush.verticalGradient(listOf(Color(0xFF1E5546), Color(0xFF113428), Color(0xFF0B241C))))
                .border(
                    if (inUse) 1.5.dp else 1.dp,
                    if (inUse) Brush.verticalGradient(listOf(Color(0xFFFFF3B0), Color(0xFFE0A100))) else Brush.verticalGradient(listOf(Color(0x66FFFFFF), Color(0x14FFFFFF))),
                    shape
                )
                .clickable { onClick() }
        ) {
            // Naam (saaf safed) + "In use"
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title, color = if (inUse) Color(0xFFFFE27A) else Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0x99000000), androidx.compose.ui.geometry.Offset(0f, 2f), 4f))
                )
                if (inUse) Text(
                    "In use", color = Color(0xFF4A2E00), fontSize = 10.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFFFFE58A), Color(0xFFE0A100)))).padding(horizontal = 6.dp, vertical = 1.dp)
                )
                if (locked) androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.seat_lock_yellow), "Locked",
                    Modifier.padding(start = 6.dp).size(20.dp)
                )
            }
            // Spotlight wala dabba
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp).clip(RoundedCornerShape(12.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF0A1F19), Color(0xFF133A2F))))
                    .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(12.dp))
                    .drawWithContent {
                        drawRect(Brush.radialGradient(listOf(Color(0x38FFFFFF), Color(0x00FFFFFF)),
                            center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * 0.3f), radius = size.width * 0.6f))
                        drawContent()
                        drawRect(Brush.verticalGradient(listOf(Color(0x1AFFFFFF), Color.Transparent), endY = size.height * 0.3f))
                    }
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) { art() }
            // Neeche: "Tap to preview" + button
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(sub, color = Color(0xB3E6FFF5), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 2)
                action()
            }
        }
    }
}

// Preview ke upar: neeli ribbon par naam + chhoti line
@Composable
internal fun StorePreviewTitle(title: String, sub: String = "") {
    Column(Modifier.fillMaxWidth().padding(horizontal = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        SkinRibbon(title)
        if (sub.isNotBlank()) Text(sub, color = Color(0xDDFFFFFF), fontSize = 12.5.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp))
    }
}

// Preview ka peeche: andhera + beech mein dheere ghoomti roshni ki kirnein
@Composable
internal fun BoxScope.StorePreviewBackdrop() {
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "spb")
    val spin by inf.animateFloat(0f, 360f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(14000, easing = androidx.compose.animation.core.LinearEasing)), label = "spin")
    androidx.compose.foundation.Canvas(Modifier.matchParentSize().graphicsLayer(rotationZ = spin, alpha = 0.55f)) {
        val cx = size.width / 2f; val cy = size.height / 2f; val r = size.maxDimension
        for (i in 0 until 16) {
            val a0 = Math.toRadians(i * 22.5).toFloat(); val a1 = Math.toRadians(i * 22.5 + 9).toFloat()
            drawPath(androidx.compose.ui.graphics.Path().apply {
                moveTo(cx, cy)
                lineTo(cx + r * kotlin.math.cos(a0), cy + r * kotlin.math.sin(a0))
                lineTo(cx + r * kotlin.math.cos(a1), cy + r * kotlin.math.sin(a1)); close()
            }, Brush.radialGradient(listOf(Color(0x5560E8FF), Color(0x0060E8FF)), center = androidx.compose.ui.geometry.Offset(cx, cy), radius = r * 0.6f))
        }
    }
}

// Preview ke neeche ke button (Replay hara, Close game ka)
@Composable
internal fun StoreReplayButton(onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(12.dp)).background(Brush.verticalGradient(listOf(Color(0xFFB8F04A), Color(0xFF5DB80C))))
            .border(1.5.dp, Color(0xFFE6FFC2), RoundedCornerShape(12.dp))
            .clickable { onClick() }.padding(horizontal = 26.dp, vertical = 10.dp)
    ) { Text("↻ Replay", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black) }
}
