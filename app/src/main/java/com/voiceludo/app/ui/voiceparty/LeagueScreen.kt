package com.voiceludo.app.ui.voiceparty

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.voiceludo.app.R
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.LeagueStore
import com.voiceludo.app.ui.common.safePop
import com.voiceludo.app.ui.ludo.formatCoins

// League: Bronze -> Silver -> Gold -> Platinum -> Diamond -> Legend
val LeagueNames = listOf("BRONZE", "SILVER", "GOLD", "PLATINUM", "DIAMOND", "LEGEND")
private val LeagueCups = intArrayOf(
    R.drawable.lg_cup_0, R.drawable.lg_cup_1, R.drawable.lg_cup_2,
    R.drawable.lg_cup_3, R.drawable.lg_cup_4, R.drawable.lg_cup_5
)

// Rank 1, 2, 3, 4-10 (Legend: 11-40 par sirf star) ke diamonds
private val LeagueRewardTable = listOf(
    listOf("200", "100", "50", "25"),
    listOf("400", "200", "100", "50"),
    listOf("1000", "500", "250", "100"),
    listOf("1600", "800", "400", "200"),
    listOf("3200", "1600", "800", "400"),
    listOf("5000", "2500", "1300", "600", "-")
)
private val LegendStars = listOf("4", "3", "2", "1", "1")

@Composable
fun LeagueCup(league: Int, modifier: Modifier = Modifier) {
    Image(painterResource(LeagueCups[league.coerceIn(0, 5)]), LeagueNames[league.coerceIn(0, 5)], modifier, contentScale = ContentScale.Fit)
}

@Composable
private fun GoldText(text: String, size: Int, modifier: Modifier = Modifier) {
    Text(
        text, modifier = modifier,
        style = TextStyle(
            color = Color(0xFFFFD34D), fontSize = size.sp, fontWeight = FontWeight.Black,
            shadow = Shadow(Color(0xFF7A3E00), Offset(0f, 5f), 3f)
        ),
        maxLines = 1
    )
}

private fun leagueTimeLeft(endsAt: Long): String {
    val ms = (endsAt - System.currentTimeMillis()).coerceAtLeast(0)
    val d = ms / 86_400_000L
    val h = (ms % 86_400_000L) / 3_600_000L
    return "${d}Days ${h}Hrs"
}

// ---- Lobby plates: League (cup + No.) aur Rank (globe + No.) ----
@Composable
fun LeaguePlate(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.aspectRatio(353f / 98f).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() }
    ) {
        Image(painterResource(R.drawable.lg_plate_league), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
        LeagueCup(LeagueStore.league, Modifier.align(Alignment.CenterStart).padding(start = 2.dp).size(44.dp))
        Text(
            "League", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 4.dp, bottom = 0.dp),
            style = TextStyle(shadow = Shadow(Color.Black, Offset(0f, 2f), 3f))
        )
        Text(
            if (LeagueStore.rank > 0) "No.${LeagueStore.rank}" else "No.--",
            // Chhota number (reference photo jaisa) — pehle 20sp tha jo bahut bara lagta tha
            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.Center)
        )
    }
}

@Composable
fun RankPlate(modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    Box(
        modifier.aspectRatio(353f / 98f).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() }
    ) {
        Image(painterResource(R.drawable.lg_plate_rank), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
        Text(
            if (LeagueStore.globalRank > 0) "No.${LeagueStore.globalRank}" else "No.1000+",
            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black,
            modifier = Modifier.align(Alignment.Center).padding(end = 24.dp)
        )
    }
}

