package com.voiceludo.app.ui.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.voiceludo.app.R
import kotlin.math.roundToInt

// OFFICIAL badge: ab PEELA (yellow) badge — res/drawable-nodpi/official_badge.png (transparent PNG).
// Purana laal wala Canvas badge hata diya gaya hai. Pure app mein jahan bhi OfficialLogo(...) lagta hai
// (room card, join strip, chat, Social list, profile page, DP badge row) wahan yehi naya badge aayega.
// Animation: badge ke andar do chamakdar patti left se right guzarti hain + chhote sparkle (sab badge ke aakaar ke andar hi).
// Signature same hai: OfficialLogo(height, modifier) — width image ke aspect ratio se khud nikalti hai.

private const val SWEEP_MS = 2400
private const val TWINKLE_MS = 3200

// (x, y, size) — badge ke andar relative jagah (0..1) aur sparkle ka size; delay = alag phase
private data class Spark(val fx: Float, val fy: Float, val size: Float, val phase: Float)

private val sparks = listOf(
    Spark(0.103f, 0.157f, 1.5f, 0.00f),
    Spark(0.927f, 0.148f, 1.4f, 0.28f),
    Spark(0.220f, 0.358f, 1.1f, 0.12f),
    Spark(0.512f, 0.323f, 1.0f, 0.41f),
    Spark(0.781f, 0.419f, 1.1f, 0.59f),
    Spark(0.369f, 0.760f, 1.2f, 0.75f),
    Spark(0.696f, 0.769f, 1.2f, 0.19f),
    Spark(0.094f, 0.803f, 1.0f, 0.53f),
    Spark(0.918f, 0.812f, 1.1f, 0.88f),
    Spark(0.575f, 0.148f, 0.9f, 0.66f)
)

private fun starPath(): Path = Path().apply {
    // 4 nukeele wala sitara (radius 16)
    moveTo(0f, -16f); lineTo(3.6f, -3.6f); lineTo(16f, 0f); lineTo(3.6f, 3.6f)
    lineTo(0f, 16f); lineTo(-3.6f, 3.6f); lineTo(-16f, 0f); lineTo(-3.6f, -3.6f); close()
}

private fun DrawScope.sweepBand(p: Float, bandW: Float, slant: Float, color: Color) {
    val h = size.height
    val x = -bandW - slant + (size.width + bandW + slant * 2f) * p
    val band = Path().apply {
        moveTo(x + slant, 0f)
        lineTo(x + slant + bandW, 0f)
        lineTo(x + bandW, h)
        lineTo(x, h)
        close()
    }
    // SrcAtop: chamak sirf badge ke pixels par aati hai (transparent kinaron par nahi)
    drawPath(band, color, blendMode = BlendMode.SrcAtop)
}

@Composable
fun OfficialLogo(height: Dp, modifier: Modifier = Modifier) {
    val img: ImageBitmap = ImageBitmap.imageResource(R.drawable.official_badge)
    val width = height * (img.width.toFloat() / img.height.toFloat())
    val star = remember { starPath() }

    val tr = rememberInfiniteTransition(label = "officialBadge")
    val sweep = tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(SWEEP_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "officialSweep"
    )
    val twinkle = tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(TWINKLE_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "officialTwinkle"
    )

    Canvas(
        modifier
            .size(width, height)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    ) {
        val w = size.width
        val h = size.height

        // 1) Peela badge (aapka diya hua)
        drawImage(
            image = img,
            dstSize = IntSize(w.roundToInt(), h.roundToInt()),
            filterQuality = FilterQuality.High
        )

        // 2) Do chamakdar patti (halki chauri + patli safed), aadhe-aadhe phase ke fark se
        val slant = h * 0.40f
        val s1 = sweep.value
        val s2 = (sweep.value + 0.5f) % 1f
        sweepBand(s1, w * 0.19f, slant, Color(0xFFFFFBE6).copy(alpha = 0.30f))
        sweepBand(s1, w * 0.04f, slant, Color.White.copy(alpha = 0.85f))
        sweepBand(s2, w * 0.10f, slant, Color.White.copy(alpha = 0.35f))

        // 3) Sparkle: chhote sitare ghat-badh kar ghoomte hue
        val unit = w / 631f
        val tw = twinkle.value
        sparks.forEach { sp ->
            val q = (tw + sp.phase) % 1f
            val tri = if (q < 0.5f) q * 2f else (1f - q) * 2f // 0 -> 1 -> 0
            val sc = (0.2f + 1.1f * tri) * sp.size * unit
            withTransform({
                translate(sp.fx * w, sp.fy * h)
                scale(sc, sc, Offset.Zero)
                rotate(45f * tri, Offset.Zero)
            }) {
                drawPath(star, Color(0xFFFFFBE6).copy(alpha = tri), blendMode = BlendMode.SrcAtop)
            }
        }
    }
}
