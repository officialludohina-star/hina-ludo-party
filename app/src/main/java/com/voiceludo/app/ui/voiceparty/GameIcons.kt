package com.voiceludo.app.ui.voiceparty

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.voiceludo.app.R

// ============================================================================
// Game ke apne icons (PNG) — banaye hue / emoji / "✕" akshar ki jagah.
//   GameCloseIcon  = pf_close.png (profile wala sabz X) — har dialog / sheet ka band button
//   GameGemIcon    = pf_diamond.png (home / profile wala neela heera)
//   GameCoinIcon   = assets/img/coin-v.png (home wala sunehri V coin)
//   IconText       = Text jaisa hi; likhai mein 💎 / 🪙 ho to us ki jagah game ka heera / coin
// ============================================================================

@Composable
fun GameCloseIcon(size: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.pf_close), contentDescription = "Close", modifier = modifier.size(size), contentScale = ContentScale.Fit)
}

@Composable
fun GameGemIcon(size: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.pf_diamond), contentDescription = null, modifier = modifier.size(size), contentScale = ContentScale.Fit)
}

@Composable
fun GameCoinIcon(size: Dp, modifier: Modifier = Modifier) {
    com.voiceludo.app.ui.common.AsyncImage(model = com.voiceludo.app.ui.ludo.COIN_ICON, contentDescription = null, modifier = modifier.size(size), contentScale = ContentScale.Fit)
}

private const val GEM_EMOJI = "💎"
private const val COIN_EMOJI = "🪙"

@Composable
fun IconText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    lineHeight: TextUnit = TextUnit.Unspecified,
    style: TextStyle = TextStyle.Default
) {
    if (!text.contains(GEM_EMOJI) && !text.contains(COIN_EMOJI)) {
        Text(text, modifier, color = color, fontSize = fontSize, fontWeight = fontWeight, textAlign = textAlign,
            maxLines = maxLines, overflow = overflow, lineHeight = lineHeight, style = style)
        return
    }
    val s = buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith(GEM_EMOJI, i) -> { appendInlineContent("gem", "[d]"); i += GEM_EMOJI.length }
                text.startsWith(COIN_EMOJI, i) -> { appendInlineContent("coin", "[c]"); i += COIN_EMOJI.length }
                else -> { append(text[i]); i++ }
            }
        }
    }
    val ph = Placeholder(1.15.em, 1.15.em, PlaceholderVerticalAlign.TextCenter)
    val inline = mapOf(
        "gem" to InlineTextContent(ph) {
            Image(painterResource(R.drawable.pf_diamond), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        },
        "coin" to InlineTextContent(ph) {
            com.voiceludo.app.ui.common.AsyncImage(model = com.voiceludo.app.ui.ludo.COIN_ICON, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
    )
    Text(s, modifier, color = color, fontSize = if (fontSize == TextUnit.Unspecified) 14.sp else fontSize, fontWeight = fontWeight,
        textAlign = textAlign, maxLines = maxLines, overflow = overflow, lineHeight = lineHeight, style = style, inlineContent = inline)
}
