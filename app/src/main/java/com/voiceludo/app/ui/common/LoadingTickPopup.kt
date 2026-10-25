package com.voiceludo.app.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text

// ============================================================================
// Loading + Tick popup — user ke HTML (Loading + Tick Popup) jaisa hi:
//   * Loading: gol ring ghoomti hai + "Loading..." (teen dots ek ek karke aate hain)
//   * Done: ring ki jagah tick banta hai (pehle gol, phir right ka nishan), text "Done"
// Yeh screen ke LAYOUT ka hissa nahi hota — sab se upar overlay ban kar dikhta hai, isliye
// neeche ki cheezein (jaise ID) hilti nahi. Popup ke dauran neeche ke taps band rehte hain.
// ============================================================================
enum class PopupMode { LOADING, DONE }

@Composable
fun LoadingTickPopup(
    mode: PopupMode?,
    loadingText: String = "Loading",
    doneText: String = "Done",
    doneShowMs: Long = 1500L,
    onHide: () -> Unit
) {
    if (mode == null) return

    // Tick dikhne ke baad khud band
    LaunchedEffect(mode) {
        if (mode == PopupMode.DONE) {
            kotlinx.coroutines.delay(doneShowMs)
            onHide()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp)) {
                if (mode == PopupMode.LOADING) SpinRing() else TickDraw()
            }
            Spacer(Modifier.width(16.dp))
            val textStyle = TextStyle(
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                shadow = Shadow(Color.Black.copy(alpha = 0.4f), Offset(0f, 4f), 12f)
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(if (mode == PopupMode.LOADING) loadingText.trimEnd('.') else doneText.trimEnd('.'), style = textStyle)
                if (mode == PopupMode.LOADING) Dots(textStyle)
            }
        }
    }
}

@Composable
private fun SpinRing() {
    val t = rememberInfiniteTransition(label = "ring")
    val angle by t.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "ringAngle"
    )
    Canvas(Modifier.size(46.dp).rotate(angle)) {
        val stroke = 6.dp.toPx()
        val inset = stroke / 2f
        drawArc(
            brush = Brush.sweepGradient(listOf(Color.White.copy(alpha = 0f), Color.White)),
            startAngle = 0f, sweepAngle = 360f, useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(size.width - stroke, size.height - stroke),
            style = Stroke(width = stroke)
        )
    }
}

@Composable
private fun TickDraw() {
    val circleP = remember { Animatable(0f) }
    val checkP = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        circleP.animateTo(1f, tween(500, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(400)
        checkP.animateTo(1f, tween(350, easing = FastOutSlowInEasing))
    }
    Canvas(Modifier.size(46.dp)) {
        val k = size.width / 100f
        val stroke = Stroke(width = 6f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // gol (r=46 of 100) — upar se shuru hoke ghoomta hai
        drawArc(
            color = Color.White,
            startAngle = -90f, sweepAngle = 360f * circleP.value, useCenter = false,
            topLeft = Offset(4f * k, 4f * k),
            size = Size(92f * k, 92f * k),
            style = stroke
        )
        // right ka nishan
        val full = Path().apply {
            moveTo(28f * k, 52f * k); lineTo(44f * k, 68f * k); lineTo(73f * k, 36f * k)
        }
        val pm = PathMeasure().apply { setPath(full, false) }
        val part = Path()
        pm.getSegment(0f, pm.length * checkP.value, part, true)
        drawPath(part, Color.White, style = stroke)
    }
}

@Composable
private fun Dots(style: TextStyle) {
    val t = rememberInfiniteTransition(label = "dots")
    val p by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
        label = "dotsP"
    )
    // . .. ... phir khali (HTML ki animation jaisa)
    val n = when {
        p >= 0.9f -> 0
        p >= 0.66f -> 3
        p >= 0.33f -> 2
        else -> 1
    }
    Row {
        for (i in 1..3) Text(".", style = style, modifier = Modifier.alpha(if (i <= n) 1f else 0f))
    }
}
