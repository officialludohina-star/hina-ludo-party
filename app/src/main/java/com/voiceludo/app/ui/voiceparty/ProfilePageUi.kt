package com.voiceludo.app.ui.voiceparty

import androidx.compose.animation.core.animateFloat
import com.voiceludo.app.ui.common.OfficialLogo
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.voiceludo.app.ui.common.AsyncImage
import com.voiceludo.app.R
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ProfileStatsStore
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.ui.common.RemoteArt
import com.voiceludo.app.ui.common.safeNavigate
import com.voiceludo.app.ui.common.safePop
import android.widget.Toast
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign

// ============================================================================
// Apni Profile page (DP tap karne par khulti hai) — reference screenshot jaisa:
//   Header (Royal crown, coins, diamonds, X) | ID + DP + level bar + Name/Country/Gender/Bio rows |
//   My League (Ludo / Domino win rate + wins) | Room (Enter Room) + mile hue gifts.
// "My Badge" section jaan-boojh kar nahi banaya. Icons screenshot se crop kiye hue hain (res/drawable-nodpi/pf_*.png).
// ============================================================================

private val PfMint = Color(0xFFE1FCF5)
private val PfBorder = Color(0xFFB5D8D1)
private val PfTitle = Color(0xFF4B8070)
private val PfTeal = Color(0xFF79B8A5)
private val PfText = Color(0xFF3B6F61)
private val PfDash = Color(0xFF9CC9BD)

@Composable
fun ProfilePageBody(
    navController: NavController,
    profile: UserProfile,
    gameId: Long,
    frameId: String,
    avatarModel: Any,
    avatarIsDefault: Boolean,
    idCopied: Boolean,
    onCopyId: () -> Unit,
    onEditPhoto: () -> Unit,
    onEditName: () -> Unit,
    onEditFlag: () -> Unit,
    onEditGender: () -> Unit,
    onEditBio: () -> Unit,
    onEditInfo: () -> Unit = onEditPhoto // pencil: naam / bio / gender / mulk / Royal dikhana (ek jagah)
) {
    LaunchedEffect(Unit) { BackendClient.myProfileStats(); com.voiceludo.app.net.LeagueStore.refresh(); BackendClient.shopGet() }
    // Apni profile par bhi OFFICIAL tag: server ke user_profile jawab se (official_user)
    var isOfficial by remember(gameId) { mutableStateOf(false) }
    DisposableEffect(gameId) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            if (m is ServerMessage.UserProfileMsg && m.gameId == gameId) main.post { isOfficial = m.officialUser }
        }
        BackendClient.addListener(l)
        if (gameId > 0) BackendClient.userProfile(gameId, force = true) // Official / Crown / DP badle to 5 min ka intezar nahi
        onDispose { BackendClient.removeListener(l) }
    }
    // Royal level ke hisaab se poora design (RoyalProfileUi.kt): Royal 0 saada ... Royal 5 sab se shandaar
    val royal = RoyalStore.state.level.coerceIn(0, 5)
    LaunchedEffect(Unit) { BackendClient.soonGet() } // laga hua Profile Card (banner ke liye)
    Column(Modifier.fillMaxSize().background(Color(0xFFDDF0EA)).verticalScroll(rememberScrollState())) {
        PfRoyalTop(
            navController, profile, gameId, frameId, avatarModel, avatarIsDefault, idCopied, onCopyId,
            onEditPhoto, onEditName, onEditBio, isOfficial, royal,
            onEditFlag = onEditFlag, onEditGender = onEditGender, onEditInfo = onEditInfo
        )
        RoyalProfileCard(royal) { PfLevelLine() }
        PfGameCard(royal)
        PfRoyalBottomCards(royal, gameId, navController)
        Spacer(Modifier.height(28.dp))
    }
}

// ---------------- Upar: hara banner + DP + naam + ID + crown / flag / gender + bio ----------------

@Composable
private fun PfRoyalTop(
    navController: NavController, profile: UserProfile, gameId: Long, frameId: String, avatarModel: Any,
    avatarIsDefault: Boolean, idCopied: Boolean, onCopyId: () -> Unit, onEditPhoto: () -> Unit,
    onEditName: () -> Unit, onEditBio: () -> Unit, official: Boolean, royal: Int,
    onEditFlag: () -> Unit = {}, onEditGender: () -> Unit = {}, onEditInfo: () -> Unit = onEditPhoto
) {
    Box(Modifier.fillMaxWidth()) {
        // Banner: user ka laga hua Profile Card (chalta hua) — warna gehra hara pattern
        val pcFile = profileCardFileOf(com.voiceludo.app.net.SoonStore.card)
        Box(
            Modifier.fillMaxWidth().height(190.dp).background(
                Brush.verticalGradient(listOf(Color(0xFF0B4A33), Color(0xFF128556), Color(0xFF1FB574)))
            )
        ) {
            if (pcFile != null) {
                AssetSvgAnim("profilecard/$pcFile.svg", Modifier.matchParentSize(), cover = true)
            } else {
                Canvas(Modifier.matchParentSize()) { drawBannerPattern() }
            }
            // Profile Card laga ho to sirf us ki apni roshni / animation — upar se hamari koi kirnein / zarre nahi
            if (pcFile == null) RoyalBannerFx(royal)
            // neeche halka saaya taake DP aur card mein mil jaye
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(40.dp)
                .background(Brush.verticalGradient(listOf(Color(0x00000000), Color(0x33000000)))))
            // X: band karo (game ka apna close icon)
            Image(
                painterResource(R.drawable.pf_close), "Close",
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 8.dp, end = 12.dp).size(34.dp)
                    .clickable { SoundManager.playClick(); navController.safePop() }
            )
        }
        Column(Modifier.fillMaxWidth().padding(top = 138.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // DP (+ laga hua frame)
            val hasFrame = frameId.isNotBlank() && frameId != FrameCatalog.CLASSIC
            val slot = if (hasFrame) 108.dp else 96.dp
            val dp = if (hasFrame) frameFitPhoto(frameId, slot, slot) else 88.dp
            Box(Modifier.size(slot), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(dp).clip(CircleShape).background(Color(0xFF0D2818))
                        .then(if (!hasFrame) Modifier.border(3.dp, Brush.linearGradient(royalSkinOf(royal).metal), CircleShape) else Modifier)
                        .clickable { SoundManager.playClick(); onEditPhoto() },
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = avatarModel, contentDescription = "avatar",
                        modifier = Modifier.size(if (avatarIsDefault) dp * 0.7f else dp).clip(CircleShape),
                        contentScale = if (avatarIsDefault) ContentScale.Fit else ContentScale.Crop
                    )
                }
                if (hasFrame) {
                    FrameOverlay(frameId, dp)
                    Box(Modifier.size(dp).clip(CircleShape).clickable { SoundManager.playClick(); onEditPhoto() })
                }
            }
            if (official) { Spacer(Modifier.height(4.dp)); OfficialLogo(height = 22.dp) }
            Spacer(Modifier.height(6.dp))
            // Naam: Royal 4 neeli, Royal 5 sunehri chamak
            RoyalNameText(
                profile.name, royal, Color(0xFF2E6B5A), 22.sp,
                Modifier.padding(horizontal = 70.dp).clickable { SoundManager.playClick(); onEditName() }
            )
            if (gameId > 0) {
                Row(Modifier.clickable { SoundManager.playClick(); onCopyId() }, verticalAlignment = Alignment.CenterVertically) {
                    GameIdLabel(gameId, 16.sp, Color(0xFF3FBF95), FontWeight.Black, prefix = "ID: ")
                    Spacer(Modifier.width(4.dp))
                    if (idCopied) Text("\u2713", color = Color(0xFF2BB08C), fontSize = 14.sp, fontWeight = FontWeight.Black)
                    else Image(painterResource(R.drawable.pf_idcopy), "Copy ID", Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (royal in 1..5) {
                    RoyalCrownLive(royal, 30.dp, Modifier.clickable { navController.safeNavigate("vp_royal") { launchSingleTop = true } }) // game wala chalta hua (SVGA) crown
                    Box(Modifier.padding(horizontal = 6.dp).width(1.5.dp).height(16.dp).background(Color(0xFF9CC9BD)))
                }
                Box(Modifier.clickable { SoundManager.playClick(); onEditFlag() }.padding(horizontal = 2.dp)) {
                    Text(profile.flagIcon.ifBlank { "\uD83C\uDF10" }, fontSize = 24.sp) // sirf jhanda, peeche koi dabba nahi
                }
                Spacer(Modifier.width(6.dp))
                Box(Modifier.clickable { SoundManager.playClick(); onEditGender() }) { GenderIcon(profile.gender, 24.dp) }
            }
            Spacer(Modifier.height(4.dp))
            PfBioText(profile.bio, editable = true, modifier = Modifier.padding(horizontal = 34.dp)) { SoundManager.playClick(); onEditBio() }
            Spacer(Modifier.height(6.dp))
        }
        // Daayein: pencil = "Edit Profile" (naam, bio, gender, mulk, Royal dikhana). Photo / frame ke liye DP par tap.
        Row(Modifier.fillMaxWidth().padding(top = 222.dp, start = 16.dp, end = 16.dp), horizontalArrangement = Arrangement.End) {
            PfRoundIcon(shirt = false) { onEditInfo() }
        }
    }
}

