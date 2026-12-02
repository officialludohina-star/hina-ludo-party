package com.voiceludo.app.ui.voiceparty

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.HTTP_BASE
import com.voiceludo.app.net.ServerListener
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.ui.common.AsyncImage

// Room Themes (backend party_theme.go): owner diamonds se theme kharidta hai aur room mein lagata hai.
// Admin sirf dekh sakta hai. Price / unlock server se aata hai; kharidna aur lagana bhi server check karta hai.
@Composable
fun RoomThemeOverlay(onClose: () -> Unit) {
    val context = LocalContext.current
    var data by remember { mutableStateOf<ServerMessage.PartyThemes?>(null) }
    var buy by remember { mutableStateOf<ServerMessage.PartyThemeInfo?>(null) }

    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        val l: ServerListener = { msg -> if (msg is ServerMessage.PartyThemes) main.post { data = msg } }
        BackendClient.addListener(l)
        BackendClient.partyThemes()
        onDispose { BackendClient.removeListener(l) }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1B6B55), Color(0xFF0E4A3E))))) {
            Box(Modifier.fillMaxWidth().padding(top = 34.dp, bottom = 6.dp, start = 12.dp, end = 12.dp)) {
                Text(
                    "Room Themes", color = Color(0xFF7DF0AE), fontSize = 24.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.Center)
                )
                Text(
                    "\u2715", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.CenterEnd).clickable { onClose() }.padding(6.dp)
                )
            }
            val d = data
            when {
                d == null -> Text("Loading...", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(20.dp))
                d.themes.isEmpty() -> Text("No themes yet. Please check back soon.", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(20.dp))
                else -> {
                    Text(
                        "\uD83D\uDC8E ${com.voiceludo.app.ui.ludo.formatCoins(BackendClient.diamonds)}" + if (d.canManage) "" else if (d.canSet) "   \u2022   You can change the theme (only the room owner can buy themes)" else "   \u2022   View only (only the room owner can buy or change themes)",
                        color = Color(0xFFFFE08A), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(d.themes, key = { it.id }) { t ->
                            val inUse = d.current == t.id
                            val label = when {
                                inUse -> "In use \u2022 tap to remove"
                                t.owned -> "Apply"
                                t.price <= 0 -> "Apply"
                                else -> "\uD83D\uDC8E ${t.price}"
                            }
                            ThemeCard(t, label, inUse, d.canSet) {
                                when {
                                    !d.canSet -> Toast.makeText(context, "Only the room owner can buy or change themes", Toast.LENGTH_SHORT).show()
                                    inUse -> { BackendClient.partyThemeSet(""); onClose() }
                                    t.owned || t.price <= 0 -> { BackendClient.partyThemeSet(t.id); onClose() }
                                    !d.canManage -> Toast.makeText(context, "Only the room owner can buy themes", Toast.LENGTH_SHORT).show()
                                    else -> buy = t
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val b = buy
    if (b != null) {
        AlertDialog(
            onDismissRequest = { buy = null },
            title = { Text("Buy theme?") },
            text = { Text("Unlock \"${b.name}\" for ${b.price} diamonds? It will be unlocked for your room.") },
            confirmButton = {
                TextButton(onClick = {
                    buy = null
                    if (BackendClient.diamonds < b.price) {
                        Toast.makeText(context, "Not enough diamonds", Toast.LENGTH_SHORT).show()
                    } else {
                        BackendClient.partyThemeBuy(b.id) // diamonds server katta hai; phir list wapas aati hai (owned)
                    }
                }) { Text("Buy") }
            },
            dismissButton = { TextButton(onClick = { buy = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ThemeCard(t: ServerMessage.PartyThemeInfo, label: String, inUse: Boolean, canManage: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().aspectRatio(0.58f).clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0A3329)).clickable { onClick() }
    ) {
        AsyncImage(
            model = if (t.image.startsWith("/")) HTTP_BASE + t.image else t.image,
            contentDescription = t.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(t.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1)
            val owned = t.owned || t.price <= 0
            Text(
                if (!canManage) (if (owned) "Unlocked" else "\uD83D\uDC8E ${t.price}") else label,
                color = if (inUse) Color(0xFF7DF0AE) else if (owned || !canManage) Color.White else Color(0xFFFFE08A),
                fontSize = 13.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 1
            )
        }
    }
}
