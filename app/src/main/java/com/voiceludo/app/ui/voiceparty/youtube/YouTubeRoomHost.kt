package com.voiceludo.app.ui.voiceparty.youtube

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import java.lang.ref.WeakReference
import com.voiceludo.app.ui.voiceparty.PartyStore
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
class YouTubeRoomHost(appCtx: Context) {
    private val ctx: Context = appCtx.applicationContext
    var controller by mutableStateOf<YouTubeSyncController?>(null); private set
    private var roomId: String? = null
    private var destroyed = false
    private val main = Handler(Looper.getMainLooper())

    // Room screen band (Keep) hone par WebView isi Activity ki window mein (screen ke bahar) laga rehta hai.
    private var uiVisible = false
    private var parkActivity: WeakReference<Activity>? = null

    // Server ke yt_* events host KHUD sunta hai (room screen band / Keep hone par bhi), taake video sync mein rahe.
    private val listener: ServerListener = { msg ->
        when (msg) {
            is ServerMessage.YouTube -> {
                val rid = roomId
                if (!destroyed && rid != null && msg.ev.roomId == rid) {
                    ensure().onRemote(msg.ev, BackendClient.gameId)
                }
            }
            is ServerMessage.Err -> controller?.onServerError(msg.message)
            // Room Keep karke (ya chhod kar) doosre room mein gaye: host ko foran naya room batao, warna room screen khulne tak
            // purane room ki video chalti rehti hai aur naye room ka yt snapshot (room id alag) drop ho jata hai.
            is ServerMessage.PartyState -> if (!destroyed && msg.roomId != roomId) setRoom(msg.roomId)
            else -> Unit
        }
    }

    init { BackendClient.addListener(listener) }

    // Controller (player WebView) kis room ke liye bana tha. Room badalte hi purana player poora khatam (neeche dropController).
    private var controllerRoom: String? = null

    fun setRoom(id: String?) {
        if (id == roomId) return
        roomId = id
        // A room se B room (Keep karke / left karke / invite se): A ka player, uski awaz, history, state — kuch bhi B mein na jaye.
        // Sirf stopVideo() par bharosa nahi: purana WebView hi hata ke B ke liye naya player banta hai (video aaye tab).
        if (id != null && controller != null && controllerRoom != null && controllerRoom != id) dropController()
        if (controller != null && id != null && controllerRoom == null) controllerRoom = id
        controller?.setRoom(id)
    }

    private fun dropController() {
        val c = controller ?: return
        controller = null
        controllerRoom = null
        (c.webView.parent as? ViewGroup)?.removeView(c.webView)
        c.setRoom(null)   // video rok do + history saaf
        c.destroy()
    }

    fun ensure(): YouTubeSyncController {
        controller?.let { return it }
        val c = YouTubeSyncController(ctx)
        c.setRoom(roomId)
        controllerRoom = roomId
        c.send = { type, vid, pos, autoplay ->
            roomId?.let { BackendClient.sendYt(type, it, vid, pos, autoplay) }
        }
        controller = c
        // Room Keep mein ho (screen band) aur ab video aayi: WebView ko foran window mein lagao, warna player start nahi hota
        if (!uiVisible && parkActivity?.get() != null) attachParked(c.webView)
        return c
    }

    // Room screen dikh rahi hai: WebView ab YouTubeInlinePlayer (AndroidView) ka hai
    fun uiShown() {
        uiVisible = true
        parkActivity = null
    }

    // Room screen band hui lekin room Keep hai: WebView Activity ki window mein (screen ke bahar) laga do.
    // Detached WebView mein video/awaz band ho jati hai; window mein laga rahe to chalti rehti hai.
    fun park(activity: Activity?) {
        uiVisible = false
        parkActivity = if (activity != null) WeakReference(activity) else null
        val c = controller ?: return
        // AndroidView ke dispose ke BAAD lagao (pehle lagane par "already has a parent" ho sakta hai)
        main.post { if (!destroyed && !uiVisible && controller === c) attachParked(c.webView) }
    }

    private fun attachParked(wv: WebView) {
        val act = parkActivity?.get() ?: return
        val decor = act.window?.decorView as? ViewGroup ?: return
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.visibility = View.VISIBLE
        // Size kam az kam player jitni (480x270): chhoti WebView mein player start hi nahi hota. Screen ke bahar, kisi ko dikhta nahi.
        wv.translationX = -10000f
        decor.addView(wv, FrameLayout.LayoutParams(480, 270))
        wv.onResume()
    }