// Gol button: halka hara, andar shirt ya pencil ka nishan (Canvas se), safed kinari + saaya
@Composable
private fun PfRoundIcon(shirt: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).shadow(4.dp, CircleShape).clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFFD4FBEE), Color(0xFF8EDCC0))))
            .border(2.dp, Color.White, CircleShape).clickable { SoundManager.playClick(); onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(22.dp)) {
            val w = size.width; val h = size.height
            val ink = Color(0xFF1E8A66)
            if (shirt) {
                val p = Path().apply {
                    moveTo(w * 0.36f, h * 0.10f); lineTo(w * 0.08f, h * 0.24f); lineTo(w * 0.0f, h * 0.48f); lineTo(w * 0.2f, h * 0.54f)
                    lineTo(w * 0.22f, h * 0.94f); lineTo(w * 0.78f, h * 0.94f); lineTo(w * 0.8f, h * 0.54f); lineTo(w * 1f, h * 0.48f)
                    lineTo(w * 0.92f, h * 0.24f); lineTo(w * 0.64f, h * 0.10f)
                    quadraticBezierTo(w * 0.5f, h * 0.30f, w * 0.36f, h * 0.10f); close()
                }
                drawPath(p, ink)
                drawPath(Path().apply { moveTo(w * 0.40f, h * 0.16f); quadraticBezierTo(w * 0.5f, h * 0.30f, w * 0.60f, h * 0.16f) },
                    Color(0xFFBDF5E2), style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.06f))
            } else {
                val p = Path().apply {
                    moveTo(w * 0.70f, h * 0.06f); lineTo(w * 0.94f, h * 0.30f); lineTo(w * 0.34f, h * 0.90f)
                    lineTo(w * 0.06f, h * 0.94f); lineTo(w * 0.10f, h * 0.66f); close()
                }
                drawPath(p, ink)
                drawLine(Color(0xFFBDF5E2), Offset(w * 0.62f, h * 0.16f), Offset(w * 0.84f, h * 0.38f), strokeWidth = w * 0.07f)
            }
        }
    }
}

// ---------------- Level ----------------

@Composable
private fun PfLevelLine() {
    val level = ProfileStatsStore.level
    val xp = ProfileStatsStore.xp
    val next = ProfileStatsStore.xpNext
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Level", color = PfTitle, fontSize = 17.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(110.dp))
        LevelBadge(level.coerceAtLeast(1L), 36.dp) // game ki apni level tasveer (1-9, 10-19 ... 90+)
        Spacer(Modifier.width(6.dp))
        PfXpBar(if (next > 0L) (xp.toFloat() / next.toFloat()).coerceIn(0f, 1f) else 0f, "$xp/$next", Modifier.weight(1f))
    }
}

// ---------------- Game: Total + Win Rate, League ----------------

@Composable
private fun PfGameCard(royal: Int) {
    val rate = ProfileStatsStore.winRateX10
    val games = ProfileStatsStore.games
    RoyalProfileCard(royal, "Game") {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Total", color = PfTitle, fontSize = 17.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.width(12.dp))
            PfGoldNum(games.toString())
            Spacer(Modifier.weight(1f))
            Text("Win Rate", color = PfTitle, fontSize = 17.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.width(10.dp))
            PfGoldNum("${rate / 10}.${rate % 10}%")
        }
        PfDashH(Modifier.padding(horizontal = 14.dp))
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("League", color = PfTitle, fontSize = 17.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            LeagueCup(com.voiceludo.app.net.LeagueStore.league, Modifier.size(48.dp, 46.dp))
            Text(" Current", color = PfTitle, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(18.dp))
            LeagueCup(com.voiceludo.app.net.LeagueStore.best, Modifier.size(48.dp, 46.dp))
            Text(" Highest", color = PfTitle, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// Peeli moti ginti (reference jaisi: andar peela, bahar gehra kinara)
@Composable
private fun PfGoldNum(text: String) {
    // Pehle halka peela tha (kareem card par chamak mein gum ho jata tha). Ab: gehri bhoori kinari + upar roshan -> neeche gehra sunehra.
    val strokePx = with(androidx.compose.ui.platform.LocalDensity.current) { 2.6.dp.toPx() }
    Box(contentAlignment = Alignment.Center) {
        Text(
            text, color = Color(0xFF5A3300), maxLines = 1,
            style = androidx.compose.ui.text.TextStyle(
                fontSize = 20.sp, fontWeight = FontWeight.Black,
                drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = strokePx, join = androidx.compose.ui.graphics.StrokeJoin.Round),
                shadow = androidx.compose.ui.graphics.Shadow(Color(0x66000000), Offset(0f, 2f), 3f)
            )
        )
        Text(
            text, maxLines = 1,
            style = androidx.compose.ui.text.TextStyle(
                fontSize = 20.sp, fontWeight = FontWeight.Black,
                brush = Brush.verticalGradient(listOf(Color(0xFFFFF8D2), Color(0xFFFFD84A), Color(0xFFE59A0C)))
            )
        )
    }
}

// XP ki patti: gehri naali + neela bharaav, upar sheesha, chalti chamak, ginti saaf (safed + kinari)
@Composable
private fun PfXpBar(frac: Float, label: String, modifier: Modifier) {
    val anim = androidx.compose.animation.core.rememberInfiniteTransition(label = "xpbar")
    val sh by anim.animateFloat(
        -0.3f, 1.3f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(2200, easing = androidx.compose.animation.core.LinearEasing)),
        label = "sh"
    )
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier.height(20.dp).shadow(2.dp, shape).clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFFB7D3C9), Color(0xFFD9EBE4))))
            .border(1.dp, Color(0xFF9CC9BD), shape),
        contentAlignment = Alignment.CenterStart
    ) {
        if (frac > 0f) Box(
            Modifier.fillMaxHeight().fillMaxWidth(frac).clip(shape)
                .background(Brush.verticalGradient(listOf(Color(0xFF8FD3FF), Color(0xFF3F9BFF), Color(0xFF2267D8))))
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(listOf(Color(0x66FFFFFF), Color(0x00FFFFFF)), endY = size.height * 0.5f))
                    val x = size.width * sh
                    drawRect(Brush.linearGradient(listOf(Color.Transparent, Color(0x88FFFFFF), Color.Transparent),
                        start = Offset(x - 40f, 0f), end = Offset(x + 40f, size.height)))
                }
        )
        Text(
            label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.Center),
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC1B3F35), Offset(0f, 1f), 3f))
        )
    }
}

