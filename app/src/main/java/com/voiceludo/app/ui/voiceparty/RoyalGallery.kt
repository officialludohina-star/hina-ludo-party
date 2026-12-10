package com.voiceludo.app.ui.voiceparty

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ============================================================================
// Royal Gallery — profile ke "Achievements" card mein Royal Level ke neeche apni photos.
//   Royal 2 = 2 photos · Royal 3 = 3 · Royal 4 = 4 · Royal 5 = 5   (Royal 0 / 1 = band, "Unlocks at Royal 2")
// Har photo sunehri chalti hui kinari (ghoomti chamak) + upar se guzarti roshni + chamakte sitaare — profile card jaisa.
// Apni profile: khali khane par "+" = phone se photo; photo par lamba dabao = hatao. Tap = poori photo.
// Server: royal_gallery.go (gallery_get / gallery_set), upload /avatar?kind=gallery.
// ============================================================================

private val GalTitle = Color(0xFF4B8070)
private val GalGold = listOf(Color(0xFFFFF3B0), Color(0xFFFFC93A), Color(0xFFB8860B), Color(0xFFFFE27A), Color(0xFFFFF3B0))

internal fun galleryMaxFor(royal: Int): Int = if (royal < 2) 0 else royal.coerceAtMost(5)

@Composable
internal fun RoyalGalleryRow(gameId: Long, royal: Int, editable: Boolean, after: (@Composable () -> Unit)? = null) {
    val context = LocalContext.current
    var items by remember(gameId) { mutableStateOf<List<String>>(emptyList()) }
    var max by remember(gameId, royal) { mutableStateOf(galleryMaxFor(royal)) }
    var loaded by remember(gameId) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var viewAt by remember { mutableStateOf(-1) }
    var removeAt by remember { mutableStateOf(-1) }

    DisposableEffect(gameId) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            when (m) {
                is ServerMessage.Gallery -> if (m.gameId == gameId || (editable && m.gameId == BackendClient.gameId)) main.post {
                    items = m.items; max = m.max; loaded = true; busy = false
                }
                is ServerMessage.Err -> if (busy) main.post { busy = false; Toast.makeText(context, m.message, Toast.LENGTH_SHORT).show() }
                else -> {}
            }
        }
        BackendClient.addListener(l)
        BackendClient.galleryGet(if (editable) 0L else gameId)
        onDispose { BackendClient.removeListener(l) }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && !busy) {
            val bytes = try { galleryCompress(context, uri) } catch (_: Exception) { null }
            if (bytes == null) {
                Toast.makeText(context, "Couldn't read the photo", Toast.LENGTH_SHORT).show()
            } else {
                busy = true
                Toast.makeText(context, "Adding photo...", Toast.LENGTH_SHORT).show()
                BackendClient.uploadAvatar(bytes, "image/jpeg", kind = "gallery") { url, err ->
                    if (url != null) BackendClient.gallerySet(items + url)
                    else { busy = false; Toast.makeText(context, err ?: "Couldn't upload the photo. Please try again.", Toast.LENGTH_SHORT).show() }
                }
            }
        }
    }

    // Doosre ki profile: gallery khali ho to row hi nahi
    if (!editable && (max == 0 || (loaded && items.isEmpty()))) return

    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 10.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Gallery", color = GalTitle, fontSize = 17.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            if (max > 0) Text("${items.size.coerceAtMost(max)}/$max", color = Color(0xFFB8860B), fontSize = 14.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.height(8.dp))
        if (max == 0) {
            // Royal 0 / 1 (sirf apni profile par)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x14B8860B)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🔒", fontSize = 18.sp)
                Spacer(Modifier.width(8.dp))
                Text("Gallery unlocks at Royal 2  (Royal 2 = 2 photos ... Royal 5 = 5 photos)", color = GalTitle, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            return@Column
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in 0 until 5) {
                if (i >= max) { if (max < 5) Spacer(Modifier.weight(1f)); continue }
                val url = items.getOrNull(i)
                Box(Modifier.weight(1f).aspectRatio(1f)) {
                    if (url != null) {
                        GalleryTile(url, i, onTap = { SoundManager.playClick(); viewAt = i },
                            onLong = if (editable) ({ removeAt = i }) else null)
                    } else if (editable) {
                        GalleryAddTile(busy && i == items.size) {
                            if (!busy) { SoundManager.playClick(); pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                        }
                    } else {
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(Color(0x10B8860B)))
                    }
                }
            }
        }
        if (editable && items.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("Tap to view · long-press to remove", color = Color(0xFF8FB5A9), fontSize = 11.sp)
        }
    }

    after?.invoke() // neeche ki lakeer sirf tab jab gallery dikhi
    if (viewAt >= 0 && viewAt < items.size) GalleryViewer(items, viewAt, onIndex = { viewAt = it }) { viewAt = -1 }
    if (removeAt >= 0 && removeAt < items.size) {
        AlertDialog(
            onDismissRequest = { removeAt = -1 },
            title = { Text("Remove photo?", fontWeight = FontWeight.Black) },
            text = { Text("This photo will be removed from your gallery.") },
            confirmButton = {
                TextButton(onClick = {
                    val next = items.filterIndexed { idx, _ -> idx != removeAt }
                    removeAt = -1; busy = true
                    BackendClient.gallerySet(next)
                }) { Text("Remove", color = Color(0xFFC62828), fontWeight = FontWeight.Black) }
            },
            dismissButton = { TextButton(onClick = { removeAt = -1 }) { Text("Cancel") } }
        )
    }
}

