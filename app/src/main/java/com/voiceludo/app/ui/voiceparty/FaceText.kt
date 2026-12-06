package com.voiceludo.app.ui.voiceparty

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

// ============================================================================
// Apni banayi hui Faces (assets/dmstk/face/faceN.png) — phone ke emoji ki tarah TEXT KE ANDAR.
//   Message mein face ek token hota hai: "[[VPSTK|face|face12]]" (Faces sheet se). Room aur DM dono mein:
//   - bhejne se pehle message box mein asli PNG nazar aati hai (phone wala emoji nahi) — FaceFieldTransformation + FaceFieldOverlay
//   - chat mein token ki jagah wahi PNG, likhe hue alfaaz ke beech — appendWithFaces / FaceInlineText
//   Token kabhi bhi kachcha text ("[[VPSTK|...") ban kar nazar nahi aata.
// ============================================================================

internal val FaceTokenRe = Regex("\\[\\[VPSTK\\|face\\|(face\\d{1,3})\\]\\]")

// Message box mein har face ki jagah ek khali (transparent) full-width jagah; upar se PNG draw hoti hai
private const val FACE_SLOT = "　"

private fun faceUrl(name: String) = DmSticker.Ref("face", name).url

internal fun hasFaces(text: String): Boolean = text.contains("[[VPSTK|face|")

// Message ki lambai jaise DIKHTI hai: har face sirf 1 harf (token kitna bhi lamba ho).
// Is liye ek message mein jitni marzi faces — hadd sirf likhe hue harfon par (room 300, DM 500) + asal lambai ki
// hifazati hadd (ROOM_CHAT_RAW_MAX / DM_CHAT_RAW_MAX, ~300 faces). Server bhi yahi ginti karta hai (chat_tokens.go).
internal fun faceVisibleLength(text: String): Int {
    var n = text.length
    for (m in FaceTokenRe.findAll(text)) n -= (m.range.last + 1 - m.range.first) - 1
    return n
}

// Message mein sirf faces hain (koi likha hua lafz nahi)? Aisa message faces ko thoda bara dikhata hai.
internal fun onlyFaces(text: String): Boolean = hasFaces(text) && FaceTokenRe.replace(text, "").isBlank()

internal const val ROOM_CHAT_MAX = 300
internal const val ROOM_CHAT_RAW_MAX = 7000
internal const val DM_CHAT_RAW_MAX = 9000

// Naya text hadd ke andar hai? (dikhne wale harf <= maxVisible aur asal lambai <= maxRaw)
internal fun fitsChat(text: String, maxVisible: Int, maxRaw: Int): Boolean =
    text.length <= maxRaw && faceVisibleLength(text) <= maxVisible

// Lamba paste: poora radd karne ke bajaye hadd tak kaat do (face token beech se nahi katta, emoji ka aadha hissa nahi).
internal fun clipChat(text: String, maxVisible: Int, maxRaw: Int): String {
    if (fitsChat(text, maxVisible, maxRaw)) return text
    var lo = 0
    var hi = minOf(text.length, maxRaw)
    while (lo < hi) { // sabse bada prefix jo hadd mein aaye
        val mid = (lo + hi + 1) / 2
        if (fitsChat(text.substring(0, mid), maxVisible, maxRaw)) lo = mid else hi = mid - 1
    }
    var n = lo
    for (m in FaceTokenRe.findAll(text)) if (m.range.first < n && n <= m.range.last) { n = m.range.first; break }
    if (n > 0 && Character.isHighSurrogate(text[n - 1])) n--
    while (n > 0 && !fitsChat(text.substring(0, n), maxVisible, maxRaw)) n--
    return text.substring(0, n)
}

// Plain text jagah (toast / list / reply ka quote bhejte waqt): face -> "[Emoji]"
internal fun facesToPlain(text: String): String = FaceTokenRe.replace(text, "[Emoji]")

// AnnotatedString mein text jodo — face token ki jagah inline PNG. inline map mein PNG ka content bhar deta hai.
internal fun AnnotatedString.Builder.appendWithFaces(
    text: String, inline: MutableMap<String, InlineTextContent>, faceSize: TextUnit
) {
    var last = 0
    for (m in FaceTokenRe.findAll(text)) {
        append(text.substring(last, m.range.first))
        val name = m.groupValues[1]
        val id = "vpface_$name"
        appendInlineContent(id, "￼")
        if (id !in inline) {
            inline[id] = InlineTextContent(Placeholder(faceSize, faceSize, PlaceholderVerticalAlign.TextCenter)) {
                coil.compose.AsyncImage(
                    model = faceUrl(name), contentDescription = null, contentScale = ContentScale.Fit,
                    modifier = Modifier.size(with(LocalDensity.current) { faceSize.toDp() })
                )
            }
        }
        last = m.range.last + 1
    }
    append(text.substring(last))
}