// Bio: saaf parhne wali — halki safed patti par gehra hara likha. Khali (apni profile) = "Tap to write your bio" + pencil.
@Composable
private fun PfBioText(bio: String, editable: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val empty = bio.isBlank()
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.clip(shape).background(Color(0xB3FFFFFF)).border(1.dp, Color(0xFFB5D8D1), shape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (empty) "Tap to write your bio" else bio,
            color = if (empty) Color(0xFF4E8273) else Color(0xFF2E5E51),
            fontSize = 14.sp, fontWeight = if (empty) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (editable) {
            Spacer(Modifier.width(6.dp))
            Canvas(Modifier.size(13.dp)) {
                val w = size.width; val h = size.height
                drawPath(Path().apply {
                    moveTo(w * 0.70f, h * 0.06f); lineTo(w * 0.94f, h * 0.30f); lineTo(w * 0.34f, h * 0.90f)
                    lineTo(w * 0.06f, h * 0.94f); lineTo(w * 0.10f, h * 0.66f); close()
                }, Color(0xFF3FA383))
            }
        }
    }
}

// ---------------- Achievements (Royal + gifts) aur Social (room + Enter) ----------------

@Composable
private fun PfRoyalBottomCards(royal: Int, gameId: Long, navController: NavController) {
    PartyStore.ensure()
    var myRoom by remember { mutableStateOf<ServerMessage.PartyRoomItem?>(null) }
    var gifts by remember(gameId) { mutableStateOf<List<ServerMessage.ReceivedGift>>(emptyList()) }
    var entering by remember { mutableStateOf(false) }
    DisposableEffect(gameId) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            when (m) {
                is ServerMessage.PartyRooms -> main.post { myRoom = m.myRoom }
                is ServerMessage.PartyPasswordRequired, is ServerMessage.PartyPasswordWrong -> main.post { entering = false }
                is ServerMessage.PartyUserGifts -> if (m.gameId == gameId) main.post { gifts = m.gifts }
                is ServerMessage.PartyGift -> if (m.toGameId == gameId) main.post { BackendClient.partyUserGifts(gameId) }
                else -> {}
            }
        }
        BackendClient.addListener(l)
        BackendClient.partyList()
        if (gameId > 0L) BackendClient.partyUserGifts(gameId)
        onDispose { BackendClient.removeListener(l) }
    }
    val stateId = PartyStore.state?.roomId
    LaunchedEffect(stateId) {
        if (entering && stateId != null) {
            entering = false
            navController.safeNavigate("vp_party_room") { launchSingleTop = true }
        }
    }

    var showWall by remember { mutableStateOf(false) }
    if (showWall) GiftWallDialog("My gifts", gifts) { showWall = false }
    RoyalProfileCard(royal, "Achievements") {
        PfRow(58.dp, { navController.safeNavigate("vp_royal") { launchSingleTop = true } }) {
            Text("Royal Level", color = PfTitle, fontSize = 17.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            if (royal in 1..5) RoyalCrownLive(royal, 44.dp) // game wala chalta hua (SVGA) crown
            else Image(painterResource(R.drawable.pf_crown), "Royal", Modifier.size(36.dp))
            Spacer(Modifier.width(6.dp))
            if (royal > 0) PfGoldNum("Royal $royal") else Text("Royal 0", color = PfTitle, fontSize = 15.sp, fontWeight = FontWeight.Black)
        }
        PfDashH(Modifier.padding(horizontal = 14.dp))
        // Royal Gallery: Royal 2 = 2 photos ... Royal 5 = 5 (RoyalGallery.kt)
        RoyalGalleryRow(gameId, royal, editable = true) { PfDashH(Modifier.padding(horizontal = 14.dp)) }
        Row(
            Modifier.fillMaxWidth().clickable(enabled = gifts.isNotEmpty()) { SoundManager.playClick(); showWall = true }
                .padding(start = 16.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Gifts", color = PfTitle, fontSize = 17.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(70.dp))
            if (gifts.isEmpty()) {
                Text("No gifts yet", color = Color(0xFF8FB5A9), fontSize = 13.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
            } else {
                gifts.take(4).forEach { g ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        AsyncImage(model = stickerUrl(g.id), contentDescription = g.name, contentScale = ContentScale.Fit, modifier = Modifier.size(48.dp))
                        Box(Modifier.padding(top = 2.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFCFE5DD)).padding(horizontal = 10.dp, vertical = 1.dp)) {
                            Text("${g.count}", color = PfTitle, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
                repeat((4 - gifts.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                PfArrow()
            }
        }
    }

    RoyalProfileCard(royal, "Social") {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Chat room", color = PfTitle, fontSize = 17.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(96.dp))
            val r = myRoom
            if (r == null) {
                Text("No room yet", color = Color(0xFF8FB5A9), fontSize = 14.sp, modifier = Modifier.weight(1f))
            } else {
                AsyncImage(
                    model = r.avatar.ifBlank { avatarModelFallback() }, contentDescription = r.name, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(46.dp).clip(RoundedCornerShape(8.dp))
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.name, color = PfText, fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("\uD83D\uDC64 ${r.membersLabel()}", color = PfTitle, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Image(
                    painterResource(R.drawable.pf_btn_enter), "Enter Room",
                    Modifier.size(96.dp, 30.dp).clickable {
                        SoundManager.playClick()
                        if (PartyStore.state?.roomId == r.roomId) navController.safeNavigate("vp_party_room") { launchSingleTop = true }
                        else { entering = true; BackendClient.partyJoin(r.roomId) }
                    }
                )
            }
        }
    }
}

private fun avatarModelFallback(): String = BackendClient.myAvatar.ifBlank { com.voiceludo.app.ui.ludo.DEFAULT_AVATAR_IMG }

// ---------------- Header ----------------

@Composable
private fun PfHeader(navController: NavController) {
    var coins by remember { mutableStateOf(BackendClient.coins) }
    var diamonds by remember { mutableStateOf(BackendClient.diamonds) }
    DisposableEffect(Unit) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            when (m) {
                is ServerMessage.Wallet -> main.post {
                    m.coins?.let { coins = it }
                    m.diamonds?.let { diamonds = it }
                }
                is ServerMessage.Auth -> main.post { coins = m.coins; diamonds = m.diamonds }
                else -> {}
            }
        }
        BackendClient.addListener(l)
        onDispose { BackendClient.removeListener(l) }
    }
    val royalLevel = RoyalStore.state.level
    Box(
        Modifier.fillMaxWidth().background(
            Brush.verticalGradient(listOf(Color(0xFF252C3C), Color(0xFF222836), Color(0xFF147A55)))
        )
    ) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(46.dp).clickable {
                    SoundManager.playClick()
                    navController.safeNavigate("vp_royal") { launchSingleTop = true }
                },
                contentAlignment = Alignment.Center
            ) {
                if (royalLevel in 1..5) RemoteArt(royalCrownUrl(royalLevel), Modifier.fillMaxSize(), ContentScale.Fit)
                else Image(painterResource(R.drawable.pf_crown), "Royal", Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(22.dp))
            PfPill(R.drawable.pf_coin, com.voiceludo.app.ui.ludo.formatCoins(coins), Modifier.weight(1f))
            Spacer(Modifier.width(18.dp))
            PfPill(R.drawable.pf_diamond, com.voiceludo.app.ui.ludo.formatCoins(diamonds), Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Image(
                painterResource(R.drawable.pf_close), "Close",
                Modifier.size(30.dp).clickable { SoundManager.playClick(); navController.safePop() }
            )
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp).background(Color(0xFF2FA06C)))
    }
}

@Composable
private fun PfPill(icon: Int, text: String, modifier: Modifier) {
    Box(modifier.height(30.dp), contentAlignment = Alignment.CenterStart) {
        Box(
            Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF0C3C30)),
            contentAlignment = Alignment.Center
        ) {
            // Rakam kitni bhi badi ho, pill ke andar hi rahe (font khud chhota hota hai)
            com.voiceludo.app.ui.common.FitText(
                text, color = Color.White, maxFontSize = 15.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 6.dp)
            )
        }
        Image(painterResource(icon), null, Modifier.size(30.dp).offset(x = (-4).dp))
    }
}

