package com.voiceludo.app.ui.voiceparty

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.repeatCount
import com.voiceludo.app.audio.SoundManager
import kotlinx.coroutines.delay

// ============================================================================
// Mic emoji (animated GIF) — mic button ke sath wala emoji button.
// Sheet mein 4-4 ki line, mic par baithe user ke tap par us ki mic-seat (DP) ke upar
// GIF 2 baar chalti hai, phir gayab. GIF/thumbnail assets/emoji/ mein hain (app ke andar).
// ============================================================================

data class EmojiItem(val id: String, val label: String, val durMs: Int)

// Room mein aaya emoji: seat index par chalta hai (nonce har naye emoji par badalta hai).
data class PartyEmojiEvent(val nonce: Long, val emojiId: String)

val EMOJI_LIST: List<EmojiItem> = listOf(
    EmojiItem("blowkiss", "Blowkiss", 1200),
    EmojiItem("kiss_left", "Kiss (Left)", 1960),
    EmojiItem("shocked", "Shocked", 1920),
    EmojiItem("cry", "Cry", 1920),
    EmojiItem("like", "Like", 1880),
    EmojiItem("grin", "Grin", 1880),
    EmojiItem("lol", "Lol", 1880),
    EmojiItem("sleep", "Sleep", 1920),
    EmojiItem("clap", "Clap", 2040),
    EmojiItem("gift_me", "Gift Me", 2080),
    EmojiItem("thinking", "Thinking", 2000),
    EmojiItem("dizzy", "Dizzy", 2040),
    EmojiItem("chuckle", "Chuckle", 1360),
    EmojiItem("wink", "Wink", 1000),
    EmojiItem("celebrate", "Celebrate", 2400),
    EmojiItem("hug", "Hug", 2280),
    EmojiItem("nervous", "Nervous", 3360),
    EmojiItem("snore", "Snore", 2960),
    EmojiItem("electric_shock", "Electric Shock", 2360),
    EmojiItem("disco", "Disco", 3080),
    EmojiItem("punch_right", "Punch (Right)", 1680),
    EmojiItem("punch_left", "Punch (Left)", 1520),
    EmojiItem("whistle", "Whistle", 2160),
    EmojiItem("good_job", "Good Job", 2120),
    EmojiItem("smirk", "Smirk", 1120),
    EmojiItem("panic", "Panic", 1360),
    EmojiItem("tongue_out", "Tongue Out", 1840),
    EmojiItem("wow_stars_face", "Wow", 2080),
    EmojiItem("aha", "Aha", 1960),
    EmojiItem("close_mouth", "Close Mouth", 2240),
    EmojiItem("excellent", "Excellent", 2000),
    EmojiItem("raise_hand", "Raise hand", 2000),
    EmojiItem("pleading", "Pleading", 2440),
    EmojiItem("angry", "Angry", 1960),
    EmojiItem("salute", "Salute", 1600),
    EmojiItem("eye_rolling", "Eye-rolling", 1440),
    EmojiItem("wow_text_face", "WOW", 1560),
    EmojiItem("angry_fist", "Angry Fist", 1160),
    EmojiItem("cold_face", "Cold Face", 3040),
    EmojiItem("i_m_fine", "I'm Fine", 3040),
    EmojiItem("cool_beats", "Cool Beats", 1040),
    EmojiItem("adoring_gaze", "Adoring Gaze", 1080),
    EmojiItem("feeling_great", "Feeling Great", 1080),
    EmojiItem("party_popper", "Party Popper", 1560),
    EmojiItem("flowering", "Flowering", 1480),
    EmojiItem("you_rock", "You Rock", 1520),
    EmojiItem("you_smart", "You Smart", 1600),
    EmojiItem("take_a_photo", "Take a Photo", 1960),
    EmojiItem("simper", "Simper", 3120),
    EmojiItem("laughing_facepalm", "Laughing Facepalm", 2000),
    EmojiItem("yes", "Yes", 2080),
    EmojiItem("no", "No", 1600),
    EmojiItem("wow_burst", "Wow", 1640),
    EmojiItem("haha", "Haha", 1600),
    EmojiItem("heart", "Heart", 2480),
    EmojiItem("broken_heart", "Broken Heart", 1360),
)

private val EMOJI_BY_ID: Map<String, EmojiItem> = EMOJI_LIST.associateBy { it.id }

private const val EMOJI_PLAYS = 2   // GIF kitni baar chale

