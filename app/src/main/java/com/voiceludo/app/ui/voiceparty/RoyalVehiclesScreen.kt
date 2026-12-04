package com.voiceludo.app.ui.voiceparty

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.SoonStore
import com.voiceludo.app.ui.common.safePop

// ============================================================================
// Royal Vehicle (Store shelf ke "Royal Vehicle" par tap se khulti hai).
// Vehicle = room mein aate waqt screen par chalne wali gaadi ki entry (gaadi aati hai, brake, naam, nikal jati hai).
// Tap karo to preview. Admin panel > Coming soon mein khule hue users diamonds se khareed kar lagate hain (id = "veh_<file>",
// server soon_items.go); laga ho to room mein aate hi sab ko gaadi dikhti hai (PartyScreens: VehicleRoomEntry).
// Files: assets/vehicle/<file>.svg (animated, 6 sec, transparent) + <file>.webp (list ki tasveer). SVG ka size 1600 x 640.
// ============================================================================

private class VehicleItem(val file: String, val title: String, val sub: String) {
    val id: String get() = "veh_$file"
}

private val VehicleList = listOf(
    VehicleItem("gold_supercar", "Gold Supercar", "Speeds in, hard brake with tyre smoke & sparks, headlight flash")
)

// Server ka vehicle id ("veh_gold_supercar") -> assets/vehicle ki file ("gold_supercar"); na mile to null
internal fun vehicleFileOf(id: String): String? =
    if (id.startsWith("veh_")) VehicleList.firstOrNull { it.id == id }?.file else null

// Room mein aate waqt: gaadi poori chaurai mein + naam wali patti (preview jaisa). SVG khud 6 sec chalti hai.
@Composable
internal fun VehicleRoomEntry(file: String, name: String, modifier: Modifier = Modifier) {
    // Sirf gaadi, EK baar (once = true: SVG ka 6 sec ka chakkar dohraya nahi jata). Neeche wali sunehri
    // "entered the room" patti ab nahi (user ne bola: jo entry lagayi hai bas wahi dikhe).
    Box(modifier.fillMaxWidth().aspectRatio(1600f / 640f)) {
        AssetSvgAnim("vehicle/$file.svg", Modifier.fillMaxSize(), once = true)
    }
}