    // Room screen wapas aayi / video screen bani: WebView window se nikal kar AndroidView ko do
    fun takeWebView(c: YouTubeSyncController): WebView {
        val wv = c.webView
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.translationX = 0f
        c.resyncAfterReattach()   // window se nikal kar wapas lagane par kuch phones par video ruk jati hai: room ka state dobara lagao
        return wv
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        BackendClient.removeListener(listener)
        controller?.let { c ->
            (c.webView.parent as? ViewGroup)?.removeView(c.webView)
            c.setRoom(null)
            c.destroy()
        }
        controller = null
        controllerRoom = null
        parkActivity = null
    }
}

// Process-level: room Keep hone par room screen jaati hai lekin YouTube host zinda rehta hai.
// Destroy tab hota hai jab room sach mein chhoda jaye (PartyStore.reset / fullReset, Exit, bubble ka X, Activity destroy).
object YouTubeRoomHostHolder {
    private var host: YouTubeRoomHost? = null

    fun obtain(ctx: Context): YouTubeRoomHost {
        host?.let { return it }
        val h = YouTubeRoomHost(ctx)
        host = h
        return h
    }

    fun destroy() {
        val h = host ?: return
        host = null
        if (Looper.myLooper() == Looper.getMainLooper()) h.destroy()
        else Handler(Looper.getMainLooper()).post { h.destroy() }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun rememberYouTubeRoomHost(roomId: String?): YouTubeRoomHost {
    val ctx = LocalContext.current
    val host = remember { YouTubeRoomHostHolder.obtain(ctx) }

    DisposableEffect(roomId) {
        host.setRoom(roomId)
        onDispose { }
    }

    // Room screen jab tak dikh rahi hai WebView uska; chhodte waqt:
    //  - Keep  -> host aur WebView zinda (video + awaz chalti rehti hai, bubble se wapas aane par wahi video)
    //  - Exit / room band -> sab destroy
    DisposableEffect(Unit) {
        host.uiShown()
        onDispose {
            if (PartyStore.kept && PartyStore.state != null) host.park(ctx.findActivity())
            else YouTubeRoomHostHolder.destroy()
        }
    }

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
    // Official ID: kisi bhi room mein sirf Close (X) dikhta hai (baaki controls nahi). Server bhi officials ko hi ijazat deta hai.
    isOfficial: Boolean = false,
    onPickVideo: () -> Unit = {},
    // lifted = user message type kar raha hai (keyboard khula): video ooper chali jati hai (seats ke ooper tak) aur neeche ki jagah chat ko mil jati hai.
    // Keyboard band hote hi video wapis apni jagah. liftTargetTopPx = ooper kahan tak jaye (window mein Y, px) — seats ka top.
    lifted: Boolean = false,
    liftTargetTopPx: Float = 0f
) {
    val c = host.controller ?: return
    val hasVideo = c.videoId != null

    var showControls by remember { mutableStateOf(false) }
    var touchTick by remember { mutableStateOf(0) }       // har action par badhta hai -> auto-hide timer dobara shuru
    var dragging by remember { mutableStateOf(false) }
    var showLang by remember { mutableStateOf(false) }
    var showAudio by remember { mutableStateOf(false) }   // AUDIO button -> sirf audio language list    // CC button -> subtitles / audio language list (sirf apni screen ke liye)

    // Video band ho jaye ya control ki ijazat chali jaye to overlay hata do
    val canClose = isOwner || isOfficial
    LaunchedEffect(hasVideo) { if (!hasVideo) showControls = false }
    // 4 sec baad controls khud chhup jate hain (seek bar kheenchte waqt nahi)
    LaunchedEffect(showControls, touchTick, dragging) {
        if (showControls && !dragging) {
            kotlinx.coroutines.delay(4000)
            showControls = false
        }
    }

    // 0f = apni jagah, 1f = poori ooper (layout ki height 0, video seats ke ooper draw hoti hai). WebView attach rehta hai, isliye video/awaz chalti rehti hai.
    val lift by animateFloatAsState(if (lifted && hasVideo) 1f else 0f, tween(220), label = "ytLift")
    var topPx by remember { mutableStateOf(0f) }

    Box(
        modifier = modifier
            .then(
                if (hasVideo) Modifier.fillMaxWidth().padding(vertical = 4.dp)
                else Modifier.size(1.dp)
            )
            .onGloballyPositioned { topPx = it.positionInRoot().y }
            .layout { measurable, constraints ->
                val p = measurable.measure(constraints)
                val h = (p.height * (1f - lift)).toInt()
                val up = ((topPx - liftTargetTopPx).coerceAtLeast(0f) * lift).toInt()
                layout(p.width, h) { p.place(0, -up) }
            }
    ) {
        // NOTE: yahan clip(RoundedCornerShape) jaan-boojh kar nahi hai. WebView ke upar rounded clip
        // hardware video ko kaala kar sakta hai.
        AndroidView(
            factory = { host.takeWebView(c) },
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
                        // Tap = CC / AUDIO buttons (sab users ke liye) aate hain; owner/admin ko saath mein play/seek controls bhi.
                        // Dobara tap = chhup jate hain; 4 sec baad khud bhi chhup jate hain.
                        showControls = !showControls
                        touchTick++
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

            if ((canControl || canClose) && showControls) {
                YtControlsOverlay(
                    c = c,
                    isOwner = canClose,
                    fullControls = canControl,
                    onTouch = { touchTick++ },
                    onDragging = { dragging = it },
                    onPickVideo = onPickVideo,
                    onClosed = { showControls = false },
                    modifier = Modifier.matchParentSize()
                )
            }

            // CC (subtitles) + AUDIO (dubbed audio language): sab users ke liye. Sirf apni screen par badalta hai.
            // Ye buttons tab aate hain jab video ki screen par 1-2 baar tap karein (showControls); baaki waqt screen saaf rehti hai.
            // AUDIO button tab aata hai jab YouTube is video ke liye 2 ya zyada audio languages de.
            if (showControls) Row(
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x99000000))
                        .clickable { showLang = true; touchTick++ }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) { Text("CC", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp) }
                // AUDIO button hamesha (tap karne par) aata hai; video mein dusri audio language na ho to list mein wahi likha aata hai.
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x99000000))
                        .clickable { showAudio = true; touchTick++ }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) { Text("AUDIO", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp) }
            }

            if (showAudio) YtLangDialog(c, audioOnly = true) { showAudio = false }
            if (showLang) YtLangDialog(c) { showLang = false }
        }
    }
}

