package com.voiceludo.app.ui.voiceparty.youtube

import android.content.Context
import android.content.pm.ApplicationInfo
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerListener
import com.voiceludo.app.net.ServerMessage

// ============================================================================
// Room-level YouTube host.
//  - Controller (player WebView + sync) room ke saath jeeta hai, panel ke saath nahi.
//    Isliye panel band karne par bhi video chalta rehta hai aur 10 mic ke neeche dikhta hai.
//  - Controller tabhi banta hai jab pehli baar zaroorat ho (panel khula ya server se yt_* aaya).
//    Jis room mein YouTube use nahi hota wahan koi WebView nahi banta.
//  - Player WebView ka sirf EK parent hai: YouTubeInlinePlayer. Panel mein player nahi hai.
//
// Integration (PartyScreens.kt):
//   val ytHost = rememberYouTubeRoomHost(st?.roomId)
//   ... mic seats ke neeche:  YouTubeInlinePlayer(ytHost)
//   ... panel:  YouTubeRoomPanel(controller = ytHost.ensure(), ...)
// ============================================================================
class YouTubeRoomHost(private val ctx: Context) {
    var controller by mutableStateOf<YouTubeSyncController?>(null); private set
    private var roomId: String? = null

    fun setRoom(id: String?) {
        roomId = id
        controller?.setRoom(id)
    }

    fun ensure(): YouTubeSyncController {
        controller?.let { return it }
        val c = YouTubeSyncController(ctx)
        c.setRoom(roomId)
        c.send = { type, vid, pos, autoplay ->
            roomId?.let { BackendClient.sendYt(type, it, vid, pos, autoplay) }
        }
        controller = c
        return c
    }

    fun destroy() {
        controller?.setRoom(null)
        controller?.destroy()
        controller = null
    }
}

@Composable
fun rememberYouTubeRoomHost(roomId: String?): YouTubeRoomHost {
    val ctx = LocalContext.current
    val host = remember { YouTubeRoomHost(ctx) }

    DisposableEffect(roomId) {
        host.setRoom(roomId)
        val listener: ServerListener = { msg ->
            when (msg) {
                is ServerMessage.YouTube -> {
                    if (roomId != null && msg.ev.roomId == roomId) {
                        host.ensure().onRemote(msg.ev, BackendClient.gameId)
                    }
                }
                is ServerMessage.Err -> {
                    host.controller?.onServerError(msg.message)
                }
                else -> Unit
            }
        }
        BackendClient.addListener(listener)
        onDispose { BackendClient.removeListener(listener) }
    }

    // Room screen chhodte waqt player WebView band
    DisposableEffect(Unit) { onDispose { host.destroy() } }

    return host
}

// Video screen: 10 mic ke neeche. Video na ho to WebView 1dp mein attach rehta hai
// (detached WebView mein load/play bharosemand nahi), dikhta kuch nahi.
@Composable
fun YouTubeInlinePlayer(host: YouTubeRoomHost, modifier: Modifier = Modifier) {
    val c = host.controller ?: return
    val hasVideo = c.videoId != null
    val ctx = LocalContext.current
    val isDebug = (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    Box(
        modifier = modifier
            .then(
                if (hasVideo) Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)
                else Modifier.size(1.dp)
            )
    ) {
        // NOTE: yahan clip(RoundedCornerShape) jaan-boojh kar nahi hai. WebView ke upar rounded clip
        // hardware video ko kaala kar sakta hai.
        AndroidView(
            factory = { c.webView },
            // Dikhne wali video ke waqt WebView ko pakka "visible + resumed" rakho (detached/paused WebView mein tasveer nahi banti)
            update = { v ->
                if (hasVideo) {
                    v.visibility = View.VISIBLE
                    v.onResume()
                }
            },
            modifier = if (hasVideo) {
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)
            } else {
                Modifier.size(1.dp)
            }
        )
        if (hasVideo && isDebug && c.debugText.isNotEmpty()) {
            Text(
                text = c.debugText,
                color = Color(0xFF80DEEA),
                fontSize = 10.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .background(Color(0x88000000))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
        if (hasVideo && c.statusText.isNotEmpty()) {
            Text(
                text = c.statusText,
                color = Color(0xFFFFD54F),
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .background(Color(0xAA000000))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}
