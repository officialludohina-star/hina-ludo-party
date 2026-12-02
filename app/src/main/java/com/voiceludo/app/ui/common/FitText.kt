package com.voiceludo.app.ui.common

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

// Ek line ka text jo apne dabbe (pill) se KABHI bahar nahi nikalta: chaurai kam pade to font khud chhota hota jata hai
// (maxFontSize se minFontSize tak). Coins / diamonds jaisi rakam ke liye — rakam kitni bhi badi ho, dabbe ke andar rahe.
// Shart: is Text ko chaurai ki hadd mile (Modifier.weight(1f), fillMaxWidth, ya fixed width wale dabbe ke andar).
// Jab tak sahi size na mil jaye, text draw nahi hota (ek frame) — isliye bada text pal bhar ke liye bhi bahar nahi dikhta.
@Composable
fun FitText(
    text: String,
    color: Color,
    maxFontSize: TextUnit,
    modifier: Modifier = Modifier,
    minFontSize: TextUnit = 6.sp,
    fontWeight: FontWeight? = FontWeight.Black,
    textAlign: TextAlign? = null
) {
    var fontSize by remember(text, maxFontSize) { mutableStateOf(maxFontSize) }
    var ready by remember(text, maxFontSize) { mutableStateOf(false) }
    Text(
        text = text,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        modifier = modifier.drawWithContent { if (ready) drawContent() },
        onTextLayout = { r ->
            if (r.didOverflowWidth && fontSize.value > minFontSize.value) {
                fontSize = (fontSize.value * 0.9f).coerceAtLeast(minFontSize.value).sp
            } else {
                ready = true
            }
        }
    )
}
