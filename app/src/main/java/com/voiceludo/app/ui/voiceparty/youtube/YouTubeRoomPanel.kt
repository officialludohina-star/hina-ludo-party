package com.voiceludo.app.ui.voiceparty.youtube

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
// Room ka YouTube panel. Upar "Back" button + controls (time, -10s, play/pause, +10s),
// neeche YouTube browse (search + tap).
//  - Video yahan panel mein NAHI dikhti (pehle upar ki jagah kaali rehti thi). Video room ki
//    screen par 10 mic ke neeche sab users ko dikhti hai (YouTubeInlinePlayer).
//  - Video chunne ke baad panel khula rehta hai (control karne ke liye). "Back" dabao ya phone ka
//    back dabao -> panel band, video 10 mic ke neeche chalti dikhegi.
//  - canControl = owner || admin (ek room = ek YouTube; baaki sab sirf dekhte hain). Baaki ke liye browse/controls nahi dikhte.
// ============================================================================
@Composable
fun YouTubeRoomPanel(
    controller: YouTubeSyncController,
    canControl: Boolean,
    modifier: Modifier = Modifier,
    onClose: () -> Unit
) {
    val ctx = LocalContext.current
    val canCtl by rememberUpdatedState(canControl)
    val onCloseNow by rememberUpdatedState(onClose)

    // Phone ka back button bhi seedha room par le jata hai (video 10 mic ke neeche)
    BackHandler { onCloseNow() }

    // Browse mein video tap hua: control walon ke liye room mein load (panel khula rehta hai,
    // user Back dabakar video dekhta hai), baaki ko sirf message
    // Browse (YouTube search) sirf owner/admin ke liye; baaki ke liye WebView banta hi nahi.
    val browser = remember(canControl) {
        if (!canControl) null else createYouTubeBrowseWebView(ctx) { id ->
            if (canCtl) {
                controller.localLoad(id)
            } else {
                controller.note("Only the room owner and admins can choose the video")
            }
        }
    }

    // Panel band hone par sirf browse WebView band. Player controller room ke paas hai, wo chalta rehta hai.
    DisposableEffect(browser) {
        onDispose {
            browser?.stopLoading()
            browser?.destroy()
        }
    }

    val hasVideo = controller.videoId != null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF121212))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header: Back button (video load ho gayi to hara)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (hasVideo) Color(0xFF2E7D32) else Color(0xFF424242),
                    contentColor = Color.White
                )
            ) { Text("\u2190 Back", fontWeight = FontWeight.Bold) }
            Text(
                text = "YouTube",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }

        if (hasVideo) {
            Text(
                text = "Video load ho gayi. Back dabao: video 10 mic ke neeche sab ko dikhegi.",
                color = Color(0xFF81C784),
                fontSize = 13.sp
            )
        }

        Text(
            text = "${fmt(controller.currentTime)} / ${fmt(controller.duration)}",
            color = Color.White.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                enabled = canControl && hasVideo,
                onClick = { controller.localSeek(controller.currentTime - 10.0) }
            ) { Text("-10s") }

            Button(
                enabled = canControl && hasVideo,
                onClick = { controller.localPlayPause(!controller.playing) }
            ) { Text(if (controller.playing) "Pause" else "Play") }

            TextButton(
                enabled = canControl && hasVideo,
                onClick = { controller.localSeek(controller.currentTime + 10.0) }
            ) { Text("+10s") }
        }

        if (!canControl) {
            Text(
                text = "Only the room owner and admins can choose and control the video. You are watching in sync with the room.",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 13.sp
            )
        }
        if (controller.statusText.isNotEmpty()) {
            Text(controller.statusText, color = Color(0xFFFFD54F), fontSize = 13.sp)
        }

        if (browser != null) {
            Text(
                text = "Search for a video on YouTube below and tap it. It will play in sync for everyone in the room.",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 13.sp
            )

            // YouTube browse: search, channel, sab kuch. Bacha hua height ye le leta hai.
            AndroidView(
                factory = { browser },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }
}

private fun fmt(sec: Double): String {
    val t = sec.toLong().coerceAtLeast(0L)
    return "%d:%02d".format(t / 60, t % 60)
}
