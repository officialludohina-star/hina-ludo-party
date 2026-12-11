package com.voiceludo.app.ui.common

import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

// ============================================================================
// Naam (stylish / unicode) aur screen ki deewar (wall) ke helpers
// ============================================================================

// Naam ki max lambai — characters (code points) mein. Server (maxNameRunes) ke barabar.
const val NAME_MAX = 24

// Naam ko code points ke hisaab se kaato. String.take(n) UTF-16 units kaat'ta hai, jis se
// 𓆩 jaise (do-unit wale) characters beech se toot kar kharab ho jate the.
fun cutNameCp(s: String, max: Int = NAME_MAX): String {
    if (s.codePointCount(0, s.length) <= max) return s
    val end = s.offsetByCodePoints(0, max)
    return s.substring(0, end)
}

// Game board par naam (reference game jaisa):
//   - Sada naam (ABC / 123, ya 1-2 dil/emoji ke saath): 7 harf tak POORA
//   - Is se lamba sada naam: pehle 4 + "…"     - Stylish naam (zyada ajeeb harf): pehle 3 + "…"
// Taake naam ke AAGE VIP / Royal hamesha nazar aayein. Harf = grapheme (❤⃝ jaise jude hue nishan toot-te nahi).
fun gameShortName(name: String): String {
    val t = name.trim()
    if (t.isEmpty()) return t
    val it = java.text.BreakIterator.getCharacterInstance()
    it.setText(t)
    val ends = ArrayList<Int>()
    var e = it.next()
    while (e != java.text.BreakIterator.DONE) { ends.add(e); e = it.next() }
    // Kitne harf "stylish" hain (kisi bhi ghair-ABC nishan wale). 1-2 dil / emoji wala chhota naam (HINA❤) sada hi mana jata hai.
    var fancy = 0
    var start = 0
    for (end in ends) {
        if (t.substring(start, end).any { c -> c.code !in 32..126 }) fancy++
        start = end
    }
    val n = ends.size
    if (n <= 7 && fancy <= 2) return t
    val keep = if (fancy == 0) 4 else 3
    if (n <= keep) return t
    return t.substring(0, ends[keep - 1]).trimEnd() + "…"
}

// Naam ek line mein poora dikhe: jagah kam ho to font apne aap chhota hota hai (minSp tak),
// kabhi "…" lagakar nahi katta. Stylish naam (@𓆩❤⃝✯͢ʜɪɴᴀ❤᭄✰) jaisa likha waisa nazar aata hai.
@Composable
fun FitNameText(
    text: String,
    color: Color,
    baseSp: Float,
    modifier: Modifier = Modifier,
    minSp: Float = 6f,
    fontWeight: FontWeight = FontWeight.Bold,
    textAlign: TextAlign = TextAlign.Center
) {
    var size by remember(text, baseSp) { mutableFloatStateOf(baseSp) }
    Text(
        text,
        color = color,
        fontSize = size.sp,
        fontWeight = fontWeight,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        textAlign = textAlign,
        modifier = modifier,
        onTextLayout = { r ->
            if (r.didOverflowWidth && size > minSp) size = (size - 0.5f).coerceAtLeast(minSp)
        }
    )
}

// Is item ko screen ke andar rakho — agar left/right deewar se bahar nikal raha ho to apne aap
// andar kheench leta hai (margin dp ka faasla chhod kar). Panel ki jagah/size ke baad bhi chalta hai.
fun Modifier.keepInsideRoot(margin: Dp = 2.dp): Modifier = composed {
    var shift by remember { mutableIntStateOf(0) }
    val mPx = with(LocalDensity.current) { margin.toPx() }
    this
        .offset { IntOffset(shift, 0) }
        .onGloballyPositioned { c ->
            val rootW = c.findRootCoordinates().size.width.toFloat()
            val b = c.boundsInRoot()
            if (b.width > rootW - 2 * mPx) return@onGloballyPositioned
            val d = when {
                b.left < mPx -> mPx - b.left
                b.right > rootW - mPx -> (rootW - mPx) - b.right
                else -> 0f
            }
            if (abs(d) > 0.5f) shift += d.roundToInt()
        }
}
