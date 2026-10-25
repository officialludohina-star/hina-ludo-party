package com.voiceludo.app.ui.ludo

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp

// ============================================================================
// Jis player ki bari ho uske token se nikalti "white light": har token par sirf EK gol ring,
// chhoti (0.7) se badi (1.3) hoti hui fade hoti hai. Ek jagah (panel Game tab > "Turn ki light") se
// badlo to chaaron players (red / green / yellow / blue) ke token par ek sath lagta hai:
//   t_light_on, t_light_size (token ke %), t_light_alpha, t_light_ms (bada = dheema),
//   t_light_thick, t_light_x / t_light_y (token ke % mein khiskana), t_light_color
// ============================================================================
private fun easeOut(x: Float): Float { val i = 1f - x.coerceIn(0f, 1f); return 1f - i * i }

// keyframes: 0% scale .7 op 0 | 25% op 1 | 60% scale 1.2 op .7 | 100% scale 1.3 op 0
private fun lightScale(p: Float): Float =
    if (p < 0.6f) 0.7f + 0.5f * easeOut(p / 0.6f) else 1.2f + 0.1f * easeOut((p - 0.6f) / 0.4f)

private fun lightAlpha(p: Float): Float = when {
    p < 0.25f -> easeOut(p / 0.25f)
    p < 0.6f -> 1f - 0.3f * ((p - 0.25f) / 0.35f)
    else -> 0.7f * (1f - (p - 0.6f) / 0.4f)
}

@Composable
fun TurnLightRings(tokenSizeDp: Dp, modifier: Modifier = Modifier) {
    if (!GameTuning.lightOn) return
    val master = GameTuning.lightAlphaPct / 100f
    if (master <= 0f) return
    val dia = tokenSizeDp * (GameTuning.lightSizePct / 100f)
    val color = GameTuning.lightColor
    val thick = GameTuning.lightThickDp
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
        Box(
            Modifier.size(dia)
                .graphicsLayer { scaleX = lightScale(p); scaleY = lightScale(p); alpha = lightAlpha(p) * master }
                .border(thick, color, CircleShape)
        )
    }
}