// Subtitles + audio language chunne ki list (YouTube jo languages us video ke liye deta hai wahi dikhti hain)
@Composable
private fun YtLangDialog(c: YouTubeSyncController, audioOnly: Boolean = false, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { c.refreshTracks() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 440.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF1E1E26))
                .verticalScroll(rememberScrollState())
                .padding(14.dp)
        ) {
            if (!audioOnly) {
                Text("Subtitles", color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp)
                Spacer(Modifier.height(6.dp))
                YtLangRow("Off", c.captionCurrent.isEmpty()) { c.setCaption(""); onDismiss() }
                c.captionTracks.forEach { t ->
                    YtLangRow(t.name, t.key == c.captionCurrent) { c.setCaption(t.key); onDismiss() }
                }
                if (c.captionTracks.isEmpty()) {
                    Text("No subtitles available for this video", color = Color(0xFFB0B0B8), fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 6.dp))
                }
            }
            if (c.audioTracks.size > 1) {
                if (!audioOnly) Spacer(Modifier.height(12.dp))
                Text("Audio language", color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp)
                Spacer(Modifier.height(6.dp))
                c.audioTracks.forEach { t ->
                    val idx = t.key.toIntOrNull() ?: -1
                    YtLangRow(t.name, idx == c.audioCurrent) { c.setAudio(idx); onDismiss() }
                }
            } else if (audioOnly) {
                Text("Audio language", color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp)
                Text("This video has no other audio languages.", color = Color(0xFFB0B0B8), fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 6.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text("This only changes your own screen.", color = Color(0xFF8A8A94), fontSize = 11.sp)
        }
    }
}

@Composable
private fun YtLangRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = if (selected) Color(0xFFFF6A5E) else Color.White, fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Black else FontWeight.Normal, modifier = Modifier.weight(1f))
        if (selected) Text("\u2713", color = Color(0xFFFF6A5E), fontWeight = FontWeight.Black, fontSize = 16.sp)
    }
}

@Composable
private fun YtControlsOverlay(
    c: YouTubeSyncController,
    isOwner: Boolean,          // Close (X) dikhana hai (owner ya official)
    fullControls: Boolean = true,   // false = sirf Close (official jo owner/admin nahi)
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
        if (fullControls) Row(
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
        if (fullControls) Row(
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
