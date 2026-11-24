package com.voiceludo.app.ui.voiceparty

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.voiceludo.app.R
import com.voiceludo.app.audio.SoundManager

// Jab user khud mic seat par baitha ho aur apni seat (DP) par tap kare: do option —
// "Leave the mic" aur "Open my Profile". (Pehle yahan "Mic N / Mute / Leave mic" ka seedha dialog tha.)
// Look reference photo jaisa: pudina rang ka card, hari gol patti (border), gol hare icons (photo se crop kiye: mic_pop_*.png).
@Composable
fun MicSelfMenu(onLeaveMic: () -> Unit, onOpenProfile: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .padding(horizontal = 30.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF5BE9C3), Color(0xFF3E9A7E))))
                .padding(4.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFFE1FBF5))
        ) {
            MicSelfRow(R.drawable.mic_pop_leave, "Leave the mic") { SoundManager.playClick(); onLeaveMic() }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFBBDAD2)))
            MicSelfRow(R.drawable.mic_pop_profile, "Open my Profile") { SoundManager.playClick(); onOpenProfile() }
        }
    }
}

@Composable
private fun MicSelfRow(iconRes: Int, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(painterResource(iconRes), contentDescription = label, modifier = Modifier.size(46.dp))
        Spacer(Modifier.width(18.dp))
        Text(label, color = Color(0xFF428271), fontWeight = FontWeight.Black, fontSize = 19.sp, maxLines = 1)
    }
}