// ---------------- Common bits ----------------

@Composable
private fun PfCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.padding(horizontal = 11.dp, vertical = 6.dp).fillMaxWidth()
            .clip(RoundedCornerShape(14.dp)).background(PfMint).border(1.5.dp, PfBorder, RoundedCornerShape(14.dp)),
        content = content
    )
}

@Composable
private fun PfDashH(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(2.dp)) {
        drawLine(
            PfDash, Offset(0f, 1f), Offset(size.width, 1f), strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
        )
    }
}

@Composable
private fun PfDashV(modifier: Modifier = Modifier) {
    Canvas(modifier.width(2.dp).fillMaxHeight()) {
        drawLine(
            PfDash, Offset(1f, 0f), Offset(1f, size.height), strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
        )
    }
}

@Composable
private fun PfArrow() {
    Canvas(Modifier.padding(start = 6.dp).size(width = 8.dp, height = 12.dp)) {
        val p = Path().apply {
            moveTo(0f, 0f); lineTo(size.width, size.height / 2f); lineTo(0f, size.height); close()
        }
        drawPath(p, PfTeal)
    }
}

@Composable
private fun PfRow(minHeight: Dp, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = minHeight)
            .clickable { SoundManager.playClick(); onClick() }
            .padding(start = 12.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        content()
        PfArrow()
    }
}

// ---------------- Card 1: ID, DP, level, Name / Country / Gender / Bio ----------------

