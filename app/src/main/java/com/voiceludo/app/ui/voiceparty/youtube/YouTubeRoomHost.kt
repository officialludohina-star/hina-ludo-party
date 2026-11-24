package com.voiceludo.app.ui.voiceparty.youtube

import android.content.Context
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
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
//
//  - Video poori chaudai (edge to edge) leti hai: left/right koi khali jagah nahi.
//  - Debug text (state=1 frame=... vp=...) ab kabhi nahi dikhta.
//  - Video par tap -> neeche/beech mein controls (sirf owner/admin ko): Prev (na ho to shuru se), -10s, Play/Pause, +10s, Next + seek bar.
//    Close (X) sirf OWNER ko dikhta hai; dabane par video sab ke liye band.
//    Baaki users ke liye koi button nahi; unke tap WebView tak jaate hi nahi (warna YouTube apne aap pause kar deta).
//  - Next: owner ki chalayi hui list mein aage ho to wahi, warna YouTube chunne wala panel khulta hai (onPickVideo).
@Composable
fun YouTubeInlinePlayer(
    host: YouTubeRoomHost,
    modifier: Modifier = Modifier,
    canControl: Boolean = false,
    isOwner: Boolean = false,
    onPickVideo: () -> Unit = {}
) {
    val c = host.controller ?: return
    val hasVideo = c.videoId != null

    var showControls by remember { mutableStateOf(false) }
    var touchTick by remember { mutableStateOf(0) }       // har action par badhta hai -> auto-hide timer dobara shuru
    var dragging by remember { mutableStateOf(false) }

    // Video band ho jaye ya control ki ijazat chali jaye to overlay hata do
    LaunchedEffect(hasVideo, canControl) { if (!hasVideo || !canControl) showControls = false }
    // 4 sec baad controls khud chhup jate hain (seek bar kheenchte waqt nahi)
    LaunchedEffect(showControls, touchTick, dragging) {
        if (showControls && !dragging) {
            kotlinx.coroutines.delay(4000)
            showControls = false
        }
    }

    Box(
        modifier = modifier
            .then(
                if (hasVideo) Modifier.fillMaxWidth().padding(vertical = 4.dp)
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

        if (hasVideo) {
            // Tap pakadne wali parat: WebView tak tap nahi jata. Owner/admin ke liye tap = controls dikhao/chhupao.
            Box(
                Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (canControl) {
                            showControls = !showControls
                            touchTick++
                        }
                    }
            )

            if (c.statusText.isNotEmpty()) {
                Text(
                    text = c.statusText,
                    color = Color(0xFFFFD54F),
                    fontSize = 12.sp,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = if (showControls) 52.dp else 0.dp)
                        .background(Color(0xAA000000))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            if (canControl && showControls) {
                YtControlsOverlay(
                    c = c,
                    isOwner = isOwner,
                    onTouch = { touchTick++ },
                    onDragging = { dragging = it },
                    onPickVideo = onPickVideo,
                    onClosed = { showControls = false },
                    modifier = Modifier.matchParentSize()
                )
            }
        }
    }
}

@Composable
private fun YtControlsOverlay(
    c: YouTubeSyncController,
    isOwner: Boolean,
    onTouch: () -> Unit,
    onDragging: (Boolean) -> Unit,
    onPickVideo: () -> Unit,
    onClosed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val noRipple = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .background(Color(0x88000000))
            // Parat par tap = controls band (andar ke buttons apna tap khud sambhalte hain)
            .clickable(interactionSource = noRipple, indication = null) { onClosed() }
    ) {
        // Close (X): sirf owner. Sab ke liye video band.
        if (isOwner) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0x99000000))
                    .clickable { c.localClose(); onClosed() },
                contentAlignment = Alignment.Center
            ) { YtGlyph(YtGlyphKind.Close, 16.dp, Color.White) }
        }

        // Beech ki line: Prev, -10s, Play/Pause, +10s, Next
        Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            YtBtn(onClick = {
                onTouch()
                if (!c.localPrev()) c.localSeek(0.0)   // pichli video na ho to isi video ko shuru se
            }) { YtGlyph(YtGlyphKind.Prev, 22.dp, Color.White) }

            YtBtn(onClick = { onTouch(); c.localSeek(c.currentTime - 10.0) }) {
                Text("-10", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            YtBtn(big = true, onClick = { onTouch(); c.localPlayPause(!c.playing) }) {
                YtGlyph(if (c.playing) YtGlyphKind.Pause else YtGlyphKind.Play, 28.dp, Color.White)
            }

            YtBtn(onClick = { onTouch(); c.localSeek(c.currentTime + 10.0) }) {
                Text("+10", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            YtBtn(onClick = {
                onTouch()
                if (!c.localNext()) onPickVideo()   // agli na ho to YouTube chunne wala panel
            }) { YtGlyph(YtGlyphKind.Next, 22.dp, Color.White) }
        }

        // Neeche: seek bar + time
        var dragPos by remember { mutableStateOf<Float?>(null) }
        val dur = c.duration.toFloat().coerceAtLeast(1f)
        val shown = (dragPos ?: c.currentTime.toFloat()).coerceIn(0f, dur)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(fmtTime(shown.toDouble()), color = Color.White, fontSize = 11.sp)
            Slider(
                value = shown,
                onValueChange = { dragPos = it; onDragging(true); onTouch() },
                onValueChangeFinished = {
                    dragPos?.let { c.localSeek(it.toDouble()) }
                    dragPos = null
                    onDragging(false)
                    onTouch()
                },
                valueRange = 0f..dur,
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFFFF3B30),
                    activeTrackColor = Color(0xFFFF3B30),
                    inactiveTrackColor = Color(0x55FFFFFF)
                ),
                modifier = Modifier.weight(1f).padding(horizontal = 6.dp).height(28.dp)
            )
            Text(fmtTime(c.duration), color = Color.White, fontSize = 11.sp)
        }
    }
}

