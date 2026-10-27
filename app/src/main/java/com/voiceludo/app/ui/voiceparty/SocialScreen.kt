package com.voiceludo.app.ui.voiceparty

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.voiceludo.app.audio.SoundManager

// ============================================================================
// Social screen (bottom nav ka "Social" button) — friends / messages.
//
//   Tabs: Facebook Friends | Game Friends | Messages | Recent
//
// Abhi backend mein dost (friends) ka system nahi hai, isliye friends/recent tabs khali
// ("No friends" / "No records") dikhte hain; Messages tab mein System / Activity /
// Friend Requests ki rows hain. Upar wala search box aur "+" button Search screen
// (numeric ID se user/room dhoondna) kholte hain.
// ============================================================================

private val SoBgTop = Color(0xFF14574C)
private val SoBody = Color(0xFF1F8A6A)
private val SoTabOn = Color(0xFF22B488)
private val SoTabOff = Color(0xFF1A6E58)
private val SoEmptyText = Color(0xFF166B53)

@Composable
private fun SoPeopleIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        // peechhe wala (chhota)
        drawCircle(color, radius = w * 0.13f, center = Offset(w * 0.66f, w * 0.36f))
        drawArc(
            color, startAngle = 180f, sweepAngle = 180f, useCenter = true,
            topLeft = Offset(w * 0.44f, w * 0.52f), size = androidx.compose.ui.geometry.Size(w * 0.46f, w * 0.5f)
        )
        // aage wala (bada)
        drawCircle(color, radius = w * 0.18f, center = Offset(w * 0.34f, w * 0.34f))
        drawArc(
            color, startAngle = 180f, sweepAngle = 180f, useCenter = true,
            topLeft = Offset(w * 0.06f, w * 0.52f), size = androidx.compose.ui.geometry.Size(w * 0.56f, w * 0.62f)
        )
    }
}

@Composable
private fun SoPlusIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val sw = w * 0.14f
        drawLine(color, Offset(w * 0.2f, w * 0.5f), Offset(w * 0.8f, w * 0.5f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.5f, w * 0.2f), Offset(w * 0.5f, w * 0.8f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun SoSearchIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        drawCircle(color, radius = w * 0.28f, center = Offset(w * 0.42f, w * 0.42f), style = Stroke(w * 0.1f))
        drawLine(color, Offset(w * 0.63f, w * 0.63f), Offset(w * 0.88f, w * 0.88f), strokeWidth = w * 0.1f, cap = StrokeCap.Round)
    }
}

@Composable
fun SocialScreen(navController: NavController) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf("Game Friends") }

    val openSearch = {
        SoundManager.playClick()
        navController.navigate("vp_search") { launchSingleTop = true }
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(SoBgTop, SoBody)))) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            // ---- Search box + "+" ----
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1B6E58)).border(1.dp, Color(0xFF2FA383), RoundedCornerShape(12.dp))
                        .clickable { openSearch() }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SoSearchIcon(24.dp, Color(0xFF3CC9A2))
                    Spacer(Modifier.width(8.dp))
                    Text("Search friends or group chats", color = Color(0xFF3CC9A2), fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(width = 62.dp, height = 48.dp).clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1B6E58)).border(1.dp, Color(0xFF2FA383), RoundedCornerShape(12.dp))
                        .clickable { openSearch() },
                    contentAlignment = Alignment.Center
                ) { SoPlusIcon(30.dp, Color(0xFF7CF0CD)) }
            }

            // ---- Tabs ----
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).height(56.dp)) {
                listOf("Facebook Friends", "Game Friends", "Messages", "Recent").forEach { t ->
                    val sel = tab == t
                    Box(
                        Modifier.weight(1f).fillMaxHeight()
                            .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                            .background(if (sel) SoTabOn else SoTabOff)
                            .clickable { SoundManager.playClick(); tab = t },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            t.replace(" ", "\n"),
                            color = if (sel) Color.White else Color(0xFF5BD9B3),
                            fontSize = 15.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
                            lineHeight = 17.sp
                        )
                    }
                }
            }

            // ---- Content ----
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 4.dp)
                    .clip(RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp))
                    .background(Color(0xFF218B6C))
            ) {
                when (tab) {
                    "Messages" -> SoMessages(onToast = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() })
                    "Recent" -> SoEmpty("No records")
                    else -> SoEmpty("No friends")
                }
            }

            // ---- Bottom nav (Social active) ----
            LobbyBottomNav(active = "navSocial", onSelect = { key ->
                when (key) {
                    "navChat" -> {
                        if (!navController.popBackStack("vp_party", false)) {
                            navController.navigate("vp_party") {
                                popUpTo("vp_social") { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }
                    else -> {
                        // Events / Battle -> home par wapas
                        if (!navController.popBackStack("vp_home", false)) {
                            navController.popBackStack()
                        }
                    }
                }
            })
        }
    }
}

@Composable
private fun SoEmpty(text: String) {
    Column(
        Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        SoPeopleIcon(120.dp, SoEmptyText)
        Spacer(Modifier.height(10.dp))
        Text(text, color = SoEmptyText, fontSize = 30.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun SoMessages(onToast: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SoMessageRow("\uD83D\uDD14", Color(0xFFFFC21A), "System", PARTY_WELCOME_TEXT) { onToast("No new system messages.") }
        SoMessageRow("\uD83C\uDF81", Color(0xFFF2874B), "Activity", "No new activity.") { onToast("No new activity.") }
        SoMessageRow("\uD83D\uDC65", Color(0xFF2D9CFF), "Friend Requests", "") { onToast("No new friend requests.") }
    }
}

@Composable
private fun SoMessageRow(emoji: String, iconBg: Color, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF2FB88C), Color(0xFF1F9473))))
            .border(1.dp, Color(0xFF52D6AC), RoundedCornerShape(8.dp))
            .clickable { SoundManager.playClick(); onClick() }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(54.dp).clip(CircleShape).background(iconBg), contentAlignment = Alignment.Center) {
            Text(emoji, fontSize = 28.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = Color(0xFFD3F7E9), fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