// ---- League screen ----
@Composable
fun LeagueScreen(navController: NavController) {
    var showDivisions by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { LeagueStore.refresh(); LeagueStore.openList(-1) }
    val shownLeague = LeagueStore.listLeague
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF145A45), Color(0xFF0D3F31), Color(0xFF082A21))))) {
    StoreAmbient()
    Column(Modifier.fillMaxSize()) {
        // Title bar
        Box(Modifier.fillMaxWidth().height(84.dp + 24.dp)) {
            Image(painterResource(R.drawable.lg_title_bg), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().height(84.dp).padding(horizontal = 10.dp).padding(top = 28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painterResource(R.drawable.lg_help), "Help",
                    Modifier.size(26.dp).clickable { SoundManager.playClick(); showDivisions = true }
                )
                Text(
                    "League", color = Color(0xFF6BF0B4), fontSize = 28.sp, fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                )
                Image(
                    painterResource(R.drawable.lg_close), "Close",
                    Modifier.size(28.dp).clickable { SoundManager.playClick(); navController.safePop() }
                )
            }
        }
        // Banner: cup, naam + stars, season timer, VIEW ALL DIVISIONS
        Box(Modifier.fillMaxWidth().height(77.dp)) {
            Image(painterResource(R.drawable.lg_banner_bg), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
            LeagueCup(shownLeague, Modifier.align(Alignment.CenterStart).padding(start = 6.dp).size(width = 76.dp, height = 60.dp))
            Column(Modifier.align(Alignment.CenterStart).padding(start = 92.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GoldText(LeagueNames[shownLeague.coerceIn(0, 5)], 22)
                    if (shownLeague == 5) {
                        Spacer(Modifier.width(6.dp))
                        Image(painterResource(R.drawable.lg_star), null, Modifier.size(15.dp))
                        Text("${LeagueStore.stars}", color = Color(0xFFFFD34D), fontSize = 15.sp, fontWeight = FontWeight.Black)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Column(
                    Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFF1E3F9E)).padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Season ends in", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(leagueTimeLeft(LeagueStore.endsAt), color = Color(0xFFB9D7FF), fontSize = 12.sp, fontWeight = FontWeight.Black)
                }
            }
            Image(
                painterResource(R.drawable.lg_viewall), "View all divisions",
                Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).size(width = 73.dp, height = 38.dp)
                    .clickable { SoundManager.playClick(); showDivisions = true }
            )
        }
        // Rank / Name / Earnings
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text("RANK", color = Color(0xB3FFE27A), fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp, textAlign = TextAlign.Center, modifier = Modifier.width(60.dp))
            Text("NAME", color = Color(0xB3FFE27A), fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Text("EARNINGS", color = Color(0xB3FFE27A), fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp, textAlign = TextAlign.Center, modifier = Modifier.width(110.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (!LeagueStore.listLoaded) {
                Text("Loading...", color = Color(0xCCE6FFF5), fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
            }
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(LeagueStore.rows, key = { it.gameId }) { r -> LeagueRowItem(r, navController) }
                item { Spacer(Modifier.height(4.dp)) }
            }
        }
        LeagueMeRow()
    }
    }
    if (showDivisions) DivisionsDialog { showDivisions = false }
}

// Top 3: game ka saaf medal (gs_medal_1..3, bina crop ke dabbe) + upar number
@Composable
internal fun RankMedal(rank: Int, height: androidx.compose.ui.unit.Dp) {
    val res = when (rank) { 1 -> R.drawable.gs_medal_1; 2 -> R.drawable.gs_medal_2; else -> R.drawable.gs_medal_3 }
    Box(contentAlignment = Alignment.Center) {
        Image(painterResource(res), "Rank $rank", Modifier.height(height), contentScale = ContentScale.Fit)
        Text(
            "$rank", color = Color.White, fontSize = (height.value * 0.3f).sp, fontWeight = FontWeight.Black,
            modifier = Modifier.padding(top = height * 0.3f),
            style = TextStyle(shadow = Shadow(Color(0xAA000000), Offset(0f, 2f), 4f))
        )
    }
}

@Composable
private fun LeagueRowItem(r: LeagueStore.Row, navController: NavController) {
    // Asli card: sheesha jaisa gehra card, top 3 par sona / chandi / kaansa ki halki chamak + kinari, saaya
    val tint = when (r.rank) {
        1 -> listOf(Color(0x66FFD54A), Color(0x1AFFD54A)); 2 -> listOf(Color(0x5CCFE3F5), Color(0x14CFE3F5)); 3 -> listOf(Color(0x5CE08A4A), Color(0x14E08A4A))
        else -> listOf(Color(0x24FFFFFF), Color(0x10FFFFFF))
    }
    val edge = when (r.rank) { 1 -> Color(0xAAFFE27A); 2 -> Color(0x99E3F0FF); 3 -> Color(0x99F0A86A); else -> Color(0x33FFFFFF) }
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().height(58.dp).shadow(4.dp, shape).clip(shape)
            .background(Brush.horizontalGradient(tint))
            .border(1.dp, edge, shape)
            .clickable(enabled = !r.bot) { navController.openUserProfile(r.gameId, r.name, r.avatar, r.royal, "") },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(60.dp), contentAlignment = Alignment.Center) {
            if (r.rank in 1..3) RankMedal(r.rank, 46.dp)
            else Box(
                Modifier.size(34.dp).clip(CircleShape).background(Color(0x33000000)).border(1.dp, Color(0x33FFFFFF), CircleShape),
                contentAlignment = Alignment.Center
            ) { Text("${r.rank}", color = Color(0xE6FFFFFF), fontSize = if (r.rank >= 100) 12.sp else 15.sp, fontWeight = FontWeight.Black) }
        }
        Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
            val photo = frameFitPhoto(r.frame, 40.dp, 46.dp)
            Box(Modifier.size(photo).clip(CircleShape)) { AvatarImage(r.avatar, photo) }
            if (r.frame.isNotBlank()) FrameOverlay(r.frame, photo)
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    r.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                if (r.royal in 1..5) { Spacer(Modifier.width(4.dp)); RoyalCrown(r.royal, 18.dp) }
            }
            if (r.flagIcon.isNotBlank()) Text(r.flagIcon, fontSize = 14.sp)
        }
        Row(Modifier.width(110.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.pf_coin), null, Modifier.size(22.dp))
            Spacer(Modifier.width(4.dp))
            Text(formatCoins(r.coins), color = Color(0xFFFFE27A), fontSize = 16.sp, fontWeight = FontWeight.Black, maxLines = 1,
                style = TextStyle(shadow = Shadow(Color(0x88000000), Offset(0f, 1f), 3f)))
        }
    }
}

