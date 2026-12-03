package com.voiceludo.app.ui.voiceparty

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.voiceludo.app.R
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.SoonStore
import com.voiceludo.app.ui.common.safePop

// ============================================================================
// Profile Cards (Store shelf ke "Profile Card" par tap se khulti hai).
// Profile card = room mein kisi ki DP par tap karne se khulne wale user card ke PEECHE ki animated tasveer (DP aage, card peeche).
// Tap karo to preview. Admin panel > Coming soon mein khule hue users diamonds se khareed kar lagate hain (id = "card_<file>",
// server soon_items.go); laga ho to room mein sab ko us ke user card ke peeche yahi card dikhta hai (RoomUserCard).
// Files: assets/profilecard/<file>.svg (animated) + <file>.webp (list ki tasveer). Card ka size 2:1.
// ============================================================================

private class ProfileCardItem(val file: String, val title: String, val sub: String) {
    val id: String get() = "card_$file"
}

private val ProfileCardList = listOf(
    ProfileCardItem("starry", "Starry Promise", "Romantic night bridge — stars, floating hearts, glowing heart"),
    ProfileCardItem("cars", "Red Carpet Royale", "Red carpet supercars — rose petals, headlights, camera flashes"),
    ProfileCardItem("butterfly", "Golden Butterfly", "Glowing butterfly — fluttering wings, fireflies, golden flowers")
)

// Server ka card id ("card_starry") -> assets/profilecard ki file ("starry"); na mile to null
internal fun profileCardFileOf(id: String): String? =
    if (id.startsWith("card_")) ProfileCardList.firstOrNull { it.id == id }?.file else null

private val PcTop = Color(0xFF101D23)

@Composable
fun ProfileCardsScreen(navController: NavController) {
    BackHandler { navController.safePop() }
    var preview by remember { mutableStateOf<ProfileCardItem?>(null) }
    preview?.let { ProfileCardPreview(it) { preview = null } }
    SoonShopEffects() // khareeda / qeemat ka hal + khareedne ka jawab

    Column(Modifier.fillMaxSize().background(Color(0xFF177656)).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clickable { navController.safePop() }, contentAlignment = Alignment.Center) {
                Text("‹", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black)
            }
            Text(
                "Profile Cards", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black,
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
                if (SoonGate.open()) "Shows behind your photo when someone opens your card in a room. Tap to preview, buy with diamonds."
                else "Shows behind your photo when someone opens your card in a room. Tap to preview.",
                color = Color(0xCCFFFFFF), fontSize = 12.sp, modifier = Modifier.padding(top = 0.dp)
            )
            ProfileCardList.forEach { pc ->
                val pcInUse = SoonStore.card == pc.id
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x33000000))
                        .border(if (pcInUse) 2.dp else 1.dp, if (pcInUse) Color(0xFFFFD54A) else Color(0x33FFFFFF), RoundedCornerShape(16.dp))
                        .clickable { preview = pc }
                ) {
                    Column(Modifier.fillMaxWidth().padding(10.dp)) {
                        AsyncImage(
                            model = "file:///android_asset/profilecard/${pc.file}.webp", contentDescription = pc.title,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(2f).clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(pc.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                        Text("Tap to preview", color = Color(0xCCFFFFFF), fontSize = 12.sp)
                    }
                    SoonItemButton(
                        pc.id, pc.title, inUse = pcInUse,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 14.dp),
                        onUse = { BackendClient.soonUse(pc.id) }, onOff = { BackendClient.soonUse("off:card") }
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// Preview: room wala user card (neeche se khulne wali sheet) — card upar poori chaurai mein (2:1), DP card ke beech AAGE,
// naam / ID card ke neeche wale hisse par, phir pehle jaise buttons. Jab koi card lagayega to room mein aisa hi dikhega.
@Composable
private fun ProfileCardPreview(pc: ProfileCardItem, onDismiss: () -> Unit) {
    val myGid = BackendClient.gameId
    val name = BackendClient.myName.ifBlank { "Your Name" }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Color(0xD8000000)).clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null
            ) { onDismiss() }
        ) {
            // Upar: naam + Coming soon + Close
            Column(
                Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(pc.title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
                Text(pc.sub, color = Color(0xCCFFFFFF), fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
                Spacer(Modifier.height(4.dp))
                SoonItemButton(
                    pc.id, pc.title, inUse = SoonStore.card == pc.id,
                    onUse = { BackendClient.soonUse(pc.id) }, onOff = { BackendClient.soonUse("off:card") }
                )
                Spacer(Modifier.height(6.dp))
                Text("Preview: how your card looks in a room", color = Color(0xCCFFFFFF), fontSize = 12.sp)
            }
            // Neeche: room ka user card
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(PcTop)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(2f)) {
                    // Card (peeche) — animated
                    AssetSvgAnim("profilecard/${pc.file}.svg", Modifier.fillMaxSize(), cover = true)
                    // Neeche halka andhera taake naam saaf padha jaye aur card panel mein mil jaye
                    Box(
                        Modifier.fillMaxWidth().height(maxHeight * 0.42f).align(Alignment.BottomCenter)
                            .background(Brush.verticalGradient(listOf(Color(0x00101D23), Color(0xCC101D23), PcTop)))
                    )
                    // DP (aage) — card ke beech, laga hua frame bhi
                    Box(
                        Modifier.align(Alignment.TopCenter).offset(y = maxHeight * 0.16f).size(96.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val frame = com.voiceludo.app.net.FrameStore.frameOf(myGid)
                        val hasFrame = frame.isNotBlank() && frame != FrameCatalog.CLASSIC
                        if (hasFrame) AvatarImage(BackendClient.myAvatar, frameFitPhoto(frame, 96.dp, 96.dp), myGid)
                        else Box(Modifier.size(90.dp).clip(androidx.compose.foundation.shape.CircleShape).border(2.dp, Color.White, androidx.compose.foundation.shape.CircleShape)) {
                            AvatarImage(BackendClient.myAvatar, 90.dp, myGid)
                        }
                        if (frame.isNotBlank()) FrameOverlay(frame, frameFitPhoto(frame, 96.dp, 96.dp))
                    }
                    // Naam + ID card ke neeche wale hisse par
                    Column(
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        if (myGid > 0L) GameIdLabel(myGid, 14.sp, Color(0xFFB9BCE8), FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(14.dp))
                // Pehle jaise buttons (sirf dikhawa)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    PcAction(R.drawable.uc_ic_gift, "Send Gifts")
                    PcAction(R.drawable.uc_ic_magic, "Magic Card")
                    PcAction(R.drawable.uc_ic_addfriend, "Add Friend")
                }
                Spacer(Modifier.height(18.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x33FFFFFF))
                        .clickable { onDismiss() }.padding(horizontal = 26.dp, vertical = 9.dp)
                ) { Text("Close", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black) }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun PcAction(icon: Int, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(90.dp)) {
        Image(painterResource(icon), label, Modifier.height(52.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