@Composable
fun RoyalVehiclesScreen(navController: NavController) {
    BackHandler { navController.safePop() }
    var preview by remember { mutableStateOf<VehicleItem?>(null) }
    preview?.let { VehiclePreview(it) { preview = null } }
    SoonShopEffects() // khareeda / qeemat ka hal + khareedne ka jawab

    Column(Modifier.fillMaxSize().background(Color(0xFF177656)).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clickable { navController.safePop() }, contentAlignment = Alignment.Center) {
                Text("‹", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black)
            }
            Text(
                "Royal Vehicle", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.weight(1f), textAlign = TextAlign.Center
            )
            Spacer(Modifier.size(44.dp))
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(SoonGate.label(), color = Color(0xFFFFD54A), fontSize = 17.sp, fontWeight = FontWeight.Black)
            Text(
                if (SoonGate.open()) "Plays on screen when you enter a room. Tap to preview, buy with diamonds." else "Plays on screen when you enter a room. Tap to preview.",
                color = Color(0xCCFFFFFF), fontSize = 12.sp
            )
            VehicleList.forEach { v ->
                val vInUse = SoonStore.vehicle == v.id
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(Brush.verticalGradient(listOf(Color(0x40000000), Color(0x22000000))))
                        .border(if (vInUse) 2.dp else 1.dp, if (vInUse) Color(0xFFFFD54A) else Color(0x33FFFFFF), RoundedCornerShape(16.dp))
                        .clickable { preview = v }
                ) {
                    Column(Modifier.fillMaxWidth().padding(10.dp)) {
                        AsyncImage(
                            model = "file:///android_asset/vehicle/${v.file}.webp", contentDescription = v.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().aspectRatio(2.6f).padding(horizontal = 18.dp, vertical = 6.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(v.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                        Text("Tap to preview", color = Color(0xCCFFFFFF), fontSize = 12.sp)
                    }
                    SoonItemButton(
                        v.id, v.title, inUse = vInUse,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 14.dp),
                        onUse = { BackendClient.soonUse(v.id) }, onOff = { BackendClient.soonUse("off:vehicle") }
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// Preview: andheri screen par gaadi ki entry (SVG apne aap 6 sec mein dohrati hai) + user ka naam wali sunehri patti
// usi waqt jab gaadi rukti hai (1.3s se 4.2s tak) — room mein bilkul aise dikhega.
@Composable
private fun VehiclePreview(v: VehicleItem, onDismiss: () -> Unit) {
    var replay by remember { mutableStateOf(0) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xF0120C22), Color(0xF02A1640))))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(v.title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
                Text(v.sub, color = Color(0xCCFFFFFF), fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
                Spacer(Modifier.height(4.dp))
                SoonItemButton(
                    v.id, v.title, inUse = SoonStore.vehicle == v.id,
                    onUse = { BackendClient.soonUse(v.id) }, onOff = { BackendClient.soonUse("off:vehicle") }
                )
                Spacer(Modifier.height(30.dp))
                key(replay) {
                    // Room jaisa: gaadi ek baar guzarti hai (dobara dekhne ke liye Replay)
                    Box(Modifier.fillMaxWidth().aspectRatio(1600f / 640f)) {
                        AssetSvgAnim("vehicle/${v.file}.svg", Modifier.fillMaxSize(), once = true)
                    }
                }
                Spacer(Modifier.height(36.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        Modifier.clip(RoundedCornerShape(10.dp)).background(Brush.verticalGradient(listOf(Color(0xFFA6EA2E), Color(0xFF5DB80C))))
                            .clickable { replay++ }.padding(horizontal = 22.dp, vertical = 9.dp)
                    ) { Text("↻ Replay", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black) }
                    Box(
                        Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x55FFFFFF))
                            .clickable { onDismiss() }.padding(horizontal = 22.dp, vertical = 9.dp)
                    ) { Text("Close", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black) }
                }
            }
        }
    }
}

// Sunehri patti: [DP] <naam> entered the room — gaadi rukne par aati hai, nikalne se pehle chali jati hai (6 sec ka chakkar)
@Suppress("unused") // ab room / preview mein nahi dikhti (user ne hatwayi) — wapas chahiye ho to VehicleRoomEntry mein lagao
@Composable
private fun VehicleNameTag(name: String) {
    val t = rememberInfiniteTransition(label = "vehTag")
    val a by t.animateFloat(
        initialValue = 0f, targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 6000
                0f at 0; 0f at 1250; 1f at 1500; 1f at 4100; 0f at 4450; 0f at 6000
            }, RepeatMode.Restart
        ), label = "vehTagA"
    )
    val sc by t.animateFloat(
        initialValue = 0.6f, targetValue = 0.6f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 6000
                0.6f at 0; 0.6f at 1250; 1.08f at 1500 with LinearEasing; 1f at 1680; 1f at 4100; 0.9f at 4450; 0.6f at 6000
            }, RepeatMode.Restart
        ), label = "vehTagS"
    )
    Row(
        Modifier.graphicsLayer { alpha = a; scaleX = sc; scaleY = sc }
            .clip(RoundedCornerShape(50))
            .background(Brush.horizontalGradient(listOf(Color(0xFF8A5A00), Color(0xFFF5B50A), Color(0xFF8A5A00))))
            .border(1.5.dp, Color(0xFFFFF3C4), RoundedCornerShape(50))
            .padding(start = 5.dp, end = 16.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(30.dp).clip(CircleShape).border(1.5.dp, Color.White, CircleShape)) {
            AvatarImage(BackendClient.myAvatar, 30.dp, BackendClient.gameId)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            "$name  entered the room", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}
