package com.voiceludo.app.ui.ludo

import android.graphics.Bitmap
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// ==== Fire Ring ====
// Rocket cell par pohanchne wale token ke gird aag ki gol ring (fire_ring.html ka Compose
// version). Ring token ke sath sath chalti hai (token ke Box ke andar hai) — token apni
// jagah se hilta/udta nahi, sirf uske gird aag jalti hai. `active` false hote hi nayi aag
// banna band, ring halki hoti hai aur bachi hui chingariyan jaldi bujh jati hain.

// HTML ki 400px canvas mein ring ka radius — saari speeds/sizes isi "design" scale mein hain
private const val DESIGN_R = 105f
private const val STEPS = 28

// Canvas ki chaudai ring-radius ka itna guna (aag ring se bahar bhi uthti hai)
const val FIRE_CANVAS_FACTOR = 4.4f

private class FireP(
    var x: Float, var y: Float, var vx: Float, var vy: Float,
    var life: Float, val decay: Float, val size: Float, val seed: Float
)

// Aag ke rang: safed-peela -> narangi -> laal -> gehra (pehle se bane sprites, ek dafa)
private val fireSprites: List<ImageBitmap> by lazy {
    val stops = arrayOf(
        floatArrayOf(0f, 255f, 240f, 170f),
        floatArrayOf(0.3f, 255f, 150f, 20f),
        floatArrayOf(0.65f, 210f, 45f, 0f),
        floatArrayOf(1f, 70f, 0f, 0f)
    )
    fun colorAt(k: Float): IntArray {
        for (i in 1 until stops.size) {
            if (k <= stops[i][0]) {
                val a = stops[i - 1]; val b = stops[i]
                val t = (k - a[0]) / (b[0] - a[0])
                return IntArray(3) { c -> (a[c + 1] + (b[c + 1] - a[c + 1]) * t).roundToInt() }
            }
        }
        return intArrayOf(70, 0, 0)
    }
    List(STEPS) { i ->
        val k = i / (STEPS - 1f)
        val c = colorAt(k)
        val a = 0.9f * (1f - k).pow(1.2f)
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val cv = android.graphics.Canvas(bmp)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val inner = android.graphics.Color.argb((a * 255f).roundToInt(), c[0], c[1], c[2])
        val outer = android.graphics.Color.argb(0, c[0], c[1], c[2])
        paint.shader = RadialGradient(32f, 32f, 32f, inner, outer, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, 64f, 64f, paint)
        bmp.asImageBitmap()
    }
}

@Composable
fun FireRing(
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val ps = remember { ArrayList<FireP>() }
    var tick by remember { mutableLongStateOf(0L) }
    val intensity = remember { Animatable(0f) }
    val activeNow by rememberUpdatedState(active)

    LaunchedEffect(active) {
        intensity.animateTo(if (active) 1f else 0f, tween(if (active) 120 else 200))
    }

    LaunchedEffect(Unit) {
        var last = 0L
        var acc = 0f
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 1f else min((now - last) / 16_666_667f, 3f)
                last = now
                val ms = now / 1_000_000f
                val on = activeNow

                // naye kan (sirf jab tak token chal raha ho)
                if (on) {
                    acc += 7f * dt
                    while (acc >= 1f && ps.size < 300) { ps.add(newParticle()); acc -= 1f }
                    acc %= 1f
                }

                val decayMul = if (on) 1f else 4f
                for (i in ps.indices.reversed()) {
                    val p = ps[i]
                    p.vx += sin(ms * 0.004f + p.seed + p.y * 0.04f) * 0.03f * dt
                    p.vy -= 0.012f * dt
                    p.x += p.vx * dt; p.y += p.vy * dt
                    p.life -= p.decay * dt * decayMul
                    // ring ke andar ghusne par bujh jao — token ke upar aag nahi aati
                    if (p.x * p.x + p.y * p.y < (DESIGN_R - 6f) * (DESIGN_R - 6f)) p.life -= 0.15f * dt
                    if (p.life <= 0f) ps.removeAt(i)
                }
                tick = now
            }
        }
    }

    Canvas(modifier = modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val nowMs = tick / 1_000_000f
        val rPx = size.width / FIRE_CANVAS_FACTOR
        val sc = rPx / DESIGN_R
        val cx = size.width / 2f
        val cy = size.height / 2f
        val inten = intensity.value
        val pulse = 0.8f + 0.2f * sin(nowMs * 0.006f)

        // gol ring (beech khali) — glow ke liye 4 parat
        val w = sc * 1.5f
        val ctr = Offset(cx, cy)
        drawCircle(Color(1f, 0.35f, 0f, 0.20f * pulse * inten), rPx, ctr, style = Stroke(18f * w))
        drawCircle(Color(1f, 0.35f, 0f, 0.35f * pulse * inten), rPx, ctr, style = Stroke(11f * w))
        drawCircle(Color(1f, 0.43f, 0.08f, 0.85f * pulse * inten), rPx, ctr, style = Stroke(7f * w))
        drawCircle(Color(1f, 0.88f, 0.59f, 0.9f * pulse * inten), rPx, ctr, style = Stroke(2.5f * w))

        // aag ke kan (additive blending — Offscreen layer ki wajah se har board par sahi dikhti hai)
        for (i in 0 until ps.size) {
            val p = ps[i]
            val k = 1f - p.life
            val idx = min(STEPS - 1, (k * (STEPS - 1)).toInt())
            val r = p.size * 1.3f * (0.35f + 0.65f * p.life) * sc
            val d = (r * 2f).roundToInt().coerceAtLeast(1)
            drawImage(
                image = fireSprites[idx],
                dstOffset = IntOffset((cx + p.x * sc - r).roundToInt(), (cy + p.y * sc - r).roundToInt()),
                dstSize = IntSize(d, d),
                alpha = inten,
                blendMode = BlendMode.Plus
            )
        }
    }
}

private fun newParticle(): FireP {
    val rnd = Random
    var th: Float
    var t: Float
    var tries = 0
    do {
        th = rnd.nextFloat() * 2f * PI.toFloat()
        t = (1f + cos(th)) / 2f
        tries++
    } while (rnd.nextFloat() > 0.45f + 0.55f * t && tries < 6)
    val nx = sin(th)
    val ny = -cos(th)
    val sp = 0.4f + rnd.nextFloat() * 0.8f
    val lift = (0.5f + rnd.nextFloat() * 0.6f) * (0.5f + 0.5f * t)   // neeche ki aag kam uthti hai
    val off = -3f + rnd.nextFloat() * 6f
    return FireP(
        x = (DESIGN_R + off) * nx, y = (DESIGN_R + off) * ny,
        vx = nx * sp * 0.9f + (-0.3f + rnd.nextFloat() * 0.6f),
        vy = ny * sp * 0.9f - lift,
        life = 1f,
        decay = 0.011f + rnd.nextFloat() * 0.013f,
        size = 13f + rnd.nextFloat() * 11f,
        seed = rnd.nextFloat() * 6.28f
    )
}