// Neeche chipka hua meri apni row (peela)
@Composable
private fun LeagueMeRow() {
    Row(
        Modifier.fillMaxWidth().height(62.dp).shadow(10.dp)
            .background(Brush.verticalGradient(listOf(Color(0xFFFFE27A), Color(0xFFF5B800), Color(0xFFE0A100))))
            .drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(listOf(Color(0x55FFFFFF), Color(0x00FFFFFF)), endY = size.height * 0.45f))
                drawRect(Color(0xCCFFF6D0), size = androidx.compose.ui.geometry.Size(size.width, 1.5.dp.toPx()))
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(70.dp), contentAlignment = Alignment.Center) {
            if (LeagueStore.meRank in 1..3) RankMedal(LeagueStore.meRank, 48.dp)
            else Text(if (LeagueStore.meRank > 0) "${LeagueStore.meRank}" else "-", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black,
                style = TextStyle(shadow = Shadow(Color(0x998A5A00), Offset(0f, 2f), 3f)))
        }
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val myFrame = com.voiceludo.app.net.FrameStore.frameOf(com.voiceludo.app.net.SessionStore.getGameId(ctx) ?: 0L)
        Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
            val photo = frameFitPhoto(myFrame, 40.dp, 46.dp)
            Box(Modifier.size(photo).clip(CircleShape)) { AvatarImage(BackendClient.myAvatar, photo) }
            if (myFrame.isNotBlank()) FrameOverlay(myFrame, photo)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            BackendClient.myName, color = Color(0xFF4A2E00), fontSize = 16.sp, fontWeight = FontWeight.Black,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        Row(Modifier.padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.pf_coin), null, Modifier.size(22.dp))
            Spacer(Modifier.width(4.dp))
            Text(formatCoins(LeagueStore.meCoins), color = Color(0xFF8A6200), fontSize = 17.sp, fontWeight = FontWeight.Black)
        }
    }
}

// ---- View all divisions ----
@Composable
private fun DivisionsDialog(onClose: () -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            Modifier.fillMaxSize().background(Color(0xE60A1A2A))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() }
        ) {
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 10.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(6.dp))
                GoldText("MOVE UP THE LEAGUE", 22)
                GoldText("AND BECOME A LEGEND", 22)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (L in 5 downTo 0) DivisionPlate(L)
                }
            }
        }
    }
}

@Composable
private fun DivisionPlate(L: Int) {
    val legend = L == 5
    Row(
        Modifier.fillMaxWidth().shadow(6.dp, RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp))
            .background(Brush.verticalGradient(if (legend) listOf(Color(0xFF5A2A8E), Color(0xFF2A1250)) else listOf(Color(0xFF1E5546), Color(0xFF0B241C))))
            .border(1.dp, if (legend) Color(0xCCFFE27A) else Color(0x55FFFFFF), RoundedCornerShape(12.dp)).padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LeagueCup(L, Modifier.size(width = 88.dp, height = if (legend) 80.dp else 62.dp))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            GoldText(LeagueNames[L], 26)
            val cols = if (legend) 5 else 4
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.width(36.dp))
                for (c in 0 until cols) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        when {
                            c < 3 -> RankMedal(c + 1, 22.dp)
                            c == 3 -> Text("4-10", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                            else -> Text("11-40", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
            Spacer(Modifier.height(3.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0x40000000))
                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(8.dp))
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(36.dp), contentAlignment = Alignment.Center) { GameGemIcon(20.dp) }
                    LeagueRewardTable[L].forEach { v ->
                        Text(v, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(vertical = 5.dp))
                    }
                }
                if (legend) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(36.dp), contentAlignment = Alignment.Center) { Image(painterResource(R.drawable.lg_star), null, Modifier.size(18.dp)) }
                        LegendStars.forEach { v ->
                            Text(v, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(vertical = 5.dp))
                        }
                    }
                }
            }
        }
    }
}
