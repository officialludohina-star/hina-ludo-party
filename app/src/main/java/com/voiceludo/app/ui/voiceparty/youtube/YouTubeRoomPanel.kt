package com.voiceludo.app.ui.voiceparty.youtube

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

// ============================================================================
// Room ka YouTube panel (NAYA saaf design):
//  - Upar: "<" Back + laal YouTube badge + "Watch together" + kaun chala raha hai.
//  - "Now playing" card: time, progress bar, -10s / Play-Pause (bada gol) / +10s, owner ke liye "Stop for everyone".
//  - Jo control nahi kar sakta: saaf card — "Sirf Owner aur Deputy Owner video chunte hain; aap room ke saath dekh rahe hain".
//  - Controller: 1-2-3 steps ki chhoti hint, phir neeche YouTube search (tap = sab ke liye chal jati hai).
//  - canControl = owner || deputy owner || Official (server can_yt). Aam admin nahi.
// ============================================================================
private val YtRed = Color(0xFFFF2D2D)
private val YtCard = Color(0xFF1E1E24)
private val YtLine = Color(0x22FFFFFF)

@Composable
fun YouTubeRoomPanel(
    controller: YouTubeSyncController,
    canControl: Boolean,
    modifier: Modifier = Modifier,
    isOwner: Boolean = false,
    onClose: () -> Unit
) {
    val ctx = LocalContext.current
    val canCtl by rememberUpdatedState(canControl)
    val onCloseNow by rememberUpdatedState(onClose)

    // Phone ka back button bhi seedha room par le jata hai (video mic ke neeche)
    BackHandler { onCloseNow() }

    // Browse (YouTube search) sirf owner/deputy ke liye. WebView controller ke paas rehta hai: panel band karke dobara
    // kholo to pehli search / results / page waise hi milte hain.
    val browser = remember(canControl, controller) {
        if (!canControl) null else controller.obtainBrowse { id ->
            if (canCtl) {
                controller.localLoad(id)
            } else {
                controller.note("Only the room owner and deputy owner can choose the video")
            }
        }
    }

    DisposableEffect(browser) {
        browser?.onResume()
        onDispose {
            browser?.onPause()
            (browser?.parent as? android.view.ViewGroup)?.removeView(browser)
        }
    }

    val hasVideo = controller.videoId != null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xFF17171C), Color(0xFF0E0E12))))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // ---- Header ----
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(Color(0x22FFFFFF)).clickable { onClose() },
                contentAlignment = Alignment.Center
            ) { Text("\u2039", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black) }
            Spacer(Modifier.width(10.dp))
            // Laal YouTube badge (play triangle)
            Box(
                Modifier.size(width = 34.dp, height = 24.dp).clip(RoundedCornerShape(7.dp)).background(YtRed),
                contentAlignment = Alignment.Center
            ) { Text("\u25B6", color = Color.White, fontSize = 12.sp) }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("YouTube", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                Text(
                    if (canControl) "You control the video for everyone" else "Watching together with the room",
                    color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp
                )
            }
            if (hasVideo) {
                Text(
                    "Back to room", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xFF2E7D32))
                        .clickable { onClose() }.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }

        // ---- Now playing card ----
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(YtCard)
                .border(1.dp, YtLine, RoundedCornerShape(16.dp)).padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (hasVideo && controller.playing) YtRed else Color(0xFF777777)))
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        !hasVideo -> "Nothing playing"
                        controller.playing -> "Now playing"
                        else -> "Paused"
                    },
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
                )
                if (hasVideo) Text(
                    "${fmt(controller.currentTime)} / ${fmt(controller.duration)}",
                    color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp
                )
            }
            if (hasVideo) {
                Spacer(Modifier.height(8.dp))
                // progress bar
                val frac = if (controller.duration > 0) (controller.currentTime / controller.duration).toFloat().coerceIn(0f, 1f) else 0f
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x33FFFFFF))) {
                    Box(Modifier.fillMaxWidth(frac).height(4.dp).background(YtRed))
                }
            }
            if (canControl && hasVideo) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    YtRoundBtn("-10s", 46) { controller.localSeek(controller.currentTime - 10.0) }
                    YtRoundBtn(if (controller.playing) "\u275A\u275A" else "\u25B6", 60, red = true) { controller.localPlayPause(!controller.playing) }
                    YtRoundBtn("+10s", 46) { controller.localSeek(controller.currentTime + 10.0) }
                }
                if (isOwner) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Stop video for everyone", color = Color(0xFFFF8A80), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().clickable { controller.localClose() }.padding(4.dp)
                    )
                }
            }
            if (!canControl) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Only the room Owner \uD83D\uDC51 and the Deputy Owner can choose and control videos. " +
                        "The video plays for everyone at the same time \u2014 you are watching in sync with the room.",
                    color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp
                )
            }
        }

        if (controller.statusText.isNotEmpty()) {
            Text(controller.statusText, color = Color(0xFFFFD54F), fontSize = 13.sp)
        }

        if (browser != null) {
            // Chhoti hint: kaise chalayein
            Text(
                "1. Search below   2. Tap a video   3. It plays for everyone in the room",
                color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            // YouTube browse: search, channel, sab kuch. Bacha hua height ye le leta hai.
            AndroidView(
                factory = {
                    (browser.parent as? android.view.ViewGroup)?.removeView(browser) // purane parent se alag, phir lagao
                    browser
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
            )
        }
    }
}

@Composable
private fun YtRoundBtn(label: String, sizeDp: Int, red: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(sizeDp.dp).clip(CircleShape)
            .background(if (red) YtRed else Color(0x26FFFFFF))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { Text(label, color = Color.White, fontSize = if (red) 20.sp else 13.sp, fontWeight = FontWeight.Black) }
}

private fun fmt(sec: Double): String {
    val t = sec.toLong().coerceAtLeast(0L)
    return "%d:%02d".format(t / 60, t % 60)
}
