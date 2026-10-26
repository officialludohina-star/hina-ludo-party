package com.voiceludo.app.ui.ludo

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

// ============================================================================
// "Real White Light" — jis player ki bari ho uske (bahar nikle hue, chalne layak) token se nikalti
// safed roshni: har token par 3 gol rings, ek ke peeche ek (0 / 1/3 / 2/3 phase), chhoti se badi hoti
// hui fade hoti hain, aur har ring ke gird halka glow aur bahar ek bareek dhundhli ring hoti hai.
// Ek jagah (panel Game tab > "Turn ki light") se badlo to chaaron players ke token par ek sath lagta hai:
//   t_light_on, t_light_size (token ke %), t_light_alpha, t_light_ms (bada = dheema), t_light_rings (1-3),
//   t_light_thick, t_light_x / t_light_y (token ke % mein khiskana), t_light_color
// ============================================================================

// CSS "ease-in-out" = cubic-bezier(.42, 0, .58, 1)
private val EASE_IN_OUT = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
private fun ease(x: Float): Float = EASE_IN_OUT.transform(x.coerceIn(0f, 1f))

// transform: scale .35 -> 1.25 (poore chakkar mein, ease-in-out)
private fun lightScale(p: Float): Float = 0.35f + 0.9f * ease(p)

// opacity keyframes: 0% -> 0 | 10% -> 1 | 50% -> .8 | 100% -> 0
private fun lightAlpha(p: Float): Float = when {
    p < 0.10f -> ease(p / 0.10f)
    p < 0.50f -> 1f - 0.2f * ease((p - 0.10f) / 0.40f)
    else -> 0.8f * (1f - ease((p - 0.50f) / 0.50f))
}

@Composable
fun TurnLightRings(tokenSizeDp: Dp, modifier: Modifier = Modifier) {
    if (!GameTuning.lightOn) return
    val master = GameTuning.lightAlphaPct / 100f
    if (master <= 0f) return
    val dia = tokenSizeDp * (GameTuning.lightSizePct / 100f)
    val color = GameTuning.lightColor
    val thickDp = GameTuning.lightThickDp
    val rings = GameTuning.lightRings
    val t = rememberInfiniteTransition(label = "turnLight")
    val p by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(GameTuning.lightMs, easing = LinearEasing)),
        label = "ring"
    )

    Box(
        modifier = modifier
            .offset(x = tokenSizeDp * (GameTuning.lightOffsetXPct / 100f), y = tokenSizeDp * (GameTuning.lightOffsetYPct / 100f))
            .size(dia),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val base = size.minDimension / 2f
            val core = thickDp.toPx()
            for (i in 0 until rings) {
                val q = (p + i.toFloat() / rings) % 1f
                val a = lightAlpha(q) * master
                if (a <= 0.01f) continue
                val r = base * lightScale(q)
                // bahar ki dhundhli bareek ring (HTML ka ::after)
                drawCircle(color.copy(alpha = 0.3f * a), radius = r + core * 3f, center = center, style = Stroke(core * 0.6f))
                // glow ki teen parten (box-shadow jaisi) — bahar se andar, gehri hoti hui
                drawCircle(color.copy(alpha = 0.08f * a), radius = r, center = center, style = Stroke(core * 9f))
                drawCircle(color.copy(alpha = 0.14f * a), radius = r, center = center, style = Stroke(core * 5.5f))
                drawCircle(color.copy(alpha = 0.26f * a), radius = r, center = center, style = Stroke(core * 3.2f))
                // andar ka halka glow (inset shadow)
                drawCircle(color.copy(alpha = 0.18f * a), radius = (r - core * 2.5f).coerceAtLeast(1f), center = center, style = Stroke(core * 4f))
                // asal saaf ring
                drawCircle(color.copy(alpha = 0.9f * a), radius = r, center = center, style = Stroke(core))
            }
        }
    }
}
