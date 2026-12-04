package com.voiceludo.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ============================================================================
// Login/Signup bhejte hi jab tak server ka jawab (auth ya error) na aa jaye,
// yeh poori screen ke upar dikhta hai — is dauran neeche wali screen ke taps
// bhi consume ho jate hain (pointerInput block), taake user loading khatam
// hone se pehle dobara button na daba sake ya galti se agli screen par na
// pohanch jaye. Server response (success ya fail) aate hi yeh khud hat jata hai.
// ============================================================================
@Composable
fun LoadingOverlay(message: String = "Loading...") {
    // Naya: koi kaala dabba nahi — halka parda + beech mein Reels jaisa ghoomta rangeen chhalla, neeche chhoti likhai (saaye ke saath)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ReelSpinner(46.dp)
            if (message.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    message, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    style = TextStyle(shadow = Shadow(Color(0xCC000000), Offset(0f, 1f), 6f))
                )
            }
        }
    }
}

// Reels / Instagram jaisa loading: rangeen (gulabi -> naranji -> jamni) chhalla ghoomta hai aur us ki lambai
// chhoti-badi hoti rehti hai. Kisi dabbe ke bagair.
@Composable
fun ReelSpinner(size: Dp, stroke: Dp = 4.dp) {
    val inf = rememberInfiniteTransition(label = "reel")
    val rot by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "rot")
    val sweep by inf.animateFloat(40f, 280f, infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "sweep")
    Canvas(Modifier.size(size)) {
        val sw = stroke.toPx()
        val inset = sw / 2f
        // halka peeche ka chhalla
        drawArc(Color(0x33FFFFFF), 0f, 360f, false, topLeft = Offset(inset, inset),
            size = androidx.compose.ui.geometry.Size(this.size.width - sw, this.size.height - sw), style = Stroke(sw))
        rotate(rot) {
            drawArc(
                Brush.sweepGradient(listOf(Color(0xFFFF2D87), Color(0xFFFF8A00), Color(0xFFFFD54A), Color(0xFF9B5CFF), Color(0xFFFF2D87))),
                -90f, sweep, false, topLeft = Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(this.size.width - sw, this.size.height - sw),
                style = Stroke(sw, cap = StrokeCap.Round)
            )
        }
    }
}