@Composable
fun EmojiSheet(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    BackHandler { onDismiss() }
    Box(Modifier.fillMaxSize()) {
        // Andhera parda — bahar tap karne par band
        Box(
            Modifier.fillMaxSize().background(Color(0x99000000))
                .pointerInput(Unit) { detectTapGestures { onDismiss() } }
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.42f)
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(Color(0xFF0E1A26))
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            Box(
                Modifier.padding(top = 14.dp, bottom = 6.dp).align(Alignment.CenterHorizontally)
                    .width(88.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White)
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(EMOJI_LIST, key = { it.id }) { e ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                SoundManager.playClick()
                                onPick(e.id)
                            }
                            .padding(vertical = 4.dp)
                    ) {
                        AsyncImage(
                            model = "file:///android_asset/emoji/thumb/${e.id}.webp",
                            contentDescription = e.label,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(58.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            e.label, color = Color(0xFFD7DEE6), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center, maxLines = 2, lineHeight = 15.sp
                        )
                    }
                }
            }
            // Neeche category bar (abhi ek hi category: smiley)
            Box(Modifier.fillMaxWidth().background(Color(0xFF13202E)).navigationBarsPadding()) {
                Box(
                    Modifier.width(64.dp).height(52.dp).background(Color(0xFF1B2A3A)),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = "file:///android_asset/emoji/thumb/grin.webp",
                        contentDescription = "Emoji", modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
    }
}

// Mic seat ki DP ke upar emoji GIF: 2 baar chalti hai, phir onDone() (seat se hata do).
// Seat DP (52dp) se thoda bada (SEAT_EMOJI_SIZE = 66dp) — DP ke UPAR draw hota hai aur use dhak leta hai.
// DP ab gayab NAHI hoti (pehle emoji chalte waqt MicSeat DP hata deta tha); bas sticker ke peeche chhupi rehti hai.
// Seat ke center par hi rehta hai (Box center alignment).
val SEAT_EMOJI_SIZE = 66.dp

// Har emoji GIF ka asal chehra / cheez alag size ki hai (kisi mein haath, sitare, khali jagah) — mic par koi bada koi chhota
// dikhta tha. Ye zarb har GIF ko naap kar nikali hai (sab frames mein asal cheez ka median size, chhote sitare / confetti
// nikaal kar) taake mic par sab barabar dikhein. Jo yahan nahi = 1.0.
private val EMOJI_SEAT_SCALE: Map<String, Float> = mapOf(
    "angry" to 0.91f, "blowkiss" to 0.98f, "broken_heart" to 1.06f, "celebrate" to 0.96f, "close_mouth" to 0.98f, "cold_face" to 1.06f, "cool_beats" to 1.02f, "cry" to 1.05f, "disco" to 0.88f, "dizzy" to 0.92f, "electric_shock" to 1.06f, "eye_rolling" to 0.91f, "feeling_great" to 1.09f, "flowering" to 0.98f, "gift_me" to 0.98f, "grin" to 0.91f, "heart" to 1.02f, "hug" to 0.96f, "like" to 1.04f, "lol" to 1.05f, "nervous" to 0.94f, "no" to 1.02f, "panic" to 1.06f, "party_popper" to 1.2f, "pleading" to 0.91f, "raise_hand" to 1.2f, "salute" to 1.02f, "shocked" to 0.94f, "simper" to 1.02f, "sleep" to 1.03f, "take_a_photo" to 1.03f, "thinking" to 0.98f, "tongue_out" to 0.98f, "whistle" to 1.05f, "wink" to 0.97f, "wow_burst" to 1.04f, "wow_stars_face" to 1.02f, "wow_text_face" to 1.05f, "yes" to 1.06f
)
@Composable
fun SeatEmojiOverlay(event: PartyEmojiEvent, onDone: () -> Unit) {
    val item = EMOJI_BY_ID[event.emojiId]
    val ctx = LocalContext.current
    LaunchedEffect(event.nonce) {
        // GIF ki apni lambai x 2 + thoda margin — chahe GIF kitni bhi der mein load ho, ye hamesha hat jati hai
        delay((item?.durMs ?: 0) * EMOJI_PLAYS.toLong() + 250L)
        onDone()
    }
    if (item == null) return
    val req = remember(event.nonce) {
        ImageRequest.Builder(ctx)
            .data("file:///android_asset/emoji/${item.id}.gif")
            .repeatCount(EMOJI_PLAYS - 1)   // pehli baar ke baad 1 baar aur = kul 2 baar
            .build()
    }
    AsyncImage(
        model = req, contentDescription = item.label, contentScale = ContentScale.Fit,
        modifier = Modifier.requiredSize(SEAT_EMOJI_SIZE).graphicsLayer {
            val k = EMOJI_SEAT_SCALE[item.id] ?: 1f
            scaleX = k; scaleY = k
        }
    )
}
