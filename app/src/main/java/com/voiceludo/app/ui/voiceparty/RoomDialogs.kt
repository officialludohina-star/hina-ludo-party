package com.voiceludo.app.ui.voiceparty

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.voiceludo.app.audio.SoundManager

// ============================================================================
// Room ke saare dialogs ek jaisa (game theme): upar hara header (title + X), neeche halka mint dabba.
// Pehle white Android AlertDialog aata tha — ab Name / Announcement / Fee / Mic permission / Kick sab yahi dikhate hain.
// ============================================================================
private val RdHeadTop: Color get() = com.voiceludo.app.ui.common.cfgColor("dg_headTop", Color(0xFF45D3A8))
private val RdHeadBottom: Color get() = com.voiceludo.app.ui.common.cfgColor("dg_headBottom", Color(0xFF2EBE96))
private val RdBody: Color get() = com.voiceludo.app.ui.common.cfgColor("dg_body", Color(0xFFE0FBF3))
private val RdField: Color get() = com.voiceludo.app.ui.common.cfgColor("dg_field", Color(0xFFC5E3DB))
private val RdFieldText: Color get() = com.voiceludo.app.ui.common.cfgColor("dg_text", Color(0xFF4A5B57))
private val RdFieldHint: Color get() = com.voiceludo.app.ui.common.cfgColor("dg_hint", Color(0xFF8FB0A6))
private val RdClose: Color get() = com.voiceludo.app.ui.common.cfgColor("dg_close", Color(0xFF0F6B55))
private val RdAccent: Color get() = com.voiceludo.app.ui.common.cfgColor("dg_accent", Color(0xFF1FA37A))

@Composable
internal fun RoomThemedDialog(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                Modifier.padding(top = 96.dp).fillMaxWidth(0.94f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.verticalGradient(listOf(RdHeadTop, RdHeadBottom)))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
            ) {
                Box(Modifier.fillMaxWidth().height(54.dp)) {
                    Text(
                        title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    Box(
                        Modifier.align(Alignment.CenterEnd).size(54.dp).clickable { SoundManager.playClick(); onDismiss() },
                        contentAlignment = Alignment.Center
                    ) { com.voiceludo.app.ui.voiceparty.GameCloseIcon(30.dp) }
                }
                Column(
                    Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp)).background(RdBody).padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) { content() }
            }
        }
    }
}

// Bada gol button: enabled = hara, warna grey (reference picture ke Save jaisa)
@Composable
internal fun RoomDialogButton(
    label: String, enabled: Boolean = true, modifier: Modifier = Modifier, muted: Boolean = false, onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val green = enabled && !muted
    Box(
        modifier.height(46.dp).clip(shape)
            .background(
                if (green) Brush.verticalGradient(listOf(com.voiceludo.app.ui.common.cfgColor("dg_okTop", Color(0xFF55DDB2)), RdAccent))
                else Brush.verticalGradient(listOf(com.voiceludo.app.ui.common.cfgColor("dg_cancelTop", Color(0xFFE2E2E2)), com.voiceludo.app.ui.common.cfgColor("dg_cancelBottom", Color(0xFFA9A9A9))))
            )
            .clickable(enabled = enabled) { SoundManager.playClick(); onClick() }
            .padding(horizontal = 26.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (green) Color.White else Color(0xFF6E6E6E), fontSize = 20.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
internal fun RoomInputDialog(
    title: String, initial: String, hint: String, maxLen: Int,
    multi: Boolean = true, numeric: Boolean = false, allowEmpty: Boolean = false,
    onDismiss: () -> Unit, onOk: (String) -> Unit
) {
    var v by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val changed = v.trim() != initial.trim()
    val canSave = changed && (allowEmpty || v.isNotBlank())
    RoomThemedDialog(title, onDismiss) {
        Box(
            Modifier.fillMaxWidth().height(if (multi) 190.dp else 64.dp)
                .clip(RoundedCornerShape(10.dp)).background(RdField).padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            if (v.isEmpty()) Text(hint, color = RdFieldHint, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            BasicTextField(
                value = v, onValueChange = { v = if (it.length <= maxLen) it else it.take(maxLen) }, // lamba paste radd nahi, limit tak kat kar
                singleLine = !multi,
                textStyle = TextStyle(color = RdFieldText, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                cursorBrush = SolidColor(RdFieldText),
                keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
                modifier = (if (multi) Modifier.fillMaxSize() else Modifier.fillMaxWidth().align(Alignment.CenterStart)).focusRequester(focus)
            )
            if (multi) {
                Text(
                    "${v.length}/$maxLen", color = Color(0xFF9CBBB1), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        RoomDialogButton("Save", enabled = canSave) { onOk(v.trim()) }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
internal fun RoomConfirmDialog(title: String, text: String, okLabel: String, onDismiss: () -> Unit, onOk: () -> Unit) {
    RoomThemedDialog(title, onDismiss) {
        IconText(text, color = RdFieldText, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 8.dp))
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
            RoomDialogButton("Cancel", muted = true, modifier = Modifier.width(120.dp)) { onDismiss() }
            RoomDialogButton(okLabel, modifier = Modifier.width(120.dp)) { onOk() }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
internal fun RoomChoiceDialog(
    title: String, options: List<Pair<String, String>>, selected: String?,
    onPick: (String) -> Unit, onDismiss: () -> Unit
) {
    RoomThemedDialog(title, onDismiss) {
        options.forEach { (key, label) ->
            Row(
                Modifier.fillMaxWidth().clickable { SoundManager.playClick(); onPick(key) }.padding(vertical = 13.dp, horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (key == selected) "\u25C9" else "\u25CB", fontSize = 22.sp, color = RdAccent)
                Spacer(Modifier.width(12.dp))
                Text(label, fontSize = 18.sp, fontWeight = FontWeight.Black, color = RdFieldText)
            }
        }
    }
}
