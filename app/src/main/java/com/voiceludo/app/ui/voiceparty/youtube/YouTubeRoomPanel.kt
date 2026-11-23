package com.voiceludo.app.ui.voiceparty.youtube

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerListener
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.net.YouTubeLink

// ============================================================================
// Room ke andar YouTube co-watch panel.
//  canControl = owner || admin || mic seat par baitha user.
//  Jo user control nahi kar sakta wo bhi video dekh sakta hai (room ke sath sync), bas buttons disabled.
//
// Integration: PartyScreens.kt mein
//   YouTubeRoomPanel(roomId = st.roomId,
//                    canControl = st.isOwner || st.isAdmin || st.mySeat >= 0,
//                    modifier = ..., onClose = { showYt = false })
// ============================================================================
@Composable
fun YouTubeRoomPanel(
    roomId: String,
    canControl: Boolean,
    modifier: Modifier = Modifier,
    onClose: () -> Unit
) {
    val ctx = LocalContext.current
    val controller = remember { YouTubeSyncController(ctx) }
    var input by remember { mutableStateOf("") }

    // Room se jodna + server ke yt_* events sunna. Panel band hone par listener hata do.
    DisposableEffect(roomId) {
        controller.setRoom(roomId)
        controller.send = { type, vid, pos, autoplay ->
            BackendClient.sendYt(type, roomId, vid, pos, autoplay)
        }
        val listener: ServerListener = { msg ->
            when (msg) {
                is ServerMessage.YouTube -> controller.onRemote(msg.ev, BackendClient.playerId)
                is ServerMessage.Err -> controller.onServerError(msg.message)
                else -> Unit
            }
        }
        BackendClient.addListener(listener)
        onDispose {
            BackendClient.removeListener(listener)
            controller.setRoom(null)
        }
    }

    // WebView ka lifecycle: composition chhodte waqt destroy
    DisposableEffect(Unit) {
        onDispose { controller.destroy() }
    }

    val hasVideo = controller.videoId != null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF121212))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "YouTube Sync",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onClose) { Text("Band karein", color = Color.White) }
        }

        // Link / ID input (local). Load dabane par hi room mein broadcast hota hai.
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                enabled = canControl,
                singleLine = true,
                placeholder = { Text("YouTube link ya video ID") },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Button(
                enabled = canControl && input.isNotBlank(),
                onClick = {
                    val id = YouTubeLink.extractVideoId(input)
                    if (id == null) {
                        controller.note("Ye valid YouTube link nahi hai")
                    } else {
                        controller.localLoad(id)
                        input = ""
                    }
                }
            ) { Text("Load") }
        }

        // Player (controls=0 — YouTube ka apna UI nahi, navigation band)
        AndroidView(
            factory = { controller.webView },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black)
        )

        Text(
            text = "${fmt(controller.currentTime)} / ${fmt(controller.duration)}",
            color = Color.White.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        // Controls: sirf control walon ke liye enabled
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
                text = "Video aur playback sirf room ke owner, admin ya mic seat wale control kar sakte hain. Aap room ke sath sync ho rahe hain.",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 13.sp
            )
        }
        if (controller.statusText.isNotEmpty()) {
            Text(controller.statusText, color = Color(0xFFFFD54F), fontSize = 13.sp)
        }
    }
}

private fun fmt(sec: Double): String {
    val t = sec.toLong().coerceAtLeast(0L)
    return "%d:%02d".format(t / 60, t % 60)
}