// Seedha text + faces (DM bubble, reply quote waghaira)
@Composable
internal fun FaceInlineText(
    text: String, color: Color, fontSize: TextUnit, modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null, maxLines: Int = Int.MAX_VALUE, style: TextStyle = TextStyle.Default,
    faceSize: TextUnit = (fontSize.value * 1.45f).sp
) {
    if (!hasFaces(text)) {
        Text(text, color = color, fontSize = fontSize, fontWeight = fontWeight, maxLines = maxLines, overflow = TextOverflow.Ellipsis, style = style, modifier = modifier)
        return
    }
    val built = remember(text, faceSize) {
        val inline = HashMap<String, InlineTextContent>()
        val ann = buildAnnotatedString { appendWithFaces(text, inline, faceSize) }
        ann to inline
    }
    Text(
        built.first, color = color, fontSize = fontSize, fontWeight = fontWeight, maxLines = maxLines,
        overflow = TextOverflow.Ellipsis, style = style, inlineContent = built.second, modifier = modifier
    )
}

// ---- Message box (BasicTextField) ----
// Token ki jagah ek transparent FACE_SLOT; asal raw text (token) wahi rehta hai, sirf dikhawa badalta hai.
internal class FaceFieldTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val ms = FaceTokenRe.findAll(raw).toList()
        if (ms.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val starts = IntArray(ms.size) { ms[it].range.first }
        val ends = IntArray(ms.size) { ms[it].range.last + 1 }
        val outStarts = IntArray(ms.size)
        val out = buildAnnotatedString {
            var last = 0
            for (i in ms.indices) {
                append(raw.substring(last, starts[i]))
                outStarts[i] = length
                pushStyle(SpanStyle(color = Color.Transparent))
                append(FACE_SLOT)
                pop()
                last = ends[i]
            }
            append(raw.substring(last))
        }
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                var shift = 0
                for (i in ms.indices) {
                    if (offset <= starts[i]) break
                    if (offset < ends[i]) return outStarts[i] + 1
                    shift += 1 - (ends[i] - starts[i])
                }
                return (offset + shift).coerceIn(0, out.length)
            }
            override fun transformedToOriginal(offset: Int): Int {
                var shift = 0
                for (i in ms.indices) {
                    if (offset <= outStarts[i]) break
                    shift += (ends[i] - starts[i]) - 1
                }
                return (offset + shift).coerceIn(0, raw.length)
            }
        }
        return TransformedText(out, mapping)
    }
}

// Transformed text mein har face ki jagah (offset) + naam
private fun faceSlots(raw: String): List<Pair<Int, String>> {
    val res = ArrayList<Pair<Int, String>>()
    var shift = 0
    for (m in FaceTokenRe.findAll(raw)) {
        res.add((m.range.first - shift) to m.groupValues[1])
        shift += (m.range.last + 1 - m.range.first) - 1
    }
    return res
}

// BasicTextField ke decorationBox mein innerTextField ke SAATH (usi Box mein, bina padding) rakho.
// layout = BasicTextField ka onTextLayout. Field khud scroll na kare (singleLine = false, maxLines nahi) —
// lambi line ho to bahar wala verticalScroll sambhalta hai, warna PNG apni jagah se khisak jati.
@Composable
internal fun FaceFieldOverlay(raw: String, layout: TextLayoutResult?) {
    if (layout == null || !hasFaces(raw)) return
    val slots = remember(raw) { faceSlots(raw) }
    val density = LocalDensity.current
    val len = layout.layoutInput.text.length
    for ((off, name) in slots) {
        if (off >= len) continue // layout abhi purane text ka hai (ek frame), agle frame theek
        val box = layout.getBoundingBox(off)
        val line = layout.getLineForOffset(off)
        val lineH = layout.getLineBottom(line) - layout.getLineTop(line)
        val sizePx = minOf(lineH * 0.92f, maxOf(box.width, lineH * 0.8f) * 1.15f)
        val cx = box.left + box.width / 2f
        val cy = (layout.getLineTop(line) + layout.getLineBottom(line)) / 2f
        Box(
            Modifier.offset { IntOffset((cx - sizePx / 2f).toInt(), (cy - sizePx / 2f).toInt()) }
                .size(with(density) { sizePx.toDp() })
        ) {
            coil.compose.AsyncImage(model = faceUrl(name), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(with(density) { sizePx.toDp() }))
        }
    }
}