@Composable
private fun PfInfoCard(
    profile: UserProfile, gameId: Long, frameId: String, avatarModel: Any, avatarIsDefault: Boolean,
    idCopied: Boolean, onCopyId: () -> Unit, onEditPhoto: () -> Unit, onEditName: () -> Unit,
    onEditFlag: () -> Unit, onEditGender: () -> Unit, onEditBio: () -> Unit,
    official: Boolean = false
) {
    PfCard {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            // ---- Left: ID, DP, level ----
            Column(Modifier.width(138.dp).padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (gameId > 0) {
                    Row(Modifier.clickable { SoundManager.playClick(); onCopyId() }, verticalAlignment = Alignment.CenterVertically) {
                        GameIdLabel(gameId, 15.sp, Color(0xFF3FA383), FontWeight.Black) // chhota ID = ID badge GIF
                        Spacer(Modifier.width(4.dp))
                        if (idCopied) Text("\u2713", color = Color(0xFF2BB08C), fontSize = 14.sp, fontWeight = FontWeight.Black)
                        else Image(painterResource(R.drawable.pf_idcopy), "Copy ID", Modifier.size(16.dp, 16.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
                // Frame + DP ek hi dabbe ke andar (frame DP se bahar faila kar neeche ke tags par nahi chadhta)
                val ownHasFrame = frameId.isNotBlank() && frameId != FrameCatalog.CLASSIC
                val ownSlot = if (ownHasFrame) 80.dp else 68.dp
                val ownDp = if (ownHasFrame) frameFitPhoto(frameId, ownSlot, ownSlot) else 54.dp
                Box(Modifier.size(ownSlot), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(ownDp).clip(CircleShape).background(Color(0xFF0D2818))
                            .then(if (frameId == FrameCatalog.CLASSIC) Modifier.border(2.5.dp, Color(0xFF2BB08C), CircleShape) else Modifier)
                            .clickable { SoundManager.playClick(); onEditPhoto() },
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = avatarModel, contentDescription = "avatar",
                            modifier = Modifier.size(if (avatarIsDefault) ownDp * 0.7f else ownDp).clip(CircleShape),
                            contentScale = if (avatarIsDefault) ContentScale.Fit else ContentScale.Crop
                        )
                    }
                    if (ownHasFrame) {
                        FrameOverlay(frameId, ownDp)
                        Box(Modifier.size(ownDp).clip(CircleShape).clickable { SoundManager.playClick(); onEditPhoto() })
                    }
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(22.dp).clip(CircleShape)
                            .background(Color(0xFF2BB08C)).border(1.5.dp, Color.White, CircleShape)
                            .clickable { SoundManager.playClick(); onEditPhoto() },
                        contentAlignment = Alignment.Center
                    ) { Text("\u270E", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black) }
                }
                // DP ke neeche OFFICIAL tag (sirf Official ID wale user ko)
                if (official) {
                    Spacer(Modifier.height(6.dp))
                    OfficialLogo(height = 24.dp)
                    Spacer(Modifier.height(10.dp))
                } else {
                    Spacer(Modifier.height(18.dp))
                }
                PfLevelRow()
            }
            PfDashV(Modifier.padding(vertical = 8.dp))
            // ---- Right: rows ----
            Column(Modifier.weight(1f)) {
                PfRow(44.dp, onEditName) {
                    Text(
                        profile.name, color = PfText, fontSize = 16.sp, fontWeight = FontWeight.Black,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                }
                PfDashH(Modifier.padding(start = 8.dp, end = 10.dp))
                PfRow(44.dp, onEditFlag) {
                    Text(profile.flagIcon, fontSize = 22.sp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        profile.flagName, color = PfText, fontSize = 17.sp, fontWeight = FontWeight.Black,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                }
                PfDashH(Modifier.padding(start = 8.dp, end = 10.dp))
                PfRow(44.dp, onEditGender) {
                    GenderIcon(profile.gender, 26.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        profile.gender.replaceFirstChar { it.uppercase() },
                        color = PfText, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
                    )
                }
                PfDashH(Modifier.padding(start = 8.dp, end = 10.dp))
                PfRow(60.dp, onEditBio) {
                    Text(
                        profile.bio.ifEmpty { "Bio is left empty" },
                        color = if (profile.bio.isEmpty()) Color(0xFF8FB5A9) else PfText,
                        fontSize = 14.sp, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PfLevelRow() {
    val level = ProfileStatsStore.level
    val xp = ProfileStatsStore.xp
    val next = ProfileStatsStore.xpNext
    Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        PfLevelShield(level)
        Spacer(Modifier.width(2.dp))
        Box(
            Modifier.weight(1f).height(16.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF9B9B9E)),
            contentAlignment = Alignment.CenterStart
        ) {
            val frac = if (next > 0L) (xp.toFloat() / next.toFloat()).coerceIn(0f, 1f) else 0f
            if (frac > 0f) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(frac)
                        .background(Brush.horizontalGradient(listOf(Color(0xFF4DB3FF), Color(0xFF2F7FE6))))
                )
            }
            Text(
                "$xp/$next", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black, maxLines = 1,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        Spacer(Modifier.width(4.dp))
        Image(painterResource(R.drawable.pf_help), "Level info", Modifier.size(18.dp))
    }
}

@Composable
private fun PfLevelShield(level: Long) {
    // Game ki apni level tasveer: 1-9, 10-19, 20-29 ... 90+ (har hisse ki alag shield), number beech mein
    LevelBadge(level.coerceAtLeast(1L), 30.dp)
}

// ---------------- Card 2: My League ----------------

@Composable
private fun PfLeagueCard(
    rate: Long = ProfileStatsStore.winRateX10,
    wins: Long = ProfileStatsStore.wins,
    games: Long = ProfileStatsStore.games,
    league: Int = com.voiceludo.app.net.LeagueStore.league,
    bestLeague: Int = com.voiceludo.app.net.LeagueStore.best
) {
    PfCard {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("My League", color = PfTitle, fontSize = 19.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            PfLeagueTile(league, "Current")
            Spacer(Modifier.width(24.dp))
            PfLeagueTile(bestLeague, "Highest")
        }
        PfDashH(Modifier.padding(horizontal = 18.dp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 12.dp)) {
            PfGameStats(
                R.drawable.pf_ludo, 61.dp, "${rate / 10}.${rate % 10}%",
                "$wins of $games", Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PfLeagueTile(league: Int, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        LeagueCup(league, Modifier.size(45.dp, 43.dp))
        Text(label, color = PfTitle, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PfGameStats(logo: Int, logoWidth: Dp, rate: String, wins: String, modifier: Modifier) {
    Column(modifier.padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(logo), null, Modifier.size(logoWidth, 27.dp))
        Spacer(Modifier.height(10.dp))
        Text("Win Rate", color = PfTitle, fontSize = 16.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(4.dp))
        PfBar(rate)
        Spacer(Modifier.height(10.dp))
        Text("Wins", color = PfTitle, fontSize = 16.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(4.dp))
        PfBar(wins)
    }
}

@Composable
private fun PfBar(text: String) {
    Box(
        Modifier.fillMaxWidth().height(20.dp).clip(RoundedCornerShape(3.dp)).background(PfTeal),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1) }
}

// ---------------- Card 3: Room + mile hue gifts ----------------

@Composable
private fun PfRoomCard(gameId: Long, navController: NavController) {
    PartyStore.ensure()
    var myRoom by remember { mutableStateOf<ServerMessage.PartyRoomItem?>(null) }
    var gifts by remember(gameId) { mutableStateOf<List<ServerMessage.ReceivedGift>>(emptyList()) }
    var entering by remember { mutableStateOf(false) }
    DisposableEffect(gameId) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            when (m) {
                is ServerMessage.PartyRooms -> main.post { myRoom = m.myRoom }
                is ServerMessage.PartyPasswordRequired, is ServerMessage.PartyPasswordWrong -> main.post { entering = false }
                is ServerMessage.PartyUserGifts -> {
                    if (m.gameId == gameId) main.post { gifts = m.gifts }
                }
                is ServerMessage.PartyGift -> {
                    if (m.toGameId == gameId) main.post { BackendClient.partyUserGifts(gameId) }
                }
                else -> {}
            }
        }
        BackendClient.addListener(l)
        BackendClient.partyList()
        if (gameId > 0L) BackendClient.partyUserGifts(gameId)
        onDispose { BackendClient.removeListener(l) }
    }
    // Room ban/join ho gaya (server ne party_state bheja) -> room screen kholo
    val stateId = PartyStore.state?.roomId
    LaunchedEffect(stateId) {
        if (entering && stateId != null) {
            entering = false
            navController.safeNavigate("vp_party_room") { launchSingleTop = true }
        }
    }
    PfCard {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, top = 14.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text("Room Name:", color = PfTitle, fontSize = 16.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(6.dp))
                Text(
                    myRoom?.name ?: "No room yet", color = PfText, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                myRoom?.let { Text("\uD83D\uDC64 ${it.members}", color = PfTitle, fontSize = 15.sp, fontWeight = FontWeight.Black) }
            }
            if (myRoom != null) {
                Image(
                    painterResource(R.drawable.pf_btn_enter), "Enter Room",
                    Modifier.size(113.dp, 34.dp).clickable {
                        SoundManager.playClick()
                        val r = myRoom
                        if (r != null) {
                            if (PartyStore.state?.roomId == r.roomId) {
                                navController.safeNavigate("vp_party_room") { launchSingleTop = true }
                            } else {
                                entering = true
                                BackendClient.partyJoin(r.roomId)
                            }
                        }
                    }
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        if (gifts.isEmpty()) {
            Text(
                "No gifts yet", color = Color(0xFF8FB5A9), fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        } else {
            gifts.chunked(4).forEach { rowItems ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    rowItems.forEach { g ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            AsyncImage(
                                model = stickerUrl(g.id), contentDescription = g.name,
                                contentScale = ContentScale.Fit, modifier = Modifier.size(60.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFFCFE5DD))
                                    .padding(horizontal = 10.dp, vertical = 2.dp)
                            ) { Text("${g.count}", color = PfTitle, fontSize = 13.sp, fontWeight = FontWeight.Black) }
                        }
                    }
                    repeat(4 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}


// ============================================================================
// Kisi DUSRE user ki poori profile (room mein DP / member list / Social list se DP par tap).
// Background aur layout bilkul apni profile jaisa: ID + DP (uska laga hua frame) + Royal / VIP + level,
// naam / flag / gender / bio (sirf dekhne ke liye), league + win rate, mile hue gifts,
// aur neeche Message (dost hai) ya Add Friend. Data server ke "user_profile" + "party_user_gifts" se.
// ============================================================================

// Naam / DP jo tap karne wali screen pehle se jaanti hai (bots ya server se jawab aane tak dikhane ke liye)
object UserProfileHints {
    data class Hint(val name: String, val avatar: String, val royal: Int, val vip: String)
    val map = HashMap<Long, Hint>()
}

fun NavController.openUserProfile(gameId: Long, name: String = "", avatar: String = "", royal: Int = 0, vip: String = "") {
    if (gameId == 0L) return
    // Room ke andar se profile kholne par room CHHODNA nahi: "Keep" jaisa — room aur awaz chalte rehte hain,
    // back karte hi wapas usi room mein (upar chhota room bubble bhi dikhta hai)
    if (currentBackStackEntry?.destination?.route == "vp_party_room" && PartyStore.state != null) PartyStore.kept = true
    UserProfileHints.map[gameId] = UserProfileHints.Hint(name, avatar, royal, vip)
    if (gameId == BackendClient.gameId) {
        safeNavigate("vp_profile_edit") { launchSingleTop = true }   // apni DP -> apni (edit wali) profile
    } else {
        safeNavigate("vp_user/$gameId") { launchSingleTop = true }
    }
}

@Composable
fun UserProfileScreen(navController: NavController, gameId: Long) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val hint = remember(gameId) { UserProfileHints.map[gameId] }
    var info by remember(gameId) { mutableStateOf<ServerMessage.UserProfileMsg?>(null) }
    var gifts by remember(gameId) { mutableStateOf<List<ServerMessage.ReceivedGift>>(emptyList()) }
    var showGiftWall by remember(gameId) { mutableStateOf(false) }
    if (showGiftWall) GiftWallDialog("Gifts received", gifts) { showGiftWall = false }
    var giftsLoaded by remember(gameId) { mutableStateOf(false) }
    var requested by remember(gameId) { mutableStateOf(false) }
    var idCopied by remember(gameId) { mutableStateOf(false) }
    var enlargeUrl by remember { mutableStateOf<String?>(null) }
    var showReport by remember(gameId) { mutableStateOf(false) }
    var showDeleteConfirm by remember(gameId) { mutableStateOf(false) }
    RoyalPhotoViewer(enlargeUrl) { enlargeUrl = null }
    FriendsStore.ensure(context)
    PartyStore.ensure() // "Enter Room" ke baad party_state sunne ke liye

    DisposableEffect(gameId) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            when {
                m is ServerMessage.UserProfileMsg && m.gameId == gameId -> main.post { info = m }
                m is ServerMessage.PartyUserGifts && m.gameId == gameId -> main.post { gifts = m.gifts; giftsLoaded = true }
                m is ServerMessage.PartyGift && m.toGameId == gameId -> main.post { BackendClient.partyUserGifts(gameId) }
                m is ServerMessage.FriendResult && (m.action == "delete" || m.action == "report") && m.gameId == gameId -> main.post {
                    Toast.makeText(context, m.message, Toast.LENGTH_SHORT).show()
                    if (m.ok && m.action == "delete") navController.safePop()
                    if (m.ok && m.action == "report") showReport = false
                }
                m is ServerMessage.FriendResult && m.action == "request" && m.gameId == gameId -> main.post {
                    Toast.makeText(context, m.message, Toast.LENGTH_SHORT).show()
                    if (m.ok) requested = true
                }
                else -> {}
            }
        }
        BackendClient.addListener(l)
        BackendClient.userProfile(gameId, force = true)
        BackendClient.partyUserGifts(gameId)
        onDispose { BackendClient.removeListener(l) }
    }

    val p = info
    val name = (p?.name?.takeIf { it.isNotBlank() } ?: hint?.name ?: "").ifBlank { "ID:$gameId" }
    val avatar = (p?.avatar?.takeIf { it.isNotBlank() } ?: hint?.avatar ?: "")
    val royal = p?.royal ?: hint?.royal ?: 0
    val vip = p?.vip ?: hint?.vip ?: ""
    val official = p?.officialUser ?: false
    val frame = p?.frame?.takeIf { it.isNotBlank() } ?: FrameStore_frameOf(gameId)
    val isFriend = FriendsStore.friends.any { it.gameId == gameId } || p?.relation == "friend"
    val isPending = requested || p?.relation == "pending_out"

    if (showDeleteConfirm) UpTipsDialog(
        "Are you sure to delete this friend?",
        onCancel = { showDeleteConfirm = false },
        onConfirm = { showDeleteConfirm = false; BackendClient.friendDelete(gameId) }
    )
    if (showReport) UpReportDialog(name, avatar, p?.bio.orEmpty(), onClose = { showReport = false }) { reason ->
        BackendClient.reportUser(gameId, reason)
    }

    // Design bilkul apni profile jaisa — us user ke Royal level ke hisaab se (RoyalProfileUi.kt), sab ko wahi animation
    val lv = royal.coerceIn(0, 5)
    var entering by remember { mutableStateOf(false) }
    val stateId = PartyStore.state?.roomId
    LaunchedEffect(stateId) {
        if (entering && stateId != null) {
            entering = false
            navController.safeNavigate("vp_party_room") { launchSingleTop = true }
        }
    }
    Box(Modifier.fillMaxSize().background(Color(0xFFDDF0EA))) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                // ---- Upar: us ka Profile Card banner + DP + naam + ID + badges + bio ----
                Box(Modifier.fillMaxWidth()) {
                    val pcFile = profileCardFileOf(p?.card.orEmpty())
                    Box(
                        Modifier.fillMaxWidth().height(190.dp).background(
                            Brush.verticalGradient(listOf(Color(0xFF0B4A33), Color(0xFF128556), Color(0xFF1FB574)))
                        )
                    ) {
                        if (pcFile != null) AssetSvgAnim("profilecard/$pcFile.svg", Modifier.matchParentSize(), cover = true)
                        else Canvas(Modifier.matchParentSize()) { drawBannerPattern() }
                        if (pcFile == null) RoyalBannerFx(lv) // Profile Card ho to sirf us ki apni roshni
                        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(40.dp)
                            .background(Brush.verticalGradient(listOf(Color(0x00000000), Color(0x33000000)))))
                        Image(
                            painterResource(R.drawable.pf_close), "Close",
                            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 8.dp, end = 12.dp).size(34.dp)
                                .clickable { SoundManager.playClick(); navController.safePop() }
                        )
                    }
                    Column(Modifier.fillMaxWidth().padding(top = 138.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val hasFrame = frame.isNotBlank() && frame != FrameCatalog.CLASSIC
                        val slot = if (hasFrame) 108.dp else 96.dp
                        val dpSize = if (hasFrame) frameFitPhoto(frame, slot, slot) else 88.dp
                        Box(Modifier.size(slot), contentAlignment = Alignment.Center) {
                            Box(
                                Modifier.size(dpSize).clip(CircleShape).background(Color(0xFF0D2818))
                                    .then(if (!hasFrame) Modifier.border(3.dp, Brush.linearGradient(royalSkinOf(lv).metal), CircleShape) else Modifier)
                            ) { AvatarImage(avatar, dpSize) }
                            if (hasFrame) FrameOverlay(frame, dpSize)
                            Box(
                                Modifier.size(dpSize).clip(CircleShape).clickable(
                                    interactionSource = remember { MutableInteractionSource() }, indication = null
                                ) { royalEnlargeTap(context, avatar) { enlargeUrl = it } }
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        RoyalNameText(name, lv, Color(0xFF2E6B5A), 22.sp, Modifier.padding(horizontal = 70.dp))
                        Row(
                            Modifier.clickable {
                                SoundManager.playClick()
                                clipboard.setText(AnnotatedString(gameId.toString()))
                                idCopied = true
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GameIdLabel(gameId, 16.sp, Color(0xFF3FBF95), FontWeight.Black, prefix = "ID: ")
                            Spacer(Modifier.width(4.dp))
                            if (idCopied) Text("\u2713", color = Color(0xFF2BB08C), fontSize = 14.sp, fontWeight = FontWeight.Black)
                            else Image(painterResource(R.drawable.pf_idcopy), "Copy ID", Modifier.size(16.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (royal in 1..5 || vip.isNotBlank() || official) {
                                DpBadgeRow(royal, vip, vipSize = 28.dp, royalSize = 28.dp, official = official)
                                Box(Modifier.padding(horizontal = 6.dp).width(1.5.dp).height(16.dp).background(Color(0xFF9CC9BD)))
                            }
                            PfLevelShield(p?.level ?: 1L)
                            Spacer(Modifier.width(6.dp))
                            val fi = p?.flagIcon.orEmpty()
                            if (fi.isNotBlank()) {
                                Text(fi, fontSize = 24.sp) // sirf jhanda, peeche koi dabba nahi
                                Spacer(Modifier.width(6.dp))
                            }
                            GenderIcon(p?.gender ?: "male", 24.dp)
                        }
                        val bio = p?.bio.orEmpty()
                        if (bio.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            PfBioText(bio, editable = false, modifier = Modifier.padding(horizontal = 30.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    // Baayein "...": Delete (dost) / Report
                    Box(Modifier.padding(top = 222.dp, start = 16.dp)) { UpDotsMenu(isFriend, onDelete = { showDeleteConfirm = true }, onReport = { showReport = true }) }
                }
                // ---- Game ----
                val rate = p?.winRateX10 ?: 0L
                RoyalProfileCard(lv, "Game") {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Total", color = PfTitle, fontSize = 17.sp, fontWeight = FontWeight.Black)
                        Spacer(Modifier.width(12.dp))
                        PfGoldNum((p?.games ?: 0L).toString())
                        Spacer(Modifier.weight(1f))
                        Text("Win Rate", color = PfTitle, fontSize = 17.sp, fontWeight = FontWeight.Black)
                        Spacer(Modifier.width(10.dp))
                        PfGoldNum("${rate / 10}.${rate % 10}%")
                    }
                    PfDashH(Modifier.padding(horizontal = 14.dp))
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("League", color = PfTitle, fontSize = 17.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                        LeagueCup(p?.league ?: 0, Modifier.size(48.dp, 46.dp))
                        Text(" Current", color = PfTitle, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(18.dp))
                        LeagueCup(maxOf(p?.bestLeague ?: 0, p?.league ?: 0), Modifier.size(48.dp, 46.dp))
                        Text(" Highest", color = PfTitle, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                // ---- Achievements: Royal + Gifts ----
                RoyalProfileCard(lv, "Achievements") {
                    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(start = 16.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Royal Level", color = PfTitle, fontSize = 17.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                        if (lv in 1..5) RoyalCrownLive(lv, 44.dp) // game wala chalta hua (SVGA) crown
                        else Image(painterResource(R.drawable.pf_crown), "Royal", Modifier.size(36.dp))
                        Spacer(Modifier.width(6.dp))
                        if (lv > 0) PfGoldNum("Royal $lv") else Text("Royal 0", color = PfTitle, fontSize = 15.sp, fontWeight = FontWeight.Black)
                    }
                    PfDashH(Modifier.padding(horizontal = 14.dp))
                    // Is user ki Royal Gallery (sirf dekhna; khali ho to kuch nahi dikhta)
                    if (lv >= 2) RoyalGalleryRow(gameId, lv, editable = false) { PfDashH(Modifier.padding(horizontal = 14.dp)) }
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = gifts.isNotEmpty()) { SoundManager.playClick(); showGiftWall = true }
                            .padding(start = 16.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Gifts", color = PfTitle, fontSize = 17.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(70.dp))
                        if (gifts.isEmpty()) {
                            Text(if (giftsLoaded) "No gifts yet" else "Loading...", color = Color(0xFF8FB5A9), fontSize = 13.sp,
                                modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                        } else {
                            gifts.take(4).forEach { g ->
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                    AsyncImage(model = stickerUrl(g.id), contentDescription = g.name, contentScale = ContentScale.Fit, modifier = Modifier.size(48.dp))
                                    Box(Modifier.padding(top = 2.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFCFE5DD)).padding(horizontal = 10.dp, vertical = 1.dp)) {
                                        Text("${g.count}", color = PfTitle, fontSize = 12.sp, fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                            repeat((4 - gifts.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                            PfArrow()
                        }
                    }
                }
                // ---- Social: us ka room + Enter Room ----
                RoyalProfileCard(lv, "Social") {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Chat room", color = PfTitle, fontSize = 17.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(96.dp))
                        val r = p?.room
                        if (r == null) {
                            Text("No room yet", color = Color(0xFF8FB5A9), fontSize = 14.sp, modifier = Modifier.weight(1f))
                        } else {
                            AsyncImage(
                                model = r.avatar.ifBlank { avatar.ifBlank { com.voiceludo.app.ui.ludo.DEFAULT_AVATAR_IMG } }, contentDescription = r.name,
                                contentScale = ContentScale.Crop, modifier = Modifier.size(46.dp).clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(r.name, color = PfText, fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("\uD83D\uDC64 ${r.membersLabel()}", color = PfTitle, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            Image(
                                painterResource(R.drawable.pf_btn_enter), "Enter Room",
                                Modifier.size(96.dp, 30.dp).clickable {
                                    SoundManager.playClick()
                                    if (PartyStore.state?.roomId == r.roomId) navController.safeNavigate("vp_party_room") { launchSingleTop = true }
                                    else { entering = true; BackendClient.partyJoin(r.roomId) }
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
            // ---- Neeche: Message (dost) / Add Friend ----
            if (gameId != BackendClient.gameId && p?.relation != "self") {
                Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                    when {
                        isFriend -> UpActionButton("Message", true) {
                            navController.safeNavigate("vp_dm/$gameId") { launchSingleTop = true }
                        }
                        isPending -> UpActionButton("Request Sent", false) { }
                        else -> UpActionButton("Add Friend", true) { BackendClient.sendFriendRequest(gameId) }
                    }
                }
            }
        }
    }
}

// "..." gol button (Delete dost / Report)
@Composable
private fun UpDotsMenu(isFriend: Boolean, onDelete: () -> Unit, onReport: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier.size(40.dp).shadow(4.dp, CircleShape).clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color(0xFFD4FBEE), Color(0xFF8EDCC0))))
                .border(2.dp, Color.White, CircleShape).clickable { SoundManager.playClick(); menu = true },
            contentAlignment = Alignment.Center
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(3) { Box(Modifier.size(5.dp).clip(CircleShape).background(Color(0xFF1E8A66))) }
            }
        }
        androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (isFriend) androidx.compose.material3.DropdownMenuItem(
                text = { Text("Delete", fontWeight = FontWeight.Bold) },
                onClick = { menu = false; onDelete() }
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Report", fontWeight = FontWeight.Bold) },
                onClick = { menu = false; onReport() }
            )
        }
    }
}

// FrameStore (net) se kisi ka frame; server ka jawab aane se pehle jo room se mila wahi
private fun FrameStore_frameOf(gameId: Long): String = com.voiceludo.app.net.FrameStore.frameOf(gameId)

@Composable
private fun UpHeader(isFriend: Boolean, navController: NavController, onDelete: () -> Unit, onReport: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxWidth().background(
            Brush.verticalGradient(listOf(Color(0xFF252C3C), Color(0xFF222836), Color(0xFF147A55)))
        )
    ) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Royal crown ki jagah 3 dots: Delete (unfriend) + Report
            Box(Modifier.size(46.dp)) {
                Box(
                    Modifier.fillMaxSize().clickable { SoundManager.playClick(); menu = true },
                    contentAlignment = Alignment.Center
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        repeat(3) { Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFE6F4EE))) }
                    }
                }
                androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (isFriend) androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Delete", fontWeight = FontWeight.Bold) },
                        onClick = { menu = false; onDelete() }
                    )
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Report", fontWeight = FontWeight.Bold) },
                        onClick = { menu = false; onReport() }
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Image(
                painterResource(R.drawable.pf_close), "Close",
                Modifier.size(30.dp).clickable { SoundManager.playClick(); navController.safePop() }
            )
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp).background(Color(0xFF2FA06C)))
    }
}

// Sirf dikhane wali row (tap nahi, arrow nahi)
@Composable
private fun UpRow(minHeight: Dp, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = minHeight).padding(start = 12.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
private fun UpGiftsCard(gifts: List<ServerMessage.ReceivedGift>, loaded: Boolean) {
    PfCard {
        Text(
            "Gifts", color = PfTitle, fontSize = 19.sp, fontWeight = FontWeight.Black,
            modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 8.dp)
        )
        PfDashH(Modifier.padding(horizontal = 18.dp))
        Spacer(Modifier.height(12.dp))
        if (gifts.isEmpty()) {
            Text(
                if (loaded) "No gifts yet" else "Loading...", color = Color(0xFF8FB5A9), fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp), textAlign = TextAlign.Center
            )
        } else {
            gifts.chunked(4).forEach { rowItems ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    rowItems.forEach { g ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            AsyncImage(
                                model = stickerUrl(g.id), contentDescription = g.name,
                                contentScale = ContentScale.Fit, modifier = Modifier.size(60.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFFCFE5DD))
                                    .padding(horizontal = 10.dp, vertical = 2.dp)
                            ) { Text("${g.count}", color = PfTitle, fontSize = 13.sp, fontWeight = FontWeight.Black) }
                        }
                    }
                    repeat(4 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

// Peela button (Yalla jaisa): enabled na ho to grey
@Composable
private fun UpActionButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier
            .fillMaxWidth(0.72f)
            .clip(shape)
            .background(Brush.verticalGradient(if (enabled) listOf(Color(0xFFFFD84A), Color(0xFFFFB300)) else listOf(Color(0xFFC9C9C9), Color(0xFFA6A6A6))))
            .border(1.5.dp, if (enabled) Color(0xFFE59A00) else Color(0xFF8E8E8E), shape)
            .then(if (enabled) Modifier.clickable { SoundManager.playClick(); onClick() } else Modifier)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) Color(0xFF7A4300) else Color(0xFF6E6E6E), fontSize = 20.sp, fontWeight = FontWeight.Black, maxLines = 1)
    }
}


// ---- Delete friend: "Tips" dialog ----
@Composable
private fun UpTipsDialog(text: String, onCancel: () -> Unit, onConfirm: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onCancel) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xFF3CC8A0)).padding(5.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFE2FAF1)).padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Tips", color = Color(0xFF1E9E7A), fontSize = 22.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(14.dp))
                Text(text, color = Color(0xFF666666), fontSize = 20.sp, fontWeight = FontWeight.Black, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Spacer(Modifier.height(20.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF2DD8A8))
                            .clickable { SoundManager.playClick(); onCancel() }, contentAlignment = Alignment.Center
                    ) { Text("Cancel", color = Color(0xFF148A6A), fontSize = 19.sp, fontWeight = FontWeight.Black) }
                    Box(
                        Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFFFC000))
                            .clickable { SoundManager.playClick(); onConfirm() }, contentAlignment = Alignment.Center
                    ) { Text("Confirm", color = Color(0xFFB07A00), fontSize = 19.sp, fontWeight = FontWeight.Black) }
                }
            }
        }
    }
}

// ---- Report User ----
@Composable
internal fun UpReportDialog(name: String, avatar: String, bio: String, onClose: () -> Unit, message: String = "", onSubmit: (String) -> Unit) {
    var reason by remember { mutableStateOf("") }
    val rows = listOf(
        listOf("Porn", "Abuse", "Violence"),
        listOf("Illegal(drugs, cheat, criminal...)", "Fraud"),
        listOf("Sell golds/diamonds/accounts"),
        listOf("Political and religious sensitive"),
        listOf("Impersonate the official"),
        listOf("Child sexual exploitation", "Others")
    )
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF3CC8A0)).padding(5.dp)) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFFE2FAF1))) {
                Box(Modifier.fillMaxWidth().background(Color(0xFF3CC8A0)).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text("Report User", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
                    com.voiceludo.app.ui.voiceparty.GameCloseIcon(28.dp, Modifier.align(Alignment.CenterEnd).clickable { SoundManager.playClick(); onClose() }.padding(horizontal = 14.dp))
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).verticalScroll(rememberScrollState())) {
                    Text("Content", color = Color(0xFF1E9E7A), fontSize = 19.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(6.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.White).padding(10.dp)) {
                        Row { Text("User name: ", color = Color(0xFF3FA383), fontSize = 16.sp, fontWeight = FontWeight.Black); Text(name, color = Color(0xFF555555), fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Profile picture: ", color = Color(0xFF3FA383), fontSize = 16.sp, fontWeight = FontWeight.Black)
                            Box(Modifier.size(56.dp).clip(RoundedCornerShape(4.dp))) { AvatarImage(avatar, 56.dp) }
                        }
                        Spacer(Modifier.height(6.dp))
                        if (message.isNotBlank()) {
                            // Room chat ke message ki report: bio ki jagah wo message dikhao
                            Row { Text("Message: ", color = Color(0xFF3FA383), fontSize = 16.sp, fontWeight = FontWeight.Black); Text(message, color = Color(0xFF555555), fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 4, overflow = TextOverflow.Ellipsis) }
                        } else {
                            Row { Text("Bio: ", color = Color(0xFF3FA383), fontSize = 16.sp, fontWeight = FontWeight.Black); Text(bio.ifBlank { "Nothing" }, color = Color(0xFF555555), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Reason", color = Color(0xFF1E9E7A), fontSize = 19.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(6.dp))
                    rows.forEach { r ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 7.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            r.forEach { t ->
                                val sel = reason == t
                                Box(
                                    Modifier.weight(if (t.length > 14) 2f else 1f).height(38.dp).clip(RoundedCornerShape(12.dp))
                                        .background(if (sel) Color(0xFF3CC8A0) else Color(0xFFC9E6DD))
                                        .clickable { SoundManager.playClick(); reason = t },
                                    contentAlignment = Alignment.Center
                                ) { Text(t, color = if (sel) Color.White else Color(0xFF7A8F89), fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier.align(Alignment.CenterHorizontally).width(190.dp).height(46.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (reason.isBlank()) Color(0xFFBDBDBD) else Color(0xFFFFC000))
                            .clickable(enabled = reason.isNotBlank()) { SoundManager.playClick(); onSubmit(reason) },
                        contentAlignment = Alignment.Center
                    ) { Text("Submit", color = if (reason.isBlank()) Color(0xFF8A8A8A) else Color(0xFF7A4A00), fontSize = 21.sp, fontWeight = FontWeight.Black) }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

// ---------------- Gift Wall: profile ke "Gifts" par tap -> saare mile hue gifts ----------------
// Har gift: tasveer, naam, kitni dafa mila. Sab se zyada wala pehle. Upar kul ginti, game ka close icon.
@Composable
internal fun GiftWallDialog(title: String, gifts: List<ServerMessage.ReceivedGift>, onDismiss: () -> Unit) {
    val list = remember(gifts) { gifts.sortedByDescending { it.count } }
    val total = remember(gifts) { gifts.sumOf { it.count } }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Color(0x99000000))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Column(
                Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.72f).clip(RoundedCornerShape(22.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFFF4FFFB), Color(0xFFDDF4EC))))
                    .border(3.dp, Brush.verticalGradient(listOf(Color(0xFFFFE9A6), Color(0xFFD9A62E))), RoundedCornerShape(22.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
            ) {
                Box(
                    Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF3CC8A0), Color(0xFF1E8A6C))))
                        .padding(vertical = 12.dp, horizontal = 14.dp)
                ) {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                        Text("${list.size} kinds \u2022 $total total", color = Color(0xFFDFFFF3), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    GameCloseIcon(30.dp, Modifier.align(Alignment.CenterEnd).clickable { onDismiss() })
                }
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(4),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(list.size) { i ->
                        val g = list[i]
                        Column(
                            Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White).border(1.dp, Color(0xFFCDEBDF), RoundedCornerShape(12.dp))
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AsyncImage(model = stickerUrl(g.id), contentDescription = g.name, contentScale = ContentScale.Fit, modifier = Modifier.size(52.dp))
                            Spacer(Modifier.height(4.dp))
                            Text(g.name, color = PfTitle, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Box(Modifier.padding(top = 3.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFFCFE5DD)).padding(horizontal = 8.dp, vertical = 1.dp)) {
                                Text("x${g.count}", color = PfTitle, fontSize = 12.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }
    }
}
