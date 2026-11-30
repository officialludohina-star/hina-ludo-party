package com.voiceludo.app.ui.voiceparty

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voiceludo.app.R
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.ServerMessage

// ============================================================================
// Room ke mic seat / 3-dots menu — reference (Yalla Ludo) screenshots jaisa design:
//   1) SeatActionPopup   : owner/admin khali seat par tap kare -> Take the mic | Lock/Unlock the mic | Invite to the mic
//   2) InviteToMicDialog : "Invite to the mic" -> room mein maujood active users ki list
//   2b) SeatUserMenuDialog: owner/admin/Official mic par baithe bande par tap kare -> Remove from the mic | View profile
//   3) RoomMenuSheet     : room ke upar "..." par tap -> neeche dark sheet (Share + Room Settings icons)
// Backend: party_seat_lock / party_invite (party.go).
// ============================================================================

private val SmBg = Color(0xFFE1FAF4)
private val SmText = Color(0xFF438372)
private val SmLine = Color(0xFFBCDAD2)
private val SmEdgeTop = Color(0xFF48DDB3)
private val SmEdgeBottom = Color(0xFF3B977E)
private val SmSheet = Color(0xFF101D23)
private val SmLabel = Color(0xFFE6ECEE)

@Composable
private fun SmRow(iconRes: Int, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(70.dp)
            .clickable { SoundManager.playClick(); onClick() }
            .padding(start = 56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(painterResource(iconRes), label, Modifier.size(37.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, color = SmText, fontSize = 17.sp, fontWeight = FontWeight.Black, maxLines = 1)
    }
}

@Composable
private fun SmLineDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(SmLine))
}

// Owner/admin ne khali mic seat par tap kiya
@Composable
internal fun SeatActionPopup(
    ownerLocked: Boolean,
    onTake: () -> Unit,
    onLockToggle: () -> Unit,
    onInvite: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() }
    ) {
        // Screenshot se crop ki hui poori popup image + uske upar 3 tap zones
        Box(
            Modifier.align(BiasAlignment(0f, -0.2f)).width(282.dp).aspectRatio(564f / 438f)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
        ) {
            Image(
                painter = painterResource(if (ownerLocked) R.drawable.popup_mic_unlock else R.drawable.popup_mic_lock),
                contentDescription = null, modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds
            )
            Column(Modifier.fillMaxSize().padding(vertical = 4.dp)) {
                Box(Modifier.weight(1f).fillMaxWidth().clickable { SoundManager.playClick(); onTake() })
                Box(Modifier.weight(1f).fillMaxWidth().clickable { SoundManager.playClick(); onLockToggle() })
                Box(Modifier.weight(1f).fillMaxWidth().clickable { SoundManager.playClick(); onInvite() })
            }
        }
    }
}

// Owner/admin/Official ne mic par baithe kisi bande par tap kiya: Remove from the mic | View profile
@Composable
internal fun SeatUserMenuDialog(
    name: String,
    avatar: String,
    onProfile: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    RoomThemedDialog("Mic", onDismiss) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            AvatarImage(avatar, 44.dp)
            Spacer(Modifier.width(10.dp))
            Text(
                name, color = SmText, fontSize = 17.sp, fontWeight = FontWeight.Black,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
        }
        SmLineDivider()
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RoomDialogButton("Remove from the mic", modifier = Modifier.fillMaxWidth()) { onRemove() }
            RoomDialogButton("View profile", muted = true, modifier = Modifier.fillMaxWidth()) { onProfile() }
        }
    }
}

// "Invite to the mic": room mein jo log abhi active hain (mic par nahi baithe) unki list
@Composable
internal fun InviteToMicDialog(
    users: List<ServerMessage.PartyUser>,
    onInvite: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    RoomThemedDialog("Invite to the mic", onDismiss) {
        if (users.isEmpty()) {
            Text(
                "No active users in the room to invite.", color = SmText, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 18.dp)
            )
        } else {
            Column(Modifier.fillMaxWidth().heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
                users.forEach { u ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarImage(u.avatar, 44.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            u.name, color = SmText, fontSize = 17.sp, fontWeight = FontWeight.Black,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                        )
                        RoomDialogButton("Invite", modifier = Modifier.height(38.dp)) { onInvite(u.gameId) }
                    }
                    SmLineDivider()
                }
            }
        }
    }
}

@Composable
private fun SheetItem(iconRes: Int, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(10.dp)).clickable { SoundManager.playClick(); onClick() }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(painterResource(iconRes), label, Modifier.size(46.dp))
        Spacer(Modifier.height(6.dp))
        Text(
            label, color = SmLabel, fontSize = 13.sp, fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center, maxLines = 2
        )
    }
}

// Room ke "..." par tap: Share + Room Settings (Theme, Room Lock, Mic Mode, Message Cleanup, Upgrade, Daily Bonus, Settings)
@Composable
internal fun RoomMenuSheet(
    isOwner: Boolean,
    isAdmin: Boolean,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onTheme: () -> Unit,
    onRoomLock: () -> Unit,
    onMicMode: () -> Unit,
    onCleanup: () -> Unit,
    onUpgrade: () -> Unit,
    onDailyBonus: () -> Unit,
    onSettings: () -> Unit
) {
    BackHandler { onDismiss() }
    Box(
        Modifier.fillMaxSize().background(Color(0x66000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() }
    ) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                .background(SmSheet)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .padding(top = 18.dp, bottom = 20.dp)
        ) {
            // Upar: Share
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                SheetItem(R.drawable.rm_menu_share, "Share", Modifier.weight(1f)) { onDismiss(); onShare() }
                Spacer(Modifier.weight(3f))
            }
            Spacer(Modifier.height(12.dp))
            Image(
                painterResource(R.drawable.rm_menu_hdr_room_settings), "Room Settings",
                Modifier.width(111.dp).height(28.dp)
            )
            Spacer(Modifier.height(12.dp))
            // Jo kaam sirf owner/admin kar sakta hai, woh item unhe hi dikhta hai (guest ko nahi)
            val items = listOfNotNull(
                if (isOwner || isAdmin) Triple(R.drawable.rm_menu_theme, "Theme", onTheme) else null,
                if (isOwner) Triple(R.drawable.rm_menu_roomlock, "Room Lock", onRoomLock) else null,
                if (isOwner) Triple(R.drawable.rm_menu_micmode, "Mic Mode", onMicMode) else null,
                if (isAdmin) Triple(R.drawable.rm_menu_cleanup, "Message Cleanup", onCleanup) else null,
                if (isOwner) Triple(R.drawable.rm_menu_upgrade, "Upgrade", onUpgrade) else null,
                Triple(R.drawable.rm_menu_bonus, "Daily Bonus", onDailyBonus),
                if (isAdmin) Triple(R.drawable.rm_menu_settings, "Settings", onSettings) else null
            )
            items.chunked(4).forEach { rowItems ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.Start
                ) {
                    rowItems.forEach { (res, label, action) ->
                        SheetItem(res, label, Modifier.weight(1f)) { onDismiss(); action() }
                    }
                    repeat(4 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
