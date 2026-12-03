package com.voiceludo.app.ui.voiceparty

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONObject

// ============================================================================
// Official ki report se lagi restriction (backend official_revenge_time.go) — waqt ke saath.
//   Server bhejta hai:
//     {"type":"restrict_state","restricted":true,"restricted_until":<ms | -1 = hamesha>}  (login par / lagne par / waqt badalne par)
//     {"type":"restrict_state","restricted":false}                                         (khul gayi)
//     {"type":"error","message":"...","restricted_until":<ms|-1>,"restrict_kind":"seat|chat|dp"}  (mic / chat / DP try kiya)
//   App: error par countdown wala dialog ("11:42:10 baqi"), aur room mein neeche chhoti patti jab tak restriction hai.
//   Band: mic seat, room chat / photo, DP. Private message (DM) khula rehta hai.
// ============================================================================
object RestrictStore {
    /** 0 = koi restriction nahi, -1 = hamesha (jab tak admin na khole), warna khulne ka waqt (ms) */
    var until by mutableStateOf(0L)
        private set
    /** "seat" | "chat" | "dp" — dialog dikhana hai (null = band) */
    var dialogKind by mutableStateOf<String?>(null)

    val active: Boolean get() = until == -1L || until > System.currentTimeMillis()

    // BackendClient har message par main thread par bulata hai
    fun ingest(obj: JSONObject) {
        when (obj.optString("type")) {
            "auth" -> until = 0L // naya login: server zaroorat ho to restrict_state alag se bhejta hai
            "restrict_state" -> until = if (obj.optBoolean("restricted", false)) obj.optLong("restricted_until", -1L) else 0L
            "error" -> if (obj.has("restricted_until")) {
                until = obj.optLong("restricted_until", -1L)
                dialogKind = obj.optString("restrict_kind", "chat").ifBlank { "chat" }
            }
        }
    }

    fun isRestrictError(message: String): Boolean = message.startsWith("You are restricted by Official")
}

// "11:42:10" / "2 din 03:10:05"
internal fun restrictLeftText(until: Long, now: Long): String {
    if (until == -1L) return ""
    val s = ((until - now) / 1000L).coerceAtLeast(0L)
    val d = s / 86400
    val h = (s % 86400) / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    val hms = String.format("%02d:%02d:%02d", h, m, sec)
    return if (d > 0) "${d}d $hms" else hms
}

@Composable
private fun rememberNow(): Long {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    return now
}

// Poori app mein ek jagah (MainActivity): mic / chat / DP mana hua to yeh dialog, bacha hua waqt chalta hua
@Composable
fun RestrictDialogHost() {
    val kind = RestrictStore.dialogKind ?: return
    val until = RestrictStore.until
    val now = rememberNow()
    if (until != -1L && until <= now) { // waqt khatam ho gaya
        LaunchedEffect(Unit) { RestrictStore.dialogKind = null }
        return
    }
    val what = when (kind) {
        "seat" -> "You cannot take a mic seat."
        "dp" -> "Your profile photo is disabled."
        else -> "You cannot send messages in the room."
    }
    AlertDialog(
        onDismissRequest = { RestrictStore.dialogKind = null },
        title = { Text("Restricted by Official", fontWeight = FontWeight.Black) },
        text = {
            Column {
                Text("You were reported by an Official. $what")
                Spacer(Modifier.height(12.dp))
                if (until == -1L) {
                    Text("Until an admin removes it", fontWeight = FontWeight.Black, color = Color(0xFFE0424F))
                } else {
                    Text("Time left", fontSize = 12.sp, color = Color(0xFF777777))
                    Text(restrictLeftText(until, now), fontSize = 28.sp, fontWeight = FontWeight.Black, color = Color(0xFFE0424F))
                }
                Spacer(Modifier.height(10.dp))
                Text("Mic, room chat and profile photo are locked. Private messages still work.", fontSize = 12.sp, color = Color(0xFF777777))
            }
        },
        confirmButton = { TextButton(onClick = { RestrictStore.dialogKind = null }) { Text("OK") } }
    )
}

// Room mein neeche chhoti patti: "🔒 Restricted · 11:42:10" (tap = dialog)
@Composable
fun RestrictRoomPill(modifier: Modifier = Modifier) {
    if (RestrictStore.until == 0L) return
    val now = rememberNow()
    val until = RestrictStore.until
    if (until != -1L && until <= now) return
    Row(
        modifier.clip(RoundedCornerShape(50)).background(Color(0xCC3A0A12))
            .border(1.dp, Color(0x88FF6B7A), RoundedCornerShape(50))
            .clickable { RestrictStore.dialogKind = "chat" }
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("🔒 Restricted", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.width(6.dp))
        Text(
            if (until == -1L) "until removed" else restrictLeftText(until, now),
            color = Color(0xFFFFC2C8), fontSize = 12.sp, fontWeight = FontWeight.Bold
        )
    }
}