@Composable
private fun YtBtn(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    big: Boolean = false,
    content: @Composable () -> Unit
) {
    val sz = if (big) 54.dp else 40.dp
    Box(
        modifier = modifier
            .size(sz)
            .clip(CircleShape)
            .background(if (big) Color(0xCCFF3B30) else Color(0x66000000))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

private enum class YtGlyphKind { Play, Pause, Next, Prev, Close }

// Chhote icons Canvas se (material-icons library ki zaroorat nahi)
@Composable
private fun YtGlyph(kind: YtGlyphKind, size: Dp, tint: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        when (kind) {
            YtGlyphKind.Play -> drawPath(
                Path().apply { moveTo(w * 0.22f, h * 0.12f); lineTo(w * 0.92f, h * 0.5f); lineTo(w * 0.22f, h * 0.88f); close() },
                tint
            )
            YtGlyphKind.Pause -> {
                val bw = w * 0.26f
                drawRect(tint, Offset(w * 0.16f, h * 0.12f), Size(bw, h * 0.76f))
                drawRect(tint, Offset(w * 0.58f, h * 0.12f), Size(bw, h * 0.76f))
            }
            YtGlyphKind.Next -> {
                drawPath(
                    Path().apply { moveTo(w * 0.08f, h * 0.14f); lineTo(w * 0.72f, h * 0.5f); lineTo(w * 0.08f, h * 0.86f); close() },
                    tint
                )
                drawRect(tint, Offset(w * 0.78f, h * 0.14f), Size(w * 0.14f, h * 0.72f))
            }
            YtGlyphKind.Prev -> {
                drawPath(
                    Path().apply { moveTo(w * 0.92f, h * 0.14f); lineTo(w * 0.28f, h * 0.5f); lineTo(w * 0.92f, h * 0.86f); close() },
                    tint
                )
                drawRect(tint, Offset(w * 0.08f, h * 0.14f), Size(w * 0.14f, h * 0.72f))
            }
            YtGlyphKind.Close -> {
                val sw = w * 0.14f
                drawLine(tint, Offset(w * 0.12f, h * 0.12f), Offset(w * 0.88f, h * 0.88f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.88f, h * 0.12f), Offset(w * 0.12f, h * 0.88f), sw, StrokeCap.Round)
            }
        }
    }
}

private fun fmtTime(sec: Double): String {
    val t = sec.toLong().coerceAtLeast(0L)
    return "%d:%02d".format(t / 60, t % 60)
}