// Photo khana: ghoomti sunehri kinari + guzarti roshni + chamakte sitaare
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalleryTile(url: String, index: Int, onTap: () -> Unit, onLong: (() -> Unit)?) {
    val tr = rememberInfiniteTransition(label = "gal")
    val spin by tr.animateFloat(0f, 360f, infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "spin")
    val shine by tr.animateFloat(-1.2f, 2.2f, infiniteRepeatable(tween(2800 + index * 250, easing = LinearEasing)), label = "shine")
    val tw by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1500 + index * 170, easing = LinearEasing), RepeatMode.Reverse), label = "tw")
    Box(
        Modifier.fillMaxSize()
            .combinedClickable(onClick = onTap, onLongClick = onLong)
            .drawWithContent {
                drawContent()
                // ghoomti sunehri kinari
                val stroke = 3.dp.toPx()
                val brush = Brush.sweepGradient(GalGold.shuffledBy(spin), center = Offset(size.width / 2, size.height / 2))
                drawRoundRect(brush, topLeft = Offset(stroke / 2, stroke / 2), size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(12.dp.toPx()), style = Stroke(stroke))
                // chamakte sitaare (do kone)
                fun star(cx: Float, cy: Float, r: Float, a: Float) {
                    if (a <= 0.02f) return
                    val p = Path()
                    for (k in 0 until 8) {
                        val ang = k * PI / 4
                        val rr = if (k % 2 == 0) r else r * 0.28f
                        val x = cx + (rr * cos(ang)).toFloat(); val y = cy + (rr * sin(ang)).toFloat()
                        if (k == 0) p.moveTo(x, y) else p.lineTo(x, y)
                    }
                    p.close()
                    drawPath(p, Color.White.copy(alpha = a))
                }
                star(size.width - 6.dp.toPx(), 6.dp.toPx(), 7.dp.toPx() * (0.5f + tw * 0.6f), tw)
                star(6.dp.toPx(), size.height - 6.dp.toPx(), 5.dp.toPx() * (0.5f + (1 - tw) * 0.6f), 1 - tw)
            }
            .padding(3.dp)
    ) {
        AsyncImage(
            model = url, contentDescription = "Gallery photo", contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
        )
        // upar se guzarti roshni (tirchi patti)
        Canvas(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))) {
            val w = size.width
            val x = shine * w
            drawRect(
                Brush.linearGradient(
                    listOf(Color(0x00FFFFFF), Color(0x66FFFFFF), Color(0x00FFFFFF)),
                    start = Offset(x - w * 0.35f, 0f), end = Offset(x, size.height)
                )
            )
        }
    }
}

// Sweep gradient ke rang ghumao (kinari ki chamak chalti hui lage)
private fun List<Color>.shuffledBy(deg: Float): List<Color> {
    val n = size - 1 // aakhri = pehla (band gol)
    val shift = ((deg / 360f) * n).toInt().mod(n)
    val base = subList(0, n)
    val rot = base.drop(shift) + base.take(shift)
    return rot + rot.first()
}

// Khali khana (apni profile): halki dhadakti dashed sunehri kinari + "+"
@Composable
private fun GalleryAddTile(loading: Boolean, onClick: () -> Unit) {
    val tr = rememberInfiniteTransition(label = "add")
    val pulse by tr.animateFloat(0.55f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "p")
    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(Color(0x14FFC93A))
            .combinedClickableCompat(onClick)
            .drawWithContent {
                drawContent()
                drawRoundRect(
                    Color(0xFFD4A017).copy(alpha = pulse), cornerRadius = CornerRadius(12.dp.toPx()),
                    style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(if (loading) "⏳" else "+", color = Color(0xFFB8860B), fontSize = if (loading) 18.sp else 26.sp, fontWeight = FontWeight.Black)
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit): Modifier = this.combinedClickable(onClick = onClick)

// Poori photo (kaala parda), daayein / baayein se agli / pichli
@Composable
private fun GalleryViewer(items: List<String>, index: Int, onIndex: (Int) -> Unit, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xF0000000))) {
            AsyncImage(
                model = items[index], contentDescription = "Photo", contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(16.dp).combinedClickableCompat(onClose)
            )
            Text("${index + 1} / ${items.size}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 40.dp))
            if (index > 0) Box(
                Modifier.align(Alignment.CenterStart).padding(10.dp).size(44.dp).clip(CircleShape).background(Color(0x55FFFFFF))
                    .combinedClickableCompat { onIndex(index - 1) }, contentAlignment = Alignment.Center
            ) { Text("‹", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black) }
            if (index < items.size - 1) Box(
                Modifier.align(Alignment.CenterEnd).padding(10.dp).size(44.dp).clip(CircleShape).background(Color(0x55FFFFFF))
                    .combinedClickableCompat { onIndex(index + 1) }, contentAlignment = Alignment.Center
            ) { Text("›", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black) }
        }
    }
}

// Phone ki photo -> zyada se zyada 1280px JPEG (gallery ke liye kaafi saaf, upload jaldi)
internal fun galleryCompress(context: Context, uri: android.net.Uri): ByteArray? {
    val cr = context.contentResolver
    val mime = cr.getType(uri) ?: ""
    if (mime.isNotEmpty() && !mime.startsWith("image/")) return null
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1280) sample *= 2
    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
    var bmp = cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) } ?: return null
    val side = maxOf(bmp.width, bmp.height)
    if (side > 1280) {
        val k = 1280f / side
        val scaled = android.graphics.Bitmap.createScaledBitmap(bmp, maxOf(1, (bmp.width * k).toInt()), maxOf(1, (bmp.height * k).toInt()), true)
        if (scaled !== bmp) { bmp.recycle(); bmp = scaled }
    }
    val out = java.io.ByteArrayOutputStream()
    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
    bmp.recycle()
    return out.toByteArray()
}
