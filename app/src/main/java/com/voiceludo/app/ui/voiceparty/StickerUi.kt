package com.voiceludo.app.ui.voiceparty

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.voiceludo.app.audio.SoundManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ============================================================================
// Room stickers — gift icon dabao -> neeche 4-4 ki line mein stickers; ek par tap karo ->
// room ke sab logon ki screen par woh sticker animation ke saath aata hai.
//
//   Tasveerein : app/src/main/assets/stickers/s001.webp ... s144.webp (transparent)
//   Bhejna     : BackendClient.partySticker("s017")  -> server -> "party_sticker" sab ko
//   Naya sticker jodna ho: file s145.webp assets/stickers mein rakho, STICKER_COUNT 145 karo
//                          aur backend party.go mein partyStickerCount bhi 145 karo.
// ============================================================================

const val STICKER_COUNT = 144

data class PartyStickerEvent(val id: Long, val name: String, val stickerId: String)

fun stickerId(n: Int): String = "s" + n.toString().padStart(3, '0')
fun stickerUrl(id: String): String = "file:///android_asset/stickers/$id.webp"

// ---- Neeche ka sheet: 4 stickers ek line mein, upar-neeche scroll ----
@Composable
fun StickerSheet(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    BackHandler { onDismiss() }
    Box(Modifier.fillMaxSize()) {
        // Piche andhera — us par tap = sheet band
        Box(
            Modifier.fillMaxSize().background(Color(0x66000000)).clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null
            ) { onDismiss() }
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.5f)
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF2B1E6B), Color(0xFF150F3C))))
                .pointerInput(Unit) { detectTapGestures { } } // sheet par tap piche wale tak na jaye
                .navigationBarsPadding()
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Stickers", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(Color(0x33FFFFFF)).clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) { Text("\u2715", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black) }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(STICKER_COUNT) { i ->
                    val id = stickerId(i + 1)
                    Box(
                        Modifier.aspectRatio(1f).clip(RoundedCornerShape(14.dp))
                            .background(Color(0x1FFFFFFF))
                            .clickable { SoundManager.playClick(); onPick(id) }
                            .padding(6.dp)
                    ) {
                        AsyncImage(
                            model = stickerUrl(id), contentDescription = null,
                            contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

// ---- Room ki screen par aata hua sticker (pop-in, ruk kar, halka upar ja kar gayab) ----
@Composable
fun StickerOverlay(queue: List<PartyStickerEvent>) {
    val current = queue.firstOrNull() ?: return
    key(current.id) {
        val scale = remember { Animatable(0.2f) }
        val alpha = remember { Animatable(0f) }
        val lift = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            launch { scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) }
            launch { alpha.animateTo(1f, tween(180)) }
            // Bahut stickers line mein hon to jaldi jaldi dikhao
            delay(if (queue.size > 2) 900L else 2300L)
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
                    contentScale = ContentScale.Fit, modifier = Modifier.size(230.dp)
                )
                Text(
                    current.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x99000000))
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
    }
}
