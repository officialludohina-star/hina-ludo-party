package com.voiceludo.app.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.voiceludo.app.R
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ============================================================================
// User ke diye hue 2 HTML popups ka Compose version:
//  1) ConnectingPopup  — "Connecting..." (blur/dim background, koi card nahi, gol spinner + 3 dots)
//  2) NetworkErrorToast — "Please check your network connection" (beech mein, halka kala box)
// ============================================================================

@Composable
fun ConnectingPopup(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "connPopup")
    val rot by t.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing)),
        label = "spin"
    )
    // 2 second ka chakkar: dot1 0-75%, dot2 25-75%, dot3 50-75% dikhta hai, phir teeno gayab (HTML jaisa)
    val p by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2000, easing = LinearEasing)),
        label = "dots"
    )
    val shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 4f), 12f)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Canvas(Modifier.size(46.dp)) {
                val sw = 6.dp.toPx()
                val tl = Offset(sw / 2, sw / 2)
                val sz = Size(size.width - sw, size.height - sw)
                rotate(rot) {
                    // 3 hisse safed, oopar ka ek hissa halka (CSS border-top-color jaisa)
                    drawArc(Color.White, -45f, 270f, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Butt))
                    drawArc(Color.White.copy(alpha = 0.2f), -135f, 90f, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Butt))
                }
            }
            Row {
                val st = TextStyle(color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, shadow = shadow)
                Text("Connecting", style = st)
                val shown = listOf(p < 0.75f, p in 0.25f..0.7499f, p in 0.5f..0.7499f)
                shown.forEach { on ->
                    Text(".", style = st, modifier = Modifier.graphicsLayer { alpha = if (on) 1f else 0f })
                }
            }
        }
    }
}

// Yalla Ludo jaisa "Connecting.." — screen ke BEECH mein nahi, NEECHE (lagbhag 82% height par).
// Koi dim / blur nahi, peeche ka background poora saaf dikhta hai. Gol spinner + bold text + chalte hue dots.
private val ConnectingFont = FontFamily(Font(R.font.poppins_bold, FontWeight.Bold))

@Composable
fun ConnectingBottomIndicator(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "connBottom")
    val rot by t.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing)),
        label = "spin"
    )
    val p by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing)),
        label = "dots"
    )
    // 1 -> 2 -> 3 dots, phir dobara (text ki chaurai na hile isliye baaki dots alpha 0 se chhupte hain)
    val shown = listOf(true, p >= 0.34f, p >= 0.67f)
    val st = TextStyle(
        color = Color.White, fontSize = 17.sp, fontFamily = ConnectingFont, fontWeight = FontWeight.Bold,
        shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 2f), 6f)
    )
    Column(modifier = modifier.fillMaxSize()) {
        Spacer(Modifier.weight(0.82f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Canvas(Modifier.size(26.dp)) {
                val sw = 4.dp.toPx()
                val tl = Offset(sw / 2, sw / 2)
                val sz = Size(size.width - sw, size.height - sw)
                rotate(rot) {
                    drawArc(Color.White, -45f, 270f, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Butt))
                    drawArc(Color.White.copy(alpha = 0.25f), -135f, 90f, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Butt))
                }
            }
            Spacer(Modifier.size(12.dp))
            Row {
                Text("Connecting", style = st)
                shown.forEach { on ->
                    Text(".", style = st, modifier = Modifier.graphicsLayer { alpha = if (on) 1f else 0f })
                }
            }
        }
        Spacer(Modifier.weight(0.18f))
    }
}

@Composable
fun NetworkErrorToast(
    visible: Boolean,
    modifier: Modifier = Modifier,
    message: String = "Please check your network connection"
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(250)) + scaleIn(tween(250), initialScale = 0.96f),
        exit = fadeOut(tween(250)) + scaleOut(tween(250), targetScale = 0.96f),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 340.dp)
                .background(Color.Black.copy(alpha = 0.38f), RoundedCornerShape(14.dp))
                .padding(horizontal = 30.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                message,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    color = Color(0xFFF4F4F4), fontSize = 19.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold,
                    shadow = Shadow(Color.Black.copy(alpha = 0.4f), Offset(0f, 2f), 6f)
                )
            )
        }
    }
}
