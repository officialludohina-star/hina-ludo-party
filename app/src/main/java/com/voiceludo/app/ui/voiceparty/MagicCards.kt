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

// Room mein user card se "Magic Card" dabane par khulta hai: ab assets/magic ki images wali list (MagicCardSheet) dikhti hai.
// (Pehle yahan sirf text wali purani list thi, isliye app mein add kiye hue cards ki tasveerein dikhti hi nahi thi.)
@Composable
fun MagicCardPickerHost() {
    val target = MagicStore.targetGid ?: return
    val name = PartyStore.state?.users?.firstOrNull { it.gameId == target }?.name.orEmpty()
    MagicCardSheet(targetName = name, targetGameId = target, onDismiss = { MagicStore.close() })
}
