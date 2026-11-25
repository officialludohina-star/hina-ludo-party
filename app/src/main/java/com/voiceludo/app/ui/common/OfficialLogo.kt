package com.voiceludo.app.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

// OFFICIAL logo (web wale logo ka Compose version): sunehri patti, andar laal chamakdar
// patti, upar-neeche patli sunehri lakeeren aur "OFFICIAL" likha hua.
// Sirf Official ID wale user ke room card par dikhta hai (party_user_card -> official_user).
@Composable
fun OfficialLogo(height: Dp, modifier: Modifier = Modifier) {
    val width = height * 3.4f
    Box(modifier.width(width).height(height), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val notch = h * 0.28f      // dono taraf ka nukeela kinara (bahar)
            val pad = h * 0.045f       // sunehri patti ki motai
            val innerNotch = h * 0.23f // andar wali laal patti ka nukeela kinara

            // Sunehri bahari patti
            val gold = Path().apply {
                moveTo(0f, 0f)
                lineTo(w, 0f)
                lineTo(w - notch, h / 2f)
                lineTo(w, h)
                lineTo(0f, h)
                lineTo(notch, h / 2f)
                close()
            }
            drawPath(
                gold,
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color(0xFFFFF6C2),
                        0.30f to Color(0xFFF5B50A),
                        0.62f to Color(0xFFB8780A),
                        1f to Color(0xFFFFE27A)
                    ),
                    startY = 0f,
                    endY = h
                )
            )

            // Andar ki laal patti
            val l = pad
            val r = w - pad
            val t = pad
            val b = h - pad
            val red = Path().apply {
                moveTo(l, t)
                lineTo(r, t)
                lineTo(r - innerNotch, h / 2f)
                lineTo(r, b)
                lineTo(l, b)
                lineTo(l + innerNotch, h / 2f)
                close()
            }
            drawPath(
                red,
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color(0xFFF0384A),
                        0.70f to Color(0xFFA3121F),
                        1f to Color(0xFF8A0E1A)
                    ),
                    startY = t,
                    endY = b
                )
            )
            // Upar ki halki chamak (laal patti ke andar hi)
            clipPath(red) {
                drawRect(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.28f), Color.Transparent),
                        startY = t,
                        endY = t + (b - t) * 0.46f
                    ),
                    topLeft = Offset(l, t),
                    size = Size(r - l, (b - t) * 0.46f)
                )
            }
            // Upar-neeche sunehri lakeeren
            val line = h * 0.07f
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFFFFD54A), Color(0xFFFFD54A), Color.Transparent)),
                topLeft = Offset(w * 0.12f, line), size = Size(w * 0.76f, h * 0.02f))
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFFFFD54A), Color(0xFFFFD54A), Color.Transparent)),
                topLeft = Offset(w * 0.12f, h - line - h * 0.02f), size = Size(w * 0.76f, h * 0.02f))
        }
        Text(
            "OFFICIAL",
            color = Color.White,
            fontSize = (height.value * 0.36f).sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (height.value * 0.06f).sp,
            style = TextStyle(
                shadow = Shadow(color = Color(0xFF6B0A12), offset = Offset(0f, 1.5f), blurRadius = 0f)
            )
        )
    }
}
