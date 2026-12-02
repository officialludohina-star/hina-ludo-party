package com.voiceludo.app.ui.voiceparty

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage

// Magic Card: room mein kisi user ki DP par tap -> Magic Card -> card chuno -> us user ki mic seat par lagega.
// Server (party_magic.go) diamonds katta hai, card ki list aur qeemat bhi wahi bhejta hai.
object MagicStore {
    var targetGid by mutableStateOf<Long?>(null)
        private set
    var cards by mutableStateOf<List<ServerMessage.MagicCardItem>>(emptyList())
        internal set

    fun open(gid: Long) {
        targetGid = gid
        BackendClient.magicList()
    }

    fun close() {
        targetGid = null
    }
}

@Composable
fun MagicCardPickerHost() {
    val target = MagicStore.targetGid ?: return
    DisposableEffect(target) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            if (m is ServerMessage.MagicList) main.post { MagicStore.cards = m.cards }
        }
        BackendClient.addListener(l)
        onDispose { BackendClient.removeListener(l) }
    }
    val cards = MagicStore.cards
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000)).clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null
        ) { MagicStore.close() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth(0.9f)
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF2B1B5A), Color(0xFF14103A))))
                .border(1.dp, Color(0x66FFC107), RoundedCornerShape(18.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .padding(16.dp)
        ) {
            Text("Magic Card", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(4.dp))
            Text("Card chuno, diamonds katenge aur card us user ki mic seat par lag jayega.", color = Color(0xFFB8B8D8), fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            if (cards.isEmpty()) {
                Text("Cards load ho rahe hain...", color = Color(0xFFE0D6FF), fontSize = 13.sp)
            } else {
                LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(cards) { card ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x22FFFFFF)).padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(card.id.uppercase(), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text("${card.price} diamonds", color = Color(0xFFFFC107), fontSize = 13.sp, fontWeight = FontWeight.Black)
                            Spacer(Modifier.width(10.dp))
                            Box(
                                Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFC107))
                                    .clickable {
                                        val gid = target
                                        BackendClient.magicUse(card.id, gid)
                                        MagicStore.close()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text("Lagao", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }
    }
}
