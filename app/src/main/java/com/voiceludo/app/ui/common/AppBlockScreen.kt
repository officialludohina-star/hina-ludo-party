package com.voiceludo.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// AppBlockScreen — poori screen wali "Update / App band" screen (chhote AlertDialog ki jagah).
// Server ne app roki (purani / modded) ya app badli hui mili — isay MainActivity dikhati hai.
// Sirf dikhne (UI) ki cheez hai; asal rok SERVER par hai (app_gate.go).
//
//   kind = "update"   -> naya version chahiye: bada Update button
//   kind = "tampered" -> app badli hui: sirf Close
//   warna (no connection) -> Retry
@Composable
fun AppBlockScreen(
    kind: String,
    message: String,
    primaryLabel: String,
    onPrimary: () -> Unit
) {
    val tampered = kind == "tampered"
    val bg = Brush.verticalGradient(
        if (tampered) listOf(Color(0xFF2A0E12), Color(0xFF14060A))
        else listOf(Color(0xFF141A3A), Color(0xFF0B0C16))
    )
    val accent = if (tampered) Color(0xFFE0384F) else Color(0xFF4B6BFF)
    val badge = when (kind) {
        "update" -> "⬆️"       // up arrow
        "tampered" -> "🚫"     // no entry
        "capture" -> "🛡️"      // VPN / capture app chal rahi (app_token.go)
        else -> "📶"           // signal
    }
    val heading = when (kind) {
        "update" -> "Update Available"
        "tampered" -> "App Not Genuine"
        "capture" -> "Secure Connection Blocked"
        else -> "Connection Lost"
    }
    val sub = when (kind) {
        "update" -> "A newer version is required to continue."
        "tampered" -> "This copy was modified."
        "capture" -> "Turn off VPN / capture apps, then tap Retry."
        else -> "Please check your internet."
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Text(badge, fontSize = 44.sp)
            }
            Spacer(Modifier.height(22.dp))
            Text(
                heading,
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                sub,
                color = Color(0xFFAAB3E6),
                fontSize = 15.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0x22FFFFFF))
                    .padding(16.dp)
            ) {
                Text(
                    message,
                    color = Color(0xFFE8EBFF),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(26.dp))
            Button(
                onClick = onPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent)
            ) {
                Text(primaryLabel, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            if (kind == "update") {
                Spacer(Modifier.height(14.dp))
                Text(
                    "Thank you for playing 💜",
                    color = Color(0xFF8D98C8),
                    fontSize = 12.sp
                )
            }
        }
    }
}
