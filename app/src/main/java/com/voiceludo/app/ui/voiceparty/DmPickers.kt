package com.voiceludo.app.ui.voiceparty

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.voiceludo.app.R
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient

// ============================================================================
// DM ke do picker:
//  1) Sticker button  -> DmStickerSheet: 2 alag tab — "GIF" (10 animated, assets/dmstk/gif) aur
//     "Faces" (105 PNG, assets/dmstk/face). Free hain; chat mein text token ("[[VPSTK|gif|img3]]") ban kar jate hain
//     (RoomCard jaisa), isliye backend badalne ki zaroorat nahi.
//  2) Gift button     -> DmGiftSheet: sirf chhote gifts (diamond, DM_GIFT_MIN..DM_GIFT_MAX), baqi koi nahi.
// ============================================================================

object DmSticker {
    private const val P = "[[VPSTK|"
    // assets/dmstk/face mein jo face PNG maujood hain (faceN.png)
    val FACE_IDS: List<Int> = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38, 39, 40, 41, 42, 43, 44, 45, 47, 48, 49, 50, 51, 52, 53, 54, 56, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 67, 69, 70, 71, 73, 74, 75, 76, 77, 78, 79, 80, 81, 82, 83, 84, 85, 86, 87, 88, 89, 90, 91, 92, 93, 94, 95, 96, 97, 98, 99, 100, 101, 102, 103, 104, 105, 106, 107, 108, 109)
    const val GIF_COUNT = 10

    data class Ref(val kind: String, val name: String) {
        val url: String get() = "file:///android_asset/dmstk/$kind/$name." + (if (kind == "gif") "gif" else "png")
    }

    fun encode(kind: String, name: String) = "$P$kind|$name]]"

    fun parse(text: String): Ref? {
        val t = text.trim()
        if (!t.startsWith(P) || !t.endsWith("]]")) return null
        val parts = t.removePrefix(P).removeSuffix("]]").split("|")
        if (parts.size != 2) return null
        val kind = parts[0]; val name = parts[1]
        // path injection se bachne ke liye sirf apni naming
        val ok = (kind == "gif" && Regex("^img\\d{1,2}$").matches(name)) || (kind == "face" && Regex("^face\\d{1,3}$").matches(name))
        return if (ok) Ref(kind, name) else null
    }

    // Chat list / notification mein token nahi, "[Sticker]" dikhao.
    // keepFaces = true: text ke andar wali faces token hi rehti hain (jahan FaceInlineText unhe PNG bana kar dikhata hai),
    // warna plain jagah (toast / list) "[Emoji]".
    fun preview(text: String, keepFaces: Boolean = false): String {
        val one = parse(text)
        return when {
            one?.kind == "gif" -> "[Sticker]"
            one != null -> if (keepFaces) text.trim() else "[Emoji]"
            DmGift.parse(text) != null -> "[Gift]"
            DmVoice.parse(text) != null -> "[Voice]"
            keepFaces -> text
            else -> facesToPlain(text)
        }
    }
}

// DM gift token "[[VPGIFT|s005]]" — sirf server (dm_gift, paisa katne ke baad) bana sakta hai; dm_send se bhejna server rokta hai.
object DmGift {
    private const val P = "[[VPGIFT|"
    fun parse(text: String): String? {
        val t = text.trim()
        if (!t.startsWith(P) || !t.endsWith("]]")) return null
        val id = t.removePrefix(P).removeSuffix("]]")
        return if (Regex("^s\\d{3}$").matches(id)) id else null
    }
    fun name(id: String): String = giftPrices[id]?.name?.ifBlank { null } ?: GIFT_CATALOG.firstOrNull { it.id == id }?.name ?: id
}

private val SheetBg = Color(0xFF0F2F25)
private val SheetBar = Color(0xFF14402F)
private val SheetTabOn = Color(0xFF1F8A5F)

@Composable
fun DmStickerSheet(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    BackHandler { onDismiss() }
    var tab by remember { mutableStateOf(0) } // 0 GIF, 1 Faces
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color(0x99000000)).pointerInput(Unit) { detectTapGestures { onDismiss() } })
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.46f)
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(SheetBg)
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            // Tabs (alag-alag)
            Row(Modifier.fillMaxWidth().background(SheetBar).padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("GIF", "Faces").forEachIndexed { i, label ->
                    Box(
                        Modifier.clip(RoundedCornerShape(18.dp)).background(if (tab == i) SheetTabOn else Color(0x22FFFFFF))
                            .clickable { SoundManager.playClick(); tab = i }.padding(horizontal = 20.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black) }
                }
            }
            if (tab == 0) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4), modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items((1..DmSticker.GIF_COUNT).toList(), key = { "g$it" }) { n ->
                        AsyncImage(
                            model = DmSticker.Ref("gif", "img$n").url, contentDescription = "GIF $n", contentScale = ContentScale.Fit,
                            modifier = Modifier.height(72.dp).fillMaxWidth()
                                .clickable { SoundManager.playClick(); onPick(DmSticker.encode("gif", "img$n")) }
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(6), modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(DmSticker.FACE_IDS, key = { "f$it" }) { n ->
                        AsyncImage(
                            model = DmSticker.Ref("face", "face$n").url, contentDescription = "Face $n", contentScale = ContentScale.Fit,
                            modifier = Modifier.height(48.dp).fillMaxWidth()
                                .clickable { SoundManager.playClick(); onPick(DmSticker.encode("face", "face$n")) }
                        )
                    }
                }
            }
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

// ---------------------------------------------------------------- gifts (sirf chhote)

const val DM_GIFT_MIN = 9L      // diamond
const val DM_GIFT_MAX = 500L    // diamond (isse zyada DM mein nahi dikhte)
private val DM_REMOVED_GIFTS = setOf("s077", "s079", "s104", "s107", "s116", "s118", "s140", "s142")

private data class DmGiftRow(val id: String, val name: String, val price: Long)

// Server ki asli price (giftPrices) ho to wahi; coins wale gifts nahi.
private fun dmSmallGifts(): List<DmGiftRow> =
    GIFT_CATALOG
        .filter { it.id !in DM_REMOVED_GIFTS && (giftPrices.isEmpty() || giftPrices.containsKey(it.id)) }
        .map { g ->
            val sg = giftPrices[g.id]
            Triple(g, sg?.coins ?: g.coins, sg?.price ?: g.price) to (sg?.name?.ifBlank { null } ?: g.name)
        }
        .filter { (t, _) -> !t.second && t.third in DM_GIFT_MIN..DM_GIFT_MAX }
        .map { (t, name) -> DmGiftRow(t.first.id, name, t.third) }
        .sortedBy { it.price }

@Composable
fun DmGiftSheet(peerName: String, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    BackHandler { onDismiss() }
    val context = LocalContext.current
    LaunchedEffect(Unit) { BackendClient.partyGifts() } // server se asli prices
    val gifts = dmSmallGifts()
    var sel by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color(0x99000000)).pointerInput(Unit) { detectTapGestures { onDismiss() } })
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.46f)
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(SheetBg)
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            Text(
                "Gift", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.fillMaxWidth().background(SheetBar).padding(horizontal = 16.dp, vertical = 12.dp)
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(4), modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(gifts, key = { it.id }) { g ->
                    val on = sel == g.id
                    Column(
                        Modifier.clip(RoundedCornerShape(12.dp))
                            .background(if (on) Color(0x3329D08C) else Color.Transparent)
                            .border(if (on) 2.dp else 0.dp, if (on) Color(0xFF29D08C) else Color.Transparent, RoundedCornerShape(12.dp))
                            .clickable { SoundManager.playClick(); sel = g.id }.padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AsyncImage(model = stickerUrl(g.id), contentDescription = g.name, contentScale = ContentScale.Fit, modifier = Modifier.size(54.dp))
                        Text(g.name, color = Color(0xFFE3F5EC), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(painterResource(R.drawable.pf_diamond), null, Modifier.size(12.dp), contentScale = ContentScale.Fit)
                            Spacer(Modifier.width(3.dp))
                            Text(g.price.toString(), color = Color(0xFF3FC3FF), fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().background(SheetBar).navigationBarsPadding().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("To: " + peerName, color = Color(0xFFBFF3E1), fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(
                    Modifier.clip(RoundedCornerShape(18.dp)).background(if (sel.isEmpty()) Color(0x44FFFFFF) else Color(0xFFFFC21A))
                        .clickable(enabled = sel.isNotEmpty()) {
                            SoundManager.playClick()
                            onSend(sel) // diamond server katta hai (dm_gift); kam hon to server "Not enough diamonds" bhejta hai
                        }.padding(horizontal = 26.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) { Text("Send", color = Color(0xFF5A3A00), fontSize = 15.sp, fontWeight = FontWeight.Black) }
            }
        }
    }
}
