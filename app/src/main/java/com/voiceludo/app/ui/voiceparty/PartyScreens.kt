@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.voiceludo.app.ui.voiceparty
import androidx.compose.foundation.basicMarquee
import kotlinx.coroutines.launch
import androidx.compose.ui.composed
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.interaction.collectIsPressedAsState
import com.voiceludo.app.ui.common.OfficialLogo
import com.voiceludo.app.ui.common.safeNavigate
import com.voiceludo.app.ui.common.safePop

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.voiceludo.app.audio.MusicLibrary
import com.voiceludo.app.audio.RoomMusicPlayer
import com.voiceludo.app.audio.VoiceService
import com.voiceludo.app.net.HTTP_BASE
import androidx.compose.animation.core.LinearEasing
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.voiceludo.app.R
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.voiceludo.app.ui.common.AsyncImage
import com.voiceludo.app.net.AppConfigStore
import com.voiceludo.app.ui.common.RemoteArt
import com.voiceludo.app.ui.common.ConfigScreenBackground
import com.voiceludo.app.ui.common.ConfigScreenElements
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.audio.VoiceEngine
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.ui.voiceparty.youtube.YouTubeInlinePlayer
import com.voiceludo.app.ui.voiceparty.youtube.YouTubeRoomPanel
import com.voiceludo.app.ui.voiceparty.youtube.rememberYouTubeRoomHost
import com.voiceludo.app.ui.common.CfgSlot
import com.voiceludo.app.ui.common.cfgElement
import com.voiceludo.app.ui.common.cfgTap
import com.voiceludo.app.ui.common.GiftsDialog
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.ui.common.CfgBgArt
import com.voiceludo.app.ui.common.cfgColor
import kotlinx.coroutines.delay
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlin.random.Random

// ============================================================================
// Party Room (Yalla Ludo jaisa voice room) — Chat button se khulta hai.
//
//   vp_party       -> PartyLobbyScreen : Explore / Hot / My, "Create my room"
//   vp_party_room  -> PartyRoomScreen  : 5 mic seats, chat, live awaz
//
// Backend: party.go  (party_create / party_join / party_seat / party_chat ...)
// Awaz: VoiceEngine (pehle se maujood) — seat par baithte hi mic chalu, baaki sab ko sunai deti hai.
// Design baad mein aap khud badal sakti hain: saare colors/size is file ke upar wale
// constants mein hain.
// ============================================================================

// ---- Colors (yahan se badlo) ----
// Saare rang admin panel se badalte hain: Screens > Voice Party: Lobby > Colors (key: ui_lb_*)
private val LobbyTop: Color get() = cfgColor("lb_top", Color(0xFF1F7A63))
private val LobbyMid: Color get() = cfgColor("lb_mid", Color(0xFF0F5446))
private val LobbyBottom: Color get() = cfgColor("lb_bottom", Color(0xFF0A3F37))
private val TabSelected: Color get() = cfgColor("lb_tabSel", Color(0xFF1FC99A))
private val TabText: Color get() = cfgColor("lb_tabText", Color(0xFF3CC9A2))
private val CardMint: Color get() = cfgColor("lb_myCard", Color(0xFFD8FFF1))
private val LbAccent: Color get() = cfgColor("lb_accent", Color(0xFF3DDDB0))
private val LbRing: Color get() = cfgColor("lb_ring", Color(0xFF2FD3A0))
private val LbMySub: Color get() = cfgColor("lb_mySub", Color(0xFF3F8F78))
private val LbMyName: Color get() = cfgColor("lb_myName", Color(0xFF0E6B50))
private val LbCreateText: Color get() = cfgColor("lb_createText", Color(0xFF7FB3A2))
private val LbCreateCard: Color get() = cfgColor("lb_createCard", Color(0xFFD8FFF1))
private val LbPlusBg: Color get() = cfgColor("lb_plusBg", Color(0xFF0E6B50))
private val LbSubBar: Color get() = cfgColor("lb_subBar", Color(0x66083A30))
private val LbSubSel: Color get() = cfgColor("lb_subSel", Color(0xFF1FC99A))
private val LbSubText: Color get() = cfgColor("lb_subText", Color(0xFF3CC9A2))
private val LbRowBg: Color get() = cfgColor("lb_rowBg", Color(0x55083A30))
private val LbRowName: Color get() = cfgColor("lb_rowName", Color.White)
private val LbRowSub: Color get() = cfgColor("lb_rowSub", Color(0xFF9FE9D2))
private val LbEmptyText: Color get() = cfgColor("lb_emptyText", Color(0xFF2E8F78))
private val YellowBtn = Color(0xFFFFC21A)
private val RoomTop = Color(0xFF05061F)
private val RoomMid = Color(0xFF241A66)
private val RoomBottom = Color(0xFF5A2D9C)
// Har user ke room ka default background (app ke andar bundled — sab ko nazar aata hai)
private const val ROOM_BG = "file:///android_asset/img/room_bg_sunset.jpg"
private val SpeakingGreen = Color(0xFF3DFF9A)

const val PARTY_WELCOME_TEXT = "Welcome to Voice Ludo Party. Please respect each other and chat in a decent manner."

// ============================================================================
// PartyStore — backend ke party messages ek hi jagah jama karta hai (lobby aur room dono dekhte hain)
// ============================================================================
// Room ka chalta Clock (server se). atMs = jab ye update mila (SystemClock.elapsedRealtime) — usse abhi ki ginti nikalte hain.
// Room ka chalta PK Battle (server se). atMs = update milne ka waqt; remaining usi waqt ke baki sec.
// Room ka chalta Gift Scoring (server se). phase "run" | "done". scores = game id -> points.
data class PartyGsState(val phase: String, val dur: Int, val remaining: Int, val scores: Map<Long, Long>, val by: String, val atMs: Long, val gsId: Long = 0L, val ranking: List<ServerMessage.PkRank> = emptyList())
data class PartyPkState(val phase: String, val host: Boolean, val dur: Int, val remaining: Int, val red: Long, val blue: Long, val scores: Map<Long, Long>, val winner: String, val by: String, val atMs: Long, val battleId: Long = 0L, val ranking: List<ServerMessage.PkRank> = emptyList())
data class PartyClockState(val mode: String, val running: Boolean, val value: Int, val total: Int, val by: String, val atMs: Long)
data class PartyChatLine(val name: String, val text: String, val mine: Boolean, val official: Boolean = false, val gift: PartyGiftLine? = null, val avatar: String = "", val royal: Int = 0, val vip: String = "", val image: String = "", val officialUser: Boolean = false, val replyName: String = "", val replyText: String = "", val gameId: Long = 0L, val replyGid: Long = 0L,
    // Room Activity (room_activity.go) chat ke andar card ki tarah — naye message aate hi baaqi chat ke saath upar khisakti hai
    val act: ServerMessage.RoomAct? = null)
// Chat mein khadi rehne wali gift line (room chhodne par chat ke saath saaf ho jati hai)
data class PartyGiftLine(val giftId: String, val giftName: String, val count: Int, val toName: String, val fromGameId: Long, val toGameId: Long, val fromAvatar: String = "", val royal: Int = 0, val vip: String = "")
// Koi room mein aaya -> chat ke upar 3 sec "entered the room" effect (DP + role + naam). seq har baar naya, taake wohi banda dobara aaye to bhi dikhe.
// Mic par baithne ka Royal animation: nonce har naye baithne par badalta hai, royal = 3..5
data class PartyTakeMicEvent(val nonce: Long, val royal: Int)

data class PartyJoinBanner(val name: String, val avatar: String, val role: String, val seq: Long, val royal: Int = 0, val vip: String = "", val gameId: Long = 0L, val officialUser: Boolean = false)

// RecentRooms — jin rooms mein aap pichli baar gaye (lobby ke "Recently" tab ke liye), app band hone par bhi yaad rehte hain.
object RecentRooms {
    private val PREFS: String get() = "voiceludo_recent_rooms_${BackendClient.gameId}"
    private const val KEY = "rooms"
    private const val MAX = 15
    fun load(ctx: android.content.Context): List<ServerMessage.PartyRoomItem> {
        val raw = ctx.applicationContext.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getString(KEY, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ServerMessage.PartyRoomItem(o.optString("id"), o.optString("name"), 0, o.optLong("owner"), o.optString("avatar"), official = o.optBoolean("official", false))
            }
        } catch (e: Exception) { emptyList() }
    }
    fun clear(ctx: android.content.Context) {
        ctx.applicationContext.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit().clear().apply()
    }
    // Naya room sabse upar; wahi room dobara aaye to purani jagah se hat kar upar aata hai.
    fun add(ctx: android.content.Context, r: ServerMessage.PartyRoomItem) {
        if (r.roomId.isBlank()) return
        val list = (listOf(r) + load(ctx).filter { it.roomId != r.roomId }).take(MAX)
        val arr = org.json.JSONArray()
        list.forEach { x ->
            arr.put(org.json.JSONObject().put("id", x.roomId).put("name", x.name).put("owner", x.ownerGameId).put("avatar", x.avatar).put("official", x.official))
        }
        ctx.applicationContext.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }
}

object PartyStore {
    var clock by mutableStateOf<PartyClockState?>(null)
    var lucky by mutableStateOf<PartyLuckyState?>(null) // Lucky Draw (null = koi draw nahi); server se aata hai
    var pk by mutableStateOf<PartyPkState?>(null) // PK Battle (null = koi battle nahi)
    var gs by mutableStateOf<PartyGsState?>(null) // Gift Scoring (null = band)
    var state by mutableStateOf<ServerMessage.PartyState?>(null)
        private set
    var rooms by mutableStateOf<List<ServerMessage.PartyRoomItem>>(emptyList())
        private set
    // Is ID ka apna permanent room (server batata hai). Khali = abhi tak room nahi banaya.
    var myRoomId by mutableStateOf("")
        private set
    // Mere room ki poori detail (naam, DP, members) — lobby ke "My" card ke liye.
    var myRoom by mutableStateOf<ServerMessage.PartyRoomItem?>(null)
        private set
    // Jin rooms ka club (Members) join kiya hai — lobby ke "Joined" tab ke liye.
    var joinedRooms by mutableStateOf<List<ServerMessage.PartyRoomItem>>(emptyList())
        private set
    var closedReason by mutableStateOf<String?>(null)
    // "Keep" dabane par room chalta rehta hai (home par chhota bubble); true = room abhi band nahi karna
    var kept by mutableStateOf(false)
    // Mera mic ON/OFF (mic icon). Room screen band hone (Keep) aur wapas aane par bhi yahi rehta hai; default OFF —
    // mic tab hi chalta hai jab user khud ON kare. Room chhodne (reset / fullReset) par wapas OFF.
    var userMicOn by mutableStateOf(false)
    // MIC AUTO-ON BUG FIX: mic sirf tab ON hota hai jab user KHUD seat par baithe (seat par tap / mic invite accept).
    // Net lag, background se wapas aana, reconnect ya auto-rejoin par seat wapas mile to mic HAMESHA MUTE rehta hai.
    @Volatile private var seatIntentAt = 0L
    fun markSeatByUser() { seatIntentAt = System.currentTimeMillis() }
    fun consumeSeatIntent(): Boolean {
        val ok = seatIntentAt > 0L && System.currentTimeMillis() - seatIntentAt < 10_000L
        seatIntentAt = 0L
        return ok
    }
    // Mic foran band (UI state + asli audio capture dono)
    fun forceMicOff() {
        userMicOn = false
        com.voiceludo.app.audio.VoiceEngine.setMic(false)
    }
    init {
        // Net/background ke baad auto-rejoin: chhota jhatka -> mic jaisa tha waisa (server ko bhi wahi batao);
        // der tak bahar raha -> mic MUTE.
        BackendClient.onPartyRejoin = { shortBlip ->
            if (shortBlip) BackendClient.partyMic(userMicOn) else forceMicOff()
        }
    }
    // Room panel / settings ka data (server "party_info") — panel khulte hi BackendClient.partyInfo() se aata hai.
    var info by mutableStateOf<ServerMessage.PartyInfo?>(null)
        private set
    // Room ke andar server se aaya notice/error (toast ke liye) — room screen dikha kar null kar deti hai.
    var notice by mutableStateOf<String?>(null)
    var joinBanner by mutableStateOf<PartyJoinBanner?>(null)
    // Room Activity (room_activity.go): lagi hui activity + kab card dikhana hai (nanoTime; 0 = nahi)
    var roomAct by mutableStateOf<ServerMessage.RoomAct?>(null)
    var roomActShow by mutableStateOf(0L)
    private var pendingActLine: ServerMessage.RoomAct? = null
    // Activity ka card chat mein (purana activity card hata kar naya, taake ek hi rahe)
    private fun addActLine(a: ServerMessage.RoomAct) {
        chat.removeAll { it.act != null }
        chat.add(PartyChatLine(a.by, a.title, mine = false, gameId = a.byGid, act = a))
    }
    // Owner/admin ka mic par bulaawa (dialog dikhane ke liye)
    var invite by mutableStateOf<ServerMessage.PartyInvite?>(null)
    // Owner/admin ki taraf se room ka member banne ki invitation (Set Role)
    var memberInvite by mutableStateOf<ServerMessage.PartyMemberInvite?>(null)
    val chat = mutableStateListOf<PartyChatLine>()
    // Room mein aaye stickers ki line (StickerOverlay ek ek karke dikhata hai)
    val stickerQueue = mutableStateListOf<PartyStickerEvent>()
    // Mic emoji: seat index -> chal raha emoji (us seat ki DP ke upar GIF 2 baar chalti hai)
    val emoji = androidx.compose.runtime.mutableStateMapOf<Int, PartyEmojiEvent>()
    // Royal 3/4/5 wala mic par baithe to: seat index -> animation (room ke SAB users apni screen par dekhte hain)
    val takeMic = androidx.compose.runtime.mutableStateMapOf<Int, PartyTakeMicEvent>()
    // Bade gift ki patti (sab rooms mein upar chalti hai)
    val bannerQueue = mutableStateListOf<GiftBannerEvent>()

    private val main = Handler(Looper.getMainLooper())
    private var registered = false
    // Chat / gift ka record: usi room mein wapas aao (background se, reconnect se, ya bahar ja kar, kitni bhi der baad)
    // to kayam rehta hai. Sirf doosre room mein jaane par (ya doosre account se login par) naya shuru hota hai.
    private var chatRoomId: String? = null
    private var chatOwnerGameId = 0L

    fun ensure() {
        if (registered) return
        registered = true
        BackendClient.addListener { msg -> main.post { handle(msg) } }
    }

    private fun handle(msg: ServerMessage) {
        when (msg) {
            is ServerMessage.PartyState -> {
                // Koi Royal 3/4/5 user naya mic par baitha? (pehla snapshot / room badalna skip — sirf asli baithna)
                val prevState = state
                // Room mein naye sire se aaye (pehla snapshot) -> mic band; user khud seat par baithe tab hi ON
                if (prevState == null || prevState.roomId != msg.roomId) forceMicOff()
                // Doosre room ki Activity yahan na dikhe
                if (roomAct != null && roomAct?.roomId != msg.roomId) { roomAct = null; roomActShow = 0L }
                // Ek room se doosre room mein gaye (Keep karke ya seedha): purane room ka local music bhi band — naye room mein na chale
                if (prevState != null && prevState.roomId != msg.roomId) {
                    runCatching { com.voiceludo.app.audio.RoomMusicPlayer.stop() }
                }
                if (prevState != null && prevState.roomId == msg.roomId) {
                    msg.seats.forEachIndexed { i, s ->
                        if (s.taken && s.royal >= 3) {
                            val old = prevState.seats.getOrNull(i)
                            if (old != null && (!old.taken || old.gameId != s.gameId)) {
                                takeMic[i] = PartyTakeMicEvent(System.nanoTime(), s.royal.coerceAtMost(5))
                            }
                        }
                    }
                }
                // Seat khali hui ya uspar doosra banda baitha: us seat ka adhura/purana emoji hata do, warna naya
                // baithne wale ki DP par purani GIF apne aap chal padti hai (overlay sirf baithe huye seat par hi hat-ta tha).
                if (prevState != null && prevState.roomId == msg.roomId) {
                    for (i in 0 until msg.seats.size) {
                        val ns = msg.seats[i]
                        val os = prevState.seats.getOrNull(i)
                        if (!ns.taken || os == null || !os.taken || os.gameId != ns.gameId) emoji.remove(i)
                    }
                } else emoji.clear()
                if (state?.roomId != msg.roomId) {
                    takeMic.clear()
                    val sameRoomSameUser = chatRoomId == msg.roomId && chatOwnerGameId == BackendClient.gameId
                    if (!sameRoomSameUser) chat.clear()
                    chatRoomId = msg.roomId
                    chatOwnerGameId = BackendClient.gameId
                    info = null; joinBanner = null
                    clock = null // naye room ka clock server join ke baad bhejta hai
                    lucky = null
                    pk = null    // naye room ka PK bhi server join ke baad bhejta hai
                    gs = null
                }
                state = msg
                closedReason = null
                pendingActLine?.let { if (it.roomId == msg.roomId) addActLine(it) }
                pendingActLine = null
                RoyalFxStore.prefetchFor(msg.users.map { it.royal })
            }
            is ServerMessage.PartyChatClear -> chat.clear()
            is ServerMessage.PartyGs -> gs =
                if (!msg.active) null
                else PartyGsState(msg.phase, msg.dur, msg.remaining, msg.scores, msg.by, android.os.SystemClock.elapsedRealtime(), msg.gsId, msg.ranking)
            is ServerMessage.PartyPk -> pk =
                if (!msg.active) null
                else PartyPkState(msg.phase, msg.host, msg.dur, msg.remaining, msg.red, msg.blue, msg.scores, msg.winner, msg.by, android.os.SystemClock.elapsedRealtime(), msg.battleId, msg.ranking)
            is ServerMessage.PartyLucky -> lucky =
                if (msg.status.isBlank()) null
                else PartyLuckyState(msg.mode, msg.participants, msg.count, msg.by, msg.candidates, msg.rounds, android.os.SystemClock.elapsedRealtime() - msg.elapsed)
            is ServerMessage.PartyClock -> clock =
                if (msg.mode.isBlank()) null
                else PartyClockState(msg.mode, msg.running, msg.value, msg.total, msg.by, android.os.SystemClock.elapsedRealtime())
            is ServerMessage.PartyChatMsg -> {
                chat.add(PartyChatLine(msg.name, msg.text, msg.gameId != 0L && msg.gameId == BackendClient.gameId, msg.official, avatar = msg.avatar, royal = msg.royal, vip = msg.vip, image = msg.image, officialUser = msg.officialUser, replyName = msg.replyName, replyText = msg.replyText, gameId = msg.gameId, replyGid = msg.replyGid))
                if (chat.size > 150) repeat(30) { chat.removeAt(0) } // size har message par badalta rahe (auto-scroll isi par chalta hai)
            }
            is ServerMessage.PartyEmoji -> if (state != null && msg.seat in 0..14) {
                emoji[msg.seat] = PartyEmojiEvent(System.nanoTime(), msg.emojiId)
            }
            is ServerMessage.PartySticker -> if (state != null) {
                stickerQueue.add(PartyStickerEvent(System.nanoTime(), msg.name, msg.stickerId, msg.count))
                while (stickerQueue.size > 6) stickerQueue.removeAt(0)
            }
            is ServerMessage.PartyGift -> if (state != null) {
                // Dene wale ki DP (room ki list / mic seats se), taake wo chat line mein dikhe — baad mein room chhod de to bhi
                val fromAv = state?.users?.firstOrNull { it.gameId == msg.gameId }?.avatar?.takeIf { it.isNotBlank() }
                    ?: state?.seats?.firstOrNull { it.taken && it.gameId == msg.gameId }?.avatar ?: ""
                chat.add(PartyChatLine(
                    msg.name, "", msg.gameId != 0L && msg.gameId == BackendClient.gameId,
                    gift = PartyGiftLine(
                        msg.giftId, msg.giftName, msg.count, msg.toName, msg.gameId, msg.toGameId, fromAv,
                        // Dene wale ka Royal / VIP (server bhejta hai; na aaye to room ki list se)
                        royal = if (msg.royal > 0) msg.royal else (state?.users?.firstOrNull { it.gameId == msg.gameId }?.royal ?: 0),
                        vip = msg.vip.ifBlank { state?.users?.firstOrNull { it.gameId == msg.gameId }?.vip ?: "" }
                    )
                ))
                if (chat.size > 150) repeat(30) { chat.removeAt(0) } // size har message par badalta rahe (auto-scroll isi par chalta hai)
                // 17 (ya panel ka money_rain_min) ya zyada gift ek saath: lal LUDO money-gun 2 baar aakar paise udati hai aur chali jati hai
                if (msg.count >= MoneyRain.minGifts()) MoneyRain.fire()
                // Admin panel se lagi gift video phone mein ho to wahi chalti hai (count baar, max anim_max); warna purana sticker animation
                if (!GiftVideoQueue.enqueue(msg.anim, msg.snd, msg.vol, msg.count, msg.animMax)) {
                    stickerQueue.add(PartyStickerEvent(System.nanoTime(), msg.name, msg.giftId, msg.count, msg.toName))
                    while (stickerQueue.size > 6) stickerQueue.removeAt(0)
                }
                // "You received N diamonds" wala message ab nahi dikhta (user ki request)
            }
            is ServerMessage.PartyGiftBanner -> if (state != null) {
                bannerQueue.add(GiftBannerEvent(System.nanoTime(), msg.name, msg.toName, msg.giftId, msg.giftName, msg.count, msg.roomId, msg.officialUser))
                while (bannerQueue.size > 5) bannerQueue.removeAt(0)
            }
            is ServerMessage.PartyGifts -> {
                giftPrices.clear()
                msg.gifts.forEach { giftPrices[it.id] = it }
                giftTabSmallMax = msg.tabSmallMax
                giftTabBigMin = msg.tabBigMin
            }
            is ServerMessage.RoomAct -> {
                roomAct = if (msg.none) null else msg
                if (msg.none) chat.removeAll { it.act != null } // activity hata di gayi -> chat se bhi
                else if (msg.show) {
                    roomActShow = System.nanoTime()
                    // Chat mein card: room ka state aa chuka ho to abhi, warna state aate hi (warna naya room chat saaf kar deta)
                    if (state?.roomId == msg.roomId) addActLine(msg) else pendingActLine = msg
                }
            }
            is ServerMessage.PartyJoin -> if (state != null) {
                joinBanner = PartyJoinBanner(msg.name, msg.avatar, msg.role, System.nanoTime(), msg.royal, msg.vip, msg.gameId, msg.officialUser)
                RoyalFxStore.prefetchFor(listOf(msg.royal))
            }
            is ServerMessage.PartyRooms -> { rooms = msg.rooms; myRoomId = msg.myRoomId; myRoom = msg.myRoom; joinedRooms = msg.joinedRooms }
            is ServerMessage.PartyInfo -> {
                info = msg
                if (msg.notice.isNotBlank()) notice = msg.notice
            }
            is ServerMessage.PartyInvite -> if (state != null) invite = msg
            is ServerMessage.PartyMemberInvite -> if (state != null) memberInvite = msg
            // Official restriction ka error toast nahi — countdown wala dialog dikhta hai (RestrictUi.kt)
            is ServerMessage.Err -> if (state != null && !RestrictStore.isRestrictError(msg.message)) notice = msg.message
            is ServerMessage.PartyClosed -> {
                // kick/block ki wajah (server pehle error bhejta hai) lobby par toast ke liye
                notice?.let { closedReason = it; notice = null }
                state = null
                info = null
                forceMicOff()
            }
            // Reconnect + auto-rejoin chal raha ho to room se bahar nahi phenkte (BackendClient.partyRejoin).
            is ServerMessage.ConnectionClosed -> if (state != null && !BackendClient.partyRejoin) {
                forceMicOff()
                state = null
                closedReason = "Connection lost. Please try again."
            }
            else -> {}
        }
    }

    // Doosre ID se login / logout par: pichle user ka sab kuch (chat, rooms, list) saaf — kuch bhi naye user ko nahi dikhta.
    fun fullReset() {
        com.voiceludo.app.ui.voiceparty.youtube.YouTubeRoomHostHolder.destroy() // room chhoda: YouTube player bhi band
        state = null
        info = null
        joinBanner = null
        invite = null
        memberInvite = null
        notice = null
        closedReason = null
        kept = false
        userMicOn = false
        clock = null
        lucky = null
        pk = null
        gs = null
        chat.clear()
        stickerQueue.clear()
        emoji.clear()
        bannerQueue.clear()
        rooms = emptyList()
        myRoomId = ""
        myRoom = null
        joinedRooms = emptyList()
        chatRoomId = null
        chatOwnerGameId = 0L
    }

    fun reset() {
        com.voiceludo.app.ui.voiceparty.youtube.YouTubeRoomHostHolder.destroy() // room chhoda: YouTube player bhi band
        // Room left: chat saaf, taake dobara aane par room clean mile (purani chat / gift lines nahi)
        clock = null
        lucky = null
        pk = null
        gs = null
        chat.clear()
        chatRoomId = null
        chatOwnerGameId = 0L
        state = null
        info = null
        joinBanner = null
        invite = null
        memberInvite = null
        notice = null
        userMicOn = false
        // chat ko yahan saaf nahi karte — wapas usi room mein aane par purana record dikhta rahe
        stickerQueue.clear()
        emoji.clear()
        bannerQueue.clear()
    }
}

// ============================================================================
// Chhote drawn icons (koi extra library / image nahi chahiye)
// ============================================================================
@Composable
internal fun BlankAvatar(size: Dp, bg: Color = Color(0xFFDADADA), fg: Color = Color(0xFFB4B4B4)) {
    Canvas(modifier = Modifier.size(size).clip(CircleShape).background(bg)) {
        val w = this.size.width
        val h = this.size.height
        drawCircle(fg, radius = w * 0.19f, center = Offset(w / 2f, h * 0.38f))
        drawCircle(fg, radius = w * 0.36f, center = Offset(w / 2f, h * 1.02f))
    }
}

// Server kabhi relative path ("/a/xyz.jpg") bhejta hai to Coil use nahi kholta — pura URL bana do.
internal fun absAvatarUrl(u: String): String = if (u.startsWith("/")) HTTP_BASE + u else u

@Composable
internal fun AvatarImage(url: String, size: Dp, gameId: Long = 0L) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        if (url.isBlank()) {
            BlankAvatar(size)
        } else {
            // DP load fail ho (network / server 503 / timeout / bahut saari images ek saath) to khali na rahe:
            // 2s, 4s, 6s baad khud dobara koshish (max 3). Coil fail ko yaad nahi rakhta, naya request dobara maangta hai.
            val ctx = androidx.compose.ui.platform.LocalContext.current
            var attempt by remember(url) { mutableStateOf(0) }
            var failed by remember(url) { mutableStateOf(false) }
            LaunchedEffect(failed, attempt) {
                if (failed && attempt < 3) {
                    delay(2000L * (attempt + 1))
                    failed = false
                    attempt += 1
                }
            }
            val req = remember(url, attempt) {
                coil.request.ImageRequest.Builder(ctx).data(absAvatarUrl(url))
                    .setParameter("retry", attempt, null) // memoryCacheKey=null: cache key nahi badalta, sirf request alag
                    .build()
            }
            Box(Modifier.size(size).clip(CircleShape).background(Color(0xFFDADADA))) {
                AsyncImage(
                    model = req, contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    onError = { failed = true }
                )
            }
        }
        // ID badge GIF ab DP par nahi — ID number ki jagah dikhti hai (GameIdLabel)
    }
}

// Tier t ki ID-hadd (idbadge_max<t>). Key ka case / beech ke "_" / space ka farq nahi padta
// ("idBadge_max2", "idbadge max 2", "IDBADGE_MAX2" sab chalte hain), value mein comma/space bhi chal jata hai ("9,999").
private fun idBadgeMax(t: Int): Long? {
    val want = "idbadgemax$t"
    val s = AppConfigStore.config.settings
    val raw = s["idbadge_max$t"] ?: s.entries.firstOrNull { (k, _) ->
        k.lowercase().filter { it.isLetterOrDigit() } == want
    }?.value ?: return ID_BADGE_DEFAULT_MAX[t] // panel mein hadd na likhi ho to bhi GIF dikhe (default)
    return raw.filter { it.isDigit() }.toLongOrNull()?.takeIf { it > 0L }
}

// Admin panel mein "Is ID tak" khali ho to: GIF 3 = 3 digit tak (999), GIF 2 = 4 digit (9999), GIF 1 = 5 digit (99999).
// (Pehle hadd khali hone par GIF kabhi nahi dikhti thi.) Panel mein number likho to wohi chalta hai.
private val ID_BADGE_DEFAULT_MAX = mapOf(1 to 99_999L, 2 to 9_999L, 3 to 999L)

// ID badge GIF ki image: admin panel (Layout > Home > ID badge GIF 1/2/3) mein lagi ho to wohi, warna APK ke andar wali
// default GIF (assets/idbadge/level1..3.gif: 1 = purple, 2 = gulabi-sunehri, 3 = laal-sunehri). Pehle panel mein GIF
// upload na hone par chhote / custom ID par koi GIF nahi aati thi — ab hamesha aati hai.
internal fun idBadgeImage(t: Int): String {
    if (t !in 1..3) return ""
    return AppConfigStore.element("idBadge$t").image.ifBlank { "file:///android_asset/idbadge/level$t.gif" }
}

// Kis ID ko badge mila: 0 = nahi, 1..3 = tier.
// Pehle tiers 3 -> 2 -> 1 ki fixed tarteeb mein dekhe jaate the, isliye agar hadd ulti likhi ho (max2 > max1)
// ya kisi tier ki GIF khali ho to doosre tier ki GIF kabhi nahi aati thi. Ab: jis tier ki hadd mein ID aati hai
// unmein se SABSE CHHOTI hadd wala tier (sabse khaas range) jeet'ta hai — tarteeb koi bhi ho.
// needImage = true: sirf wo tier jiski GIF admin mein lagi ho (khali GIF wala tier agle tier ko na roke).
internal fun idBadgeTier(gameId: Long, needImage: Boolean = false): Int {
    if (gameId <= 0L) return 0
    // Admin ne "Custom ID" page par is ID ke liye GIF khud chuni ho to wohi (digits ka niyam nahi lagta).
    // 0 = admin ne "koi GIF nahi" chuna. Chuni hui GIF ki image khali ho to sada ID (koi aur GIF nahi lagti).
    AppConfigStore.config.idBadges[gameId]?.let { pick ->
        if (pick !in 1..3) return 0
        if (needImage && idBadgeImage(pick).isBlank()) return 0
        return pick
    }
    var best = 0
    var bestMax = Long.MAX_VALUE
    for (t in 1..3) {
        val max = idBadgeMax(t) ?: continue
        if (gameId > max || max >= bestMax) continue
        if (needImage && idBadgeImage(t).isBlank()) continue
        best = t; bestMax = max
    }
    return best
}

// Har GIF ke number ka rang (admin: Settings > ID badge card > "Number ka rang", keys idbadge_color1..3).
// Khali chhoro to default: GIF 1 = peela, GIF 2 = firozi, GIF 3 = neela.
private val ID_BADGE_DEFAULT_COLOR = mapOf(1 to Color(0xFFFFD23F), 2 to Color(0xFF2EE6D6), 3 to Color(0xFF3FA8FF))

internal fun idBadgeColor(t: Int): Color {
    val def = ID_BADGE_DEFAULT_COLOR[t] ?: Color(0xFF3FA8FF)
    val raw = AppConfigStore.config.settings["idbadge_color$t"].orEmpty().trim()
    if (raw.isEmpty()) return def
    return com.voiceludo.app.ui.common.parseConfigColor(if (raw.startsWith("#")) raw else "#$raw", def)
}

// Badge wale ID ka sirf NUMBER (GIF khud "ID" hai): bada, tier ke rang ki gradient, halka saaya taake har background par padha jaye
@Composable
internal fun StyledIdText(gameId: Long, fontSize: TextUnit, tier: Int) {
    val c = idBadgeColor(tier)
    Text(
        "$gameId",
        fontSize = fontSize * 1.1f,
        fontWeight = FontWeight.Black,
        maxLines = 1,
        style = TextStyle(
            brush = Brush.verticalGradient(
                listOf(
                    androidx.compose.ui.graphics.lerp(c, Color.White, 0.55f),
                    c,
                    androidx.compose.ui.graphics.lerp(c, Color.Black, 0.22f)
                )
            ),
            shadow = Shadow(color = Color(0x99000000), offset = Offset(0f, 1.5f), blurRadius = 3f)
        )
    )
}

// ID ki JAGAH ID badge (Unique ID): admin panel ki "ID badge GIF" (Layout > Home > ID badge GIF 1/2/3) — chhote ID wale
// har jagah (profile, room card, room ki list, room ka owner ID, search, game ka player card...) yahi dekhte hain.
//   - Chokor GIF (jis ke andar "ID" likha hai): "ID:" lafz ki JAGAH GIF, saath mein sirf number us tier ke rang mein.
//   - Chaudi GIF (patti, chaurai >= 1.8x unchai): GIF peeche, number us ke upar beech mein (tier ke rang mein).
// Tier / GIF na ho to pehle jaisa sada "ID:123" text (color / size wahi jo jagah deti hai).
@Composable
internal fun GameIdLabel(
    gameId: Long, fontSize: TextUnit, color: Color, fontWeight: FontWeight = FontWeight.Bold,
    prefix: String = "ID:", modifier: Modifier = Modifier
) {
    val t = idBadgeTier(gameId, needImage = true)
    if (t == 0) {
        Text("$prefix$gameId", color = color, fontSize = fontSize, fontWeight = fontWeight, maxLines = 1, modifier = modifier)
        return
    }
    val img = idBadgeImage(t)
    var aspect by remember(img) { mutableStateOf(0f) }
    val h = (fontSize.value * 2.1f).dp
    if (aspect >= 1.8f) {
        Box(modifier.height(h).widthIn(min = h * aspect.coerceAtMost(4f)), contentAlignment = Alignment.Center) {
            RemoteArt(img, Modifier.matchParentSize(), ContentScale.FillBounds, onAspect = { aspect = it })
            Box(Modifier.padding(horizontal = h * 0.55f)) { StyledIdText(gameId, fontSize, t) }
        }
    } else {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            // GIF hi "ID" hai — is ke baad "ID:" dobara nahi likhte
            RemoteArt(img, Modifier.size(h * 1.15f), ContentScale.Fit, onAspect = { aspect = it })
            Spacer(Modifier.width(1.dp))
            StyledIdText(gameId, fontSize, t)
        }
    }
}

// Kisi line ke andar "ID:123" ho (jaise "Admin ⭐ • ID:123" ya "ID:123 • Banned") to sirf us hisse ki jagah
// GameIdLabel (GIF + rangeen number); baaki text waisa hi. Badge na ho to poori line sada Text.
@Composable
internal fun TextWithGameId(
    text: String, gameId: Long, color: Color, fontSize: TextUnit, fontWeight: FontWeight = FontWeight.Bold,
    modifier: Modifier = Modifier
) {
    val m = if (gameId > 0L && idBadgeTier(gameId, needImage = true) > 0)
        Regex("ID: ?$gameId(?!\\d)").find(text) else null
    if (m == null) {
        Text(text, color = color, fontSize = fontSize, fontWeight = fontWeight, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
        return
    }
    val before = text.substring(0, m.range.first)
    val after = text.substring(m.range.last + 1)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (before.isNotEmpty()) Text(before, color = color, fontSize = fontSize, fontWeight = fontWeight, maxLines = 1)
        GameIdLabel(gameId, fontSize, color, fontWeight)
        if (after.isNotEmpty()) Text(after, color = color, fontSize = fontSize, fontWeight = fontWeight, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ID badge: chhote game ID wale users ki DP par GIF. Admin panel: idBadge1..3 (GIF) + settings idbadge_max1..3 (ID ki hadd).
// ID <= idbadge_max3 -> idBadge3, ID <= idbadge_max2 -> idBadge2, ID <= idbadge_max1 -> idBadge1; baaki par kuch nahi.
@Composable
internal fun IdBadgeOverlay(gameId: Long, size: Dp) {
    val t = idBadgeTier(gameId, needImage = true)
    if (t == 0) return
    RemoteArt(idBadgeImage(t), Modifier.size(size * 1.35f), ContentScale.Fit)
}

// Room ki DP: gol nahi, rounded square (chaar kone wala dabba)
@Composable
internal fun RoomDpImage(url: String, size: Dp, corner: Dp = size * 0.2f) {
    Box(Modifier.size(size).clip(RoundedCornerShape(corner)).background(Color(0xFFDADADA)), contentAlignment = Alignment.Center) {
        if (url.isBlank()) {
            BlankAvatar(size * 0.7f)
        } else {
            AsyncImage(
                model = absAvatarUrl(url), contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun SearchIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        drawCircle(color, radius = w * 0.28f, center = Offset(w * 0.42f, w * 0.42f), style = Stroke(w * 0.1f))
        drawLine(color, Offset(w * 0.63f, w * 0.63f), Offset(w * 0.88f, w * 0.88f), strokeWidth = w * 0.1f, cap = StrokeCap.Round)
    }
}

@Composable
private fun PowerIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        drawArc(
            color, startAngle = -55f, sweepAngle = 290f, useCenter = false,
            topLeft = Offset(w * 0.17f, w * 0.2f), size = Size(w * 0.66f, w * 0.66f),
            style = Stroke(w * 0.09f, cap = StrokeCap.Round)
        )
        drawLine(color, Offset(w * 0.5f, w * 0.08f), Offset(w * 0.5f, w * 0.5f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
    }
}

@Composable
private fun MicIcon(size: Dp, color: Color, slash: Boolean = false) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        drawRoundRect(
            color, topLeft = Offset(w * 0.36f, w * 0.1f), size = Size(w * 0.28f, w * 0.46f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.14f, w * 0.14f)
        )
        drawArc(
            color, startAngle = 0f, sweepAngle = 180f, useCenter = false,
            topLeft = Offset(w * 0.24f, w * 0.26f), size = Size(w * 0.52f, w * 0.4f),
            style = Stroke(w * 0.06f, cap = StrokeCap.Round)
        )
        drawLine(color, Offset(w * 0.5f, w * 0.66f), Offset(w * 0.5f, w * 0.84f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.36f, w * 0.86f), Offset(w * 0.64f, w * 0.86f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
        if (slash) drawLine(Color(0xFFFF5A5A), Offset(w * 0.15f, w * 0.15f), Offset(w * 0.85f, w * 0.85f), strokeWidth = w * 0.07f, cap = StrokeCap.Round)
    }
}

@Composable
private fun PersonIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        drawCircle(color, radius = w * 0.2f, center = Offset(w / 2f, w * 0.32f))
        drawArc(
            color, startAngle = 180f, sweepAngle = 180f, useCenter = true,
            topLeft = Offset(w * 0.16f, w * 0.58f), size = Size(w * 0.68f, w * 0.7f)
        )
    }
}

@Composable
private fun HouseIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val roof = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.5f, h * 0.12f)
            lineTo(w * 0.92f, h * 0.5f)
            lineTo(w * 0.08f, h * 0.5f)
            close()
        }
        drawPath(roof, color)
        drawRect(color, topLeft = Offset(w * 0.18f, h * 0.5f), size = Size(w * 0.64f, h * 0.38f))
        drawRect(Color(0xFF0F5446), topLeft = Offset(w * 0.43f, h * 0.62f), size = Size(w * 0.14f, h * 0.26f))
    }
}

private fun toast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

// Gift bhejne ke baad server ke jawab ka intezar. Jawab (gift / wallet) aaye => onOk (sheet ab band hogi).
// Error aaye ya 4 second mein kuch na aaye => sheet khuli rehti hai taake user dobara koshish kar sake.
// Timeout ka matlab: server (Railway) par purana backend chal raha hai jo party_gift samajhta hi nahi.
private var giftPending = false

private fun giftReplyWatch(ctx: Context, onOk: () -> Unit) {
    giftPending = true
    val done = java.util.concurrent.atomic.AtomicBoolean(false)
    lateinit var l: (ServerMessage) -> Unit
    l = { m ->
        if (!done.get()) {
            when (m) {
                is ServerMessage.PartyGift, is ServerMessage.Wallet -> {
                    done.set(true); giftPending = false
                    BackendClient.removeListener(l)
                    onOk()
                }
                is ServerMessage.Err -> {
                    done.set(true); giftPending = false
                    BackendClient.removeListener(l)
                }
                else -> {}
            }
        }
    }
    BackendClient.addListener(l)
    Handler(Looper.getMainLooper()).postDelayed({
        if (done.compareAndSet(false, true)) {
            giftPending = false
            BackendClient.removeListener(l)
            Toast.makeText(ctx, "Server did not reply to the gift. The backend on Railway needs the latest update.", Toast.LENGTH_LONG).show()
        }
    }, 4000L)
}

// "Everyone": room ke har active bande ko ek-ek karke gift bhejta hai (server har gift ki price/balance khud check karta hai).
// Ek ka jawab aane ke baad agla jata hai. Server error de (jaise balance kam) ya 4 sec jawab na aaye to ruk jata hai.
private fun giftToEveryone(ctx: Context, giftId: String, count: Int, targets: List<Long>, fromBag: Boolean = false, onOk: () -> Unit) {
    if (targets.isEmpty()) { toast(ctx, "There is no one else in the room"); return }
    giftPending = true
    val main = Handler(Looper.getMainLooper())
    val me = BackendClient.gameId
    var idx = 0
    var sent = 0
    var listener: ((ServerMessage) -> Unit)? = null
    var timeout: Runnable? = null
    fun finish(failed: Boolean) {
        listener?.let { BackendClient.removeListener(it) }
        timeout?.let { main.removeCallbacks(it) }
        giftPending = false
        if (!failed) onOk()
        else Toast.makeText(
            ctx,
            if (sent == 0) "Gift could not be sent" else if (fromBag) "Gift sent to $sent of ${targets.size} people, then your Backpack ran out." else "Gift sent to $sent of ${targets.size} people, then stopped. Check your balance.",
            Toast.LENGTH_LONG
        ).show()
    }
    fun sendNext() {
        if (idx >= targets.size) { finish(false); return }
        if (fromBag) BackendClient.partyGiftBag(giftId, count, targets[idx], all = true) // Backpack se, har bande ko
        else BackendClient.partyGift(giftId, count, targets[idx], all = true) // "Everyone": PK points mein nahi ginta
        timeout?.let { main.removeCallbacks(it) }
        val t = Runnable { finish(true) }
        timeout = t
        main.postDelayed(t, 4000L)
    }
    val l: (ServerMessage) -> Unit = { m ->
        main.post {
            if (giftPending) {
                when {
                    m is ServerMessage.PartyGift && m.gameId == me && idx < targets.size && m.toGameId == targets[idx] -> { sent++; idx++; sendNext() }
                    m is ServerMessage.Err -> finish(true)
                }
            }
        }
    }
    listener = l
    BackendClient.addListener(l)
    sendNext()
}

// ============================================================================
// 1) LOBBY — "Create my room" wali screen (aap ki pehli photo jaisi)
// ============================================================================
@Composable
fun PartyLobbyScreen(navController: NavController) {
    val context = LocalContext.current
    PartyStore.ensure()

    var topTab by remember { mutableStateOf("My") }          // Explore | Hot | My
    var subTab by remember { mutableStateOf("Joined") }       // Recently | Joined | Following | Friends
    // Room list hamesha TOP se dikhe: tab badle ya list refresh ho to scroll upar (index 0) par le jao,
    // taake upar wale rooms nazar aayein (user: neeche se shuru hote hain, upar wale nahi dikhte).
    val roomGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    androidx.compose.runtime.LaunchedEffect(topTab, subTab) {
        try { roomGridState.scrollToItem(0) } catch (_: Exception) { }
    }
    var loading by remember { mutableStateOf<String?>(null) } // loading message ya null

    // Room ban/join ho gaya (server ne party_state bheja) -> room screen kholo
    val stateId = PartyStore.state?.roomId
    LaunchedEffect(stateId) {
        if (loading != null && stateId != null) {
            loading = null
            navController.safeNavigate("vp_party_room") { launchSingleTop = true }
        }
    }
    // Net slow ho to hamesha ke liye na atke
    LaunchedEffect(loading) {
        if (loading != null) {
            delay(20_000)
            if (loading != null) {
                loading = null
                toast(context, "Network is slow, please try again")
            }
        }
    }
    // Server error (jaise room full)
    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            if (m is ServerMessage.Err) main.post {
                if (loading != null) {
                    loading = null
                    toast(context, m.message)
                }
            } else if (m is ServerMessage.PartyPasswordRequired || m is ServerMessage.PartyPasswordWrong) main.post {
                loading = null // locked room: password dialog (RoomPasswordHost) khulti hai, sahi password par woh khud room kholti hai
            }
        }
        BackendClient.addListener(l)
        onDispose { BackendClient.removeListener(l) }
    }
    // Explore / Hot khulne par rooms ki list
    // Room se bahar aane par (state == null) bhi dobara mangwate hain, taake naya bana room "My room" card mein aa jaye
    LaunchedEffect(topTab, PartyStore.state == null) {
        // "My" par bhi list mangwate hain taake pata chale mera room pehle se bana hai ya nahi
        BackendClient.partyList()
    }
    // Connection toot-ne ki wajah se bahar aaye ho to batao
    LaunchedEffect(PartyStore.closedReason) {
        PartyStore.closedReason?.let { toast(context, it); PartyStore.closedReason = null }
    }

    val startCreate = {
        if (loading == null) {
            if (PartyStore.myRoomId.isNotEmpty() && PartyStore.state?.roomId == PartyStore.myRoomId) {
                // Mera room Keep mein chal raha hai — seedha wapas andar
                navController.safeNavigate("vp_party_room") { launchSingleTop = true }
            } else {
                loading = if (PartyStore.myRoomId.isNotEmpty()) "Loading..." else "Creating room..."
                BackendClient.partyCreate()
            }
        }
    }

    // ---- Original app jaisa lobby (screenshot se): dark-green header band, chamakti garland lights,
    //      scroll jaisa "My room" card + "Mine" ribbon, pill sub-tabs, safed kinare wale room cards ----
    val topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF17554A), Color(0xFF1F644F), Color(0xFF1A5948))))
    ) {
        // halka roshni ka ghera
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x2229D49A), Color(0x0029D49A)), radius = 900f)))
        // Asli feel: bahut halke uthte roshni ke zarre (bokeh) + kinaron par halka andhera — design wahi, bas gehrai
        StageFx(
            remember { StageFxStyle(Color(0xFF9CFFD9), Color(0xFFE6FFF6), rays = false, pedestal = false, vignette = true, particles = 14, cx = 0.5f, cy = 0.2f, strength = 0.38f) },
            Modifier.fillMaxSize()
        )
        // Header band (status bar tak) + neeche patli chamakti line
        Box(
            Modifier.fillMaxWidth().height(topInset + 58.dp)
                .background(Brush.verticalGradient(listOf(Color(0xFF174B3F), Color(0xFF174B3F), Color(0xFF165E48), Color(0xFF167754))))
        ) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp).background(Color(0xFF34A672)))
        }
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            // ---- Top bar: avatar + Explore/Hot/My + search (sirf text, koi icon / image nahi) ----
            Row(
                Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LobbyMoonAvatar(BackendClient.myAvatar) { navController.safeNavigate("vp_profile_edit") { launchSingleTop = true } }
                Spacer(Modifier.width(2.dp))
                listOf("Explore", "Hot", "My").forEach { t ->
                    val sel = topTab == t
                    Box(
                        Modifier.weight(1f).fillMaxHeight()
                            .background(
                                if (sel) Brush.verticalGradient(listOf(Color(0x001FD08A), Color(0x8021975B), Color(0xFF3DD98F)))
                                else SolidColor(Color.Transparent)
                            )
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { topTab = t },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(t, color = if (sel) Color.White else Color(0xFF4FD18A), fontSize = 20.sp, fontWeight = FontWeight.Black,
                            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0x66000000), Offset(0f, 2f), 4f)))
                        if (sel) Box(
                            Modifier.align(Alignment.BottomCenter).offset(y = 3.dp).size(8.dp).rotate(45f)
                                .background(Color(0xFFD9FFF0))
                        )
                    }
                }
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .clickable { SoundManager.playClick(); navController.safeNavigate("vp_search") { launchSingleTop = true } },
                    contentAlignment = Alignment.Center
                ) { SearchIcon(30.dp, Color(0xFF3DDDB0)) }
            }

            val mine = PartyStore.myRoom
            // Garland lights (screenshot se crop) card ke peeche, header line ke neeche
            Box(Modifier.fillMaxWidth()) {
                Image(painterResource(R.drawable.lb_garland), null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                Box(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    if (mine != null) {
                        LobbyMyRoomCard(mine) { startCreate() }
                    } else {
            // ---- "Create my room" card ----
            Box(Modifier.fillMaxWidth().padding(top = 10.dp, start = 26.dp, end = 26.dp)) {
                Box(
                    Modifier.fillMaxWidth().padding(top = 26.dp).height(108.dp)
                        .clip(RoundedCornerShape(10.dp)).background(LbCreateCard)
                        .clickable { startCreate() },
                    contentAlignment = Alignment.Center
                ) {
                    CfgBgArt("plbCreateBg")
                    com.voiceludo.app.ui.common.CfgItem("plbCreateText", Modifier.padding(top = 22.dp)) {
                    Text(
                        if (PartyStore.myRoomId.isNotEmpty()) "My room" else com.voiceludo.app.ui.common.cfgLabel("plbCreateText", "Create my room"), color = LbCreateText,
                        fontSize = com.voiceludo.app.ui.common.cfgFont("plbCreateText", 22).sp, fontWeight = FontWeight.Black
                    )
                    }
                }
                Box(
                    Modifier.align(Alignment.TopCenter).size(58.dp)
                        .clip(RoundedCornerShape(14.dp)).background(LbPlusBg)
                        .border(3.dp, LbRing, RoundedCornerShape(14.dp))
                        .clickable { startCreate() },
                    contentAlignment = Alignment.Center
                ) { com.voiceludo.app.ui.common.CfgIcon("plbCreatePlus", 40.dp, 40.dp) { Text("+", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Black) } }
            }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Explore / Hot par yeh 4 tabs nahi aate — sirf "My" mein
            if (topTab == "My") {
            // ---- Recently / Joined / Following / Friends: pill, chuna hua tab hare gradient mein ----
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 21.dp).height(38.dp)
                    .clip(RoundedCornerShape(19.dp)).background(Brush.verticalGradient(listOf(Color(0xFF1F553F), Color(0xFF2D7356))))
                    .border(1.5.dp, Color(0x6643C798), RoundedCornerShape(19.dp))
            ) {
                Row(Modifier.fillMaxSize()) {
                    listOf("Recently", "Joined", "Following", "Friends").forEach { t ->
                        val sel = subTab == t
                        Box(
                            Modifier.weight(1f).fillMaxHeight()
                                .then(
                                    if (sel) Modifier.shadow(3.dp, RoundedCornerShape(19.dp)).clip(RoundedCornerShape(19.dp))
                                        .background(Brush.verticalGradient(listOf(Color(0xFF58EDC7), Color(0xFF27BB89))))
                                        .drawWithContent {
                                            drawContent()
                                            drawRect(Brush.verticalGradient(listOf(Color(0x55FFFFFF), Color(0x00FFFFFF)), endY = size.height * 0.5f))
                                        }
                                    else Modifier
                                )
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { subTab = t; topTab = "My" },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(t, fontSize = 16.sp, fontWeight = FontWeight.Black, color = if (sel) Color.White else Color(0xFF38B98A))
                        }
                    }
                }
            }
            }

            // ---- Content ----
            Box(Modifier.weight(1f).fillMaxWidth()) {
                // Sirf users ke apne banaye hue rooms (DP + naam + ID + members) — har tab apne hisaab se chhanta hai.
                val all = PartyStore.rooms
                val friendIds = FriendsStore.friends.map { it.gameId }.toSet()
                // OFFICIAL rooms hamesha sab se upar (Hot / Explore / My — har tab): pehle official, phir baaki.
                // Stable sort: official group ke andar pehle wala order (Hot mein members, baaki mein server/recency) bana rehta hai.
                val rooms: List<ServerMessage.PartyRoomItem> = when (topTab) {
                    // Hot: sirf woh rooms jin mein abhi log hain (official pehle, phir sab se zyada members)
                    "Hot" -> all.filter { it.members > 0 && it.ownerGameId != 0L }.sortedWith(compareByDescending<ServerMessage.PartyRoomItem> { it.official }.thenByDescending { it.members })
                    "My" -> when (subTab) {
                        "Recently" -> RecentRooms.load(context).map { rr ->
                            // taza members/naam/DP agar room abhi list mein hai
                            (all + PartyStore.joinedRooms).firstOrNull { it.roomId == rr.roomId } ?: rr
                        }.sortedByDescending { it.official }
                        // Joined: sirf woh rooms jinka club is ID ne join kiya hai (apna room nahi)
                        "Joined" -> PartyStore.joinedRooms.distinctBy { it.roomId }.sortedByDescending { it.official }
                        "Friends" -> all.filter { it.ownerGameId in friendIds }.sortedByDescending { it.official }
                        else -> emptyList() // Following: abhi follow ka feature nahi hai
                    }
                    // Explore: sirf woh rooms jo kisi ID ne apne naam se bana rakhe hain
                    else -> all.filter { it.ownerGameId != 0L && it.name.isNotBlank() }.sortedByDescending { it.official }
                }
                if (rooms.isEmpty()) {
                    if (topTab == "My") {
                        if (subTab == "Following") {
                            // Official message — koi button nahi
                            EmptyRooms(
                                text = com.voiceludo.app.ui.common.cfgLabel("plbEmptyFollowing", "You haven't followed any room yet."),
                                buttonText = null, textKey = "plbEmptyFollowing", buttonKey = "", onButton = {}
                            )
                        } else {
                            EmptyRooms(
                                text = if (subTab == "Friends") com.voiceludo.app.ui.common.cfgLabel("plbEmptyFriends", "No rooms from your friends yet.") else com.voiceludo.app.ui.common.cfgLabel("plbEmptyJoined", "You haven't joined any room."),
                                buttonText = com.voiceludo.app.ui.common.cfgLabel("plbEmptyGo", "Go Find Rooms"),
                                textKey = if (subTab == "Friends") "plbEmptyFriends" else "plbEmptyJoined", buttonKey = "plbEmptyGo",
                                onButton = { topTab = "Explore" }
                            )
                        }
                    } else {
                        // Explore / Hot: "Create my room" button nahi (room banane ka card upar hi hai)
                        EmptyRooms(
                            text = if (topTab == "Hot") com.voiceludo.app.ui.common.cfgLabel("plbEmptyHot", "No hot rooms right now.") else com.voiceludo.app.ui.common.cfgLabel("plbEmptyExplore", "No rooms right now."),
                            buttonText = null, textKey = if (topTab == "Hot") "plbEmptyHot" else "plbEmptyExplore", buttonKey = "", onButton = {}
                        )
                    }
                } else {
                    // 2 rooms ek line mein (left + right): sirf room ki DP aur naam
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        state = roomGridState,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(15.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        gridItems(rooms, key = { it.roomId }) { r ->
                            RoomTile(r) {
                                if (loading == null) {
                                    if (PartyStore.state?.roomId == r.roomId) {
                                        // Keep kiya hua room: server se dobara join nahi (state same rehti hai, loading atak jati thi) — seedha andar
                                        navController.safeNavigate("vp_party_room") { launchSingleTop = true }
                                    } else {
                                        loading = "Joining room..."
                                        BackendClient.partyJoin(r.roomId)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ---- Bottom nav (Chat active) ----
            LobbyBottomNav(active = "navChat", onSelect = { key ->
                if (key == "navSocial") {
                    if (!navController.popBackStack("vp_social", false)) {
                        navController.safeNavigate("vp_social") { launchSingleTop = true }
                    }
                } else if (key == "navEvents") {
                    navController.safeNavigate("vp_events") { popUpTo("vp_home"); launchSingleTop = true }
                } else {
                    navController.safePop()
                }
            })
        }

        // Admin ke extra icon / image / text / button (Screens > Voice Party: Lobby)
        ConfigScreenElements("partyLobby", navController)
        loading?.let { com.voiceludo.app.ui.common.LoadingOverlay(it) }
    }

    BackHandler(enabled = loading != null) { loading = null }
}

@Composable
private fun EmptyRooms(text: String, buttonText: String?, textKey: String, buttonKey: String, onButton: () -> Unit) {
    Column(
        Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        com.voiceludo.app.ui.common.CfgIcon("plbEmptyIcon", 110.dp, 110.dp) { HouseIcon(110.dp, LbEmptyText) }
        Spacer(Modifier.height(14.dp))
        com.voiceludo.app.ui.common.CfgItem(textKey) { Text(text, color = Color.White, fontSize = com.voiceludo.app.ui.common.cfgFont(textKey, 18).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
        if (buttonText != null) {
        Spacer(Modifier.height(22.dp))
        com.voiceludo.app.ui.common.CfgItem(buttonKey) {
        Box(
            Modifier.clip(RoundedCornerShape(14.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFFFD84A), YellowBtn)))
                .border(2.dp, Color(0xFFE29E00), RoundedCornerShape(14.dp))
                .clickable { SoundManager.playClick(); onButton() }
                .padding(horizontal = 46.dp, vertical = 16.dp)
        ) { Text(buttonText, color = Color(0xFF9A5D00), fontSize = com.voiceludo.app.ui.common.cfgFont(buttonKey, 22).sp, fontWeight = FontWeight.Black) }
        }
        }
    }
}

@Composable
private fun RoomTile(r: ServerMessage.PartyRoomItem, onClick: () -> Unit) {
    // Card (original jaisa hi): upar room ki DP + members chip, neeche naam aur bio. Asli feel ke liye:
    // gehra saaya, chamakdar safed kinari, photo ke neeche halka andhera (scrim), log hon to chalti "LIVE" awaz ki pattiyan,
    // sheeshe jaisi members chip, dabane par halka andar dabna. Rang / jagah wahi.
    val outer = RoundedCornerShape(16.dp)
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val sc by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.96f else 1f, label = "tile")
    val live = r.members > 0
    Column(
        Modifier.fillMaxWidth().graphicsLayer { scaleX = sc; scaleY = sc }
            .shadow(7.dp, outer, ambientColor = Color(0x66000000), spotColor = Color(0x88000000))
            .clip(outer)
            .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFE6FFF7))))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White, Color(0xFFB9EBDA))), outer)
            .padding(2.dp)
            .clickable(interactionSource = press, indication = null) { SoundManager.playClick(); onClick() }
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f)
                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)).background(Color(0xFF0B1F1A))
        ) {
            if (r.avatar.isBlank()) {
                BlankAvatar(60.dp)
            } else {
                AsyncImage(
                    model = r.avatar, contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                )
            }
            // photo par upar halki roshni, neeche halka andhera (asli tasveer jaisi gehrai, chip saaf parhi jaye)
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(listOf(Color(0x33000000), Color(0x00000000), Color(0x00000000), Color(0x59000000)))
                )
            )
            Row(
                Modifier.align(Alignment.TopEnd).padding(6.dp)
                    .clip(RoundedCornerShape(10.dp)).background(Color(0x80000000))
                    .border(0.8.dp, Color(0x33FFFFFF), RoundedCornerShape(10.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (live) LiveBars(13.dp, Color(0xFF20D4C8)) else BarsIcon(13.dp, Color(0xFF20D4C8))
                Spacer(Modifier.width(4.dp))
                Text(r.membersLabel(), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            // OFFICIAL room: gold OFFICIAL ribbon photo ke TOP-LEFT corner par (Explore/Hot/My — room khole baghair bhi dikhe)
            if (r.official) {
                Image(
                    painter = painterResource(R.drawable.official_ribbon),
                    contentDescription = "Official",
                    modifier = Modifier.align(Alignment.TopStart).size(46.dp).offset(x = (-4).dp, y = (-4).dp),
                    contentScale = ContentScale.Fit
                )
            }
        }
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xFFEFFFF9), Color(0xFFD6FBEF))), RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp))
                .padding(horizontal = 9.dp, vertical = 8.dp)
        ) {
            Text(
                r.name, color = Color(0xFF0F4734), fontSize = 16.sp, fontWeight = FontWeight.Black,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            val sub = r.announcement.ifBlank { if (r.ownerGameId != 0L) "ID:${r.ownerGameId}" else "" }
            if (r.announcement.isBlank() && r.ownerGameId != 0L) GameIdLabel(r.ownerGameId, 13.sp, Color(0xFF4F9E86), FontWeight.Normal)
            else if (sub.isNotBlank()) Text(
                sub, color = Color(0xFF4F9E86), fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// Room mein log hon to members chip mein chalti awaz ki 4 pattiyan (live room ka nishan)
@Composable
private fun LiveBars(size: Dp, color: Color) {
    val t = rememberInfiniteTransition(label = "live")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "p")
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val bw = w / 7f
        for (i in 0..3) {
            val ph = (p + i * 0.27f) % 1f
            val k = 0.35f + 0.65f * kotlin.math.abs(kotlin.math.sin(ph * kotlin.math.PI.toFloat()))
            val bh = h * k
            drawRoundRect(
                color, topLeft = Offset(i * bw * 1.8f, h - bh), size = Size(bw, bh),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(bw / 2f, bw / 2f)
            )
        }
    }
}

// Members ka icon (original app jaisa): 4 chhoti-badi patti
@Composable
private fun BarsIcon(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val hs = floatArrayOf(0.5f, 1f, 0.78f, 0.42f)
        val bw = w / 7f
        for (i in 0..3) {
            val bh = h * hs[i]
            drawRoundRect(
                color, topLeft = Offset(i * bw * 1.8f, h - bh), size = Size(bw, bh),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(bw / 2f, bw / 2f)
            )
        }
    }
}

// Upar-left DP: sunehra chand (crescent) + jamuni ring (original app ke DP frame jaisa)
@Composable
private fun LobbyMoonAvatar(avatarUrl: String, onClick: () -> Unit) {
    // Mera asli laga hua frame (server se); frame na ho / Classic ho to sirf DP, koi peela-neela ring nahi.
    val myFrame = com.voiceludo.app.net.FrameStore.active
    val hasFrame = myFrame.isNotBlank() && myFrame != FrameCatalog.CLASSIC
    val dp = if (hasFrame) frameFitPhoto(myFrame, 40.dp, 54.dp) else 40.dp
    Box(Modifier.size(54.dp).clickable { onClick() }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(dp).clip(CircleShape), contentAlignment = Alignment.Center) {
            if (avatarUrl.isBlank()) BlankAvatar(dp) else AvatarImage(avatarUrl, dp)
        }
        if (hasFrame) FrameOverlay(myFrame, dp, Modifier.align(Alignment.Center))
    }
}

// "My room" card (original screenshot jaisa): scroll frame, upar room ki DP (rounded square, shining), "Mine" ribbon,
// members (bars icon), beech mein naam + bio. Text user ka apna rehta hai.
@Composable
private fun LobbyMyRoomCard(mine: ServerMessage.PartyRoomItem, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { SoundManager.playClick(); onClick() }
    ) {
        Box(Modifier.fillMaxWidth().padding(top = 24.dp, start = 37.dp, end = 37.dp).height(84.dp)) {
            Image(painterResource(R.drawable.lb_card_frame), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            Row(Modifier.align(Alignment.TopEnd).padding(top = 11.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                BarsIcon(15.dp, Color(0xFF1FC4C9))
                Spacer(Modifier.width(5.dp))
                Text("${mine.members}", color = Color(0xFF14543F), fontSize = 15.sp, fontWeight = FontWeight.Black)
            }
            Column(
                Modifier.fillMaxWidth().padding(top = 27.dp, start = 26.dp, end = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    mine.name, color = Color(0xFF14543F), fontSize = 17.sp, fontWeight = FontWeight.Black,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                )
                val sub = mine.announcement.ifBlank { if (mine.ownerGameId != 0L) "ID:${mine.ownerGameId}" else "" }
                if (mine.announcement.isBlank() && mine.ownerGameId != 0L) GameIdLabel(mine.ownerGameId, 12.sp, Color(0xFF5BA38E), FontWeight.Normal)
                else if (sub.isNotBlank()) Text(
                    sub, color = Color(0xFF5BA38E), fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                )
            }
        }
        // Room ki DP: kaala ring wala rounded square + peeche halki chamak
        Box(
            Modifier.align(Alignment.TopCenter).size(48.dp)
                .drawBehind {
                    drawCircle(
                        Brush.radialGradient(listOf(Color(0x5560FFC8), Color(0x0060FFC8))),
                        radius = 70.dp.toPx()
                    )
                }
                .clip(RoundedCornerShape(11.dp)).background(Color(0xFF0B1511))
                .border(1.5.dp, Color(0xFF0B1511), RoundedCornerShape(11.dp))
        ) {
            val av = mine.avatar.ifBlank { BackendClient.myAvatar }
            if (av.isBlank()) BlankAvatar(48.dp) else AsyncImage(
                model = av, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
            )
        }
        // "Mine" ribbon (screenshot se crop)
        Image(
            painterResource(R.drawable.lb_ribbon_mine), null,
            Modifier.align(Alignment.TopStart).padding(start = 34.dp, top = 19.dp).size(55.dp, 53.dp),
            contentScale = ContentScale.FillBounds
        )
        // Apna room OFFICIAL hai to DP ke top-left par gold OFFICIAL ribbon
        if (mine.official) {
            Image(
                painter = painterResource(R.drawable.official_ribbon),
                contentDescription = "Official",
                modifier = Modifier.align(Alignment.TopCenter).size(30.dp).offset(x = (-24).dp, y = (-6).dp),
                contentScale = ContentScale.Fit
            )
        }
    }
}

@Composable
private fun RoomRow(r: ServerMessage.PartyRoomItem, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(LbRowBg)
            .clickable { SoundManager.playClick(); onClick() }
    ) {
        CfgBgArt("plbRowBg")
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoomDpImage(r.avatar, 46.dp, 10.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(r.name, color = LbRowName, fontSize = 17.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (r.ownerGameId != 0L) GameIdLabel(r.ownerGameId, 12.sp, LbRowSub, FontWeight.Normal)
            }
            com.voiceludo.app.ui.common.CfgIcon("plbRowMembers", 18.dp, 18.dp) { PersonIcon(18.dp, LbRowSub) }
            Spacer(Modifier.width(4.dp))
            Text(r.membersLabel(), color = LbRowName, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// Home screen ke bottom nav wale WAHI icons/naam (panel se badle jayen to yahan bhi badlenge).
// Game Hub hata diya gaya hai.
private const val LOBBY_NAV_GLOW = "file:///android_asset/img/selected-light-green-glow-transparent.png"

@Composable
internal fun LobbyBottomNav(active: String = "navChat", onSelect: (String) -> Unit) {
    // (config key, default icon, default label) — home ke BottomNav jaisa order
    val items = listOf(
        Triple("navEvents", "file:///android_asset/img/Events.png", "Events"),
        Triple("navBattle", "file:///android_asset/img/Battle.png", "Battle"),
        Triple("navChat", "file:///android_asset/img/Chat.png", "Chat"),
        Triple("navSocial", "file:///android_asset/img/Social.png", "Social")
    )
    // Admin: "socNavBarBg" (image) ya Colors > "nav_bar" (rang) — neeche ki bar ka background (Lobby + Social dono par)
    val navImg = com.voiceludo.app.ui.common.cfgImage("socNavBarBg")
    Box(
        Modifier.fillMaxWidth().then(
            // Default ab koi kaali patti nahi (Home jaisa) — screen ka apna rang neeche tak. Admin "nav_bar" rang de to wohi.
            if (navImg.isBlank()) Modifier.background(cfgColor("nav_bar", Color.Transparent)) else Modifier
        )
    ) {
    CfgBgArt("socNavBarBg")
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        items.forEach { (key, defIcon, defLabel) ->
            val isActive = key == active
            val e = AppConfigStore.element(key)
            val icon = e.image.ifBlank { defIcon }
            val label = e.label.ifBlank { defLabel }
            val fontSp = (if (e.fontSize > 0) e.fontSize else 12).sp
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                // Home ke BottomNav jaisa hi panel wala size/jagah/animation (warna Chat/Social par bataan chhote dikhte the)
                modifier = Modifier.homeLayout(key).navTapFx(enabled = !isActive) { onSelect(key) }
            ) {
                NavIconBox(icon, label, isActive, badge = if (key == "navSocial") FriendsStore.totalUnread() else 0, navKey = key)
                Text(label, color = Color.White, fontWeight = FontWeight.Black, fontSize = fontSp, modifier = Modifier.offset(y = (-6).dp))
            }
        }
    }
    }
}

// Bottom nav ke 4 icons (Events / Battle / Chat / Social) APK ke andar hain (res/drawable-nodpi/nav_*.png) —
// isliye app khulte hi bina kisi intezar (na backend, na internet) foran nazar aate hain.
private fun navLocalRes(key: String): Int = when (key) {
    "navEvents" -> R.drawable.nav_events
    "navBattle" -> R.drawable.nav_battle
    "navChat" -> R.drawable.nav_chat
    "navSocial" -> R.drawable.nav_social
    else -> 0
}

// Pehle APK wala icon (foran), uske upar panel/server ka icon (agar panel mein alag icon lagaya ho).
// Server wala icon load hote hi APK wala hat jata hai — is dauran icon kabhi khali nahi hota.
@Composable
private fun NavArt(url: String, navKey: String, label: String, modifier: Modifier) {
    val local = navLocalRes(navKey)
    // Default (APK wali) image ya khali link: sirf local dikhao, server ka intezar hi nahi
    val useRemote = url.isNotBlank() && !url.startsWith("file:///android_asset/")
    var remoteReady by remember(url) { mutableStateOf(false) }
    val animated = url.endsWith(".svg") || url.endsWith(".svga")
    LaunchedEffect(url) {
        // SVG/SVGA ke liye "load ho gaya" ka signal nahi milta — thodi der baad APK wala icon hata do
        if (useRemote && animated) { delay(1800); remoteReady = true }
    }
    Box(modifier) {
        if (local != 0 && (!useRemote || !remoteReady)) {
            Image(painterResource(local), contentDescription = label, modifier = Modifier.fillMaxSize())
        }
        if (useRemote || local == 0) {
            RemoteArt(
                url = url, contentDescription = label, modifier = Modifier.fillMaxSize(),
                onAspect = { remoteReady = true }
            )
        }
    }
}

// Bottom nav ka icon: size HAMESHA same (tap par bara/chhota nahi hota). Jo screen khuli hai us icon par
// sirf halki animation chalti hai (glow pulse + thora sa upar-neeche), layout bilkul nahi hilta.
// Home, Chat (room list) aur Social teeno yahi use karte hain.
@Composable
internal fun NavIconBox(iconUrl: String, label: String, active: Boolean, badge: Int = 0, navKey: String = "") {
    // Pehle 78x57 box / 46dp icon (chhote lagte the) — ab bara
    Box(Modifier.size(width = 90.dp, height = 68.dp), contentAlignment = Alignment.Center) {
        // Naye (padhe nahi gaye) messages ka lal badge: 1 aaya to 1, 2 aaye to 2
        if (badge > 0) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(end = 4.dp).zIndex(2f)
                    .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp).clip(CircleShape).background(Color(0xFFE53935))
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) { Text(if (badge > 99) "99+" else "$badge", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black) }
        }
        if (active) {
            val t = rememberInfiniteTransition(label = "navActive")
            val pulse by t.animateFloat(
                initialValue = 0f, targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(1000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "navPulse"
            )
            AsyncImage(
                model = LOBBY_NAV_GLOW,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    alpha = 0.55f + 0.45f * pulse
                    scaleX = 0.92f + 0.14f * pulse
                    scaleY = 0.92f + 0.14f * pulse
                }
            )
            NavArt(
                url = iconUrl, navKey = navKey, label = label,
                modifier = Modifier.size(58.dp).graphicsLayer { translationY = -3.dp.toPx() * pulse }
            )
        } else {
            NavArt(url = iconUrl, navKey = navKey, label = label, modifier = Modifier.size(58.dp))
        }
    }
}

// Neeche ke bataan (Events / Battle / Chat / Social) par tap ka asar: dabate hi andar ko dabta hai, chhorte hi uchhal kar wapas
// (spring), aur peeche sunehri roshni ka chhalla phail kar gayab — saaf pata chalta hai ke tap hua. Click ki awaaz foran,
// kaam (screen kholna) 120ms baad taake asar nazar aaye.
internal fun Modifier.navTapFx(enabled: Boolean = true, onClick: () -> Unit): Modifier = this.then(
    Modifier.composed {
        val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        val pressed by src.collectIsPressedAsState()
        val scale = remember { androidx.compose.animation.core.Animatable(1f) }
        val flash = remember { androidx.compose.animation.core.Animatable(0f) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(pressed) {
            if (pressed) scale.animateTo(0.84f, tween(80))
            else scale.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.32f, stiffness = 420f))
        }
        Modifier
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .drawBehind {
                val f = flash.value
                if (f > 0f) {
                    val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * 0.42f)
                    val r = size.minDimension * (0.45f + 0.35f * (1f - f))
                    drawCircle(
                        Brush.radialGradient(listOf(Color(0xFFFFE58A).copy(alpha = 0.9f * f), Color(0x00FFE58A)), center = c, radius = r),
                        radius = r, center = c
                    )
                }
            }
            .clickable(interactionSource = src, indication = null, enabled = enabled) {
                SoundManager.playClick()
                scope.launch {
                    launch { flash.snapTo(1f); flash.animateTo(0f, tween(480)) }
                    launch {
                        if (!pressed) { scale.snapTo(0.84f) }
                        scale.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.32f, stiffness = 420f))
                    }
                    kotlinx.coroutines.delay(120)
                    onClick()
                }
            }
    }
)

// ============================================================================
// 2) ROOM — 5 mic seats wali screen (aap ki dusri photo jaisi)
// ============================================================================
@Composable
fun PartyRoomScreen(navController: NavController) {
    val context = LocalContext.current
    val appCtx = context.applicationContext
    PartyStore.ensure()
    val st = PartyStore.state
    // Room khulte hi "Recently" list mein jama (apna room chhod kar)
    LaunchedEffect(st?.roomId) {
        val s0 = st
        if (s0 != null && s0.ownerGameId != BackendClient.gameId) {
            RecentRooms.add(appCtx, ServerMessage.PartyRoomItem(s0.roomId, s0.name, s0.members, s0.ownerGameId, s0.ownerAvatar))
        }
    }

    var confirmExit by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        PartyStore.kept = false
        PartyStore.emoji.clear() // purani GIF events replay na hon (Keep se wapas aane / naye join par)
        // Apna card (VIP / Royal / level) pehle se mangwa lo, taake DP par tap karte hi VIP tag foran dikhe
        BackendClient.gameId.takeIf { it != 0L }?.let { BackendClient.partyUserCard(it) }
    }
    var showInfo by remember { mutableStateOf(false) }
    var showShare by remember { mutableStateOf(false) }     // "..." > Share -> game friends ki list
    var showTrophy by remember { mutableStateOf(false) }
    var trophy24 by remember { mutableStateOf(0L) }
    // Trophy chip ka number: is room mein pichle 24 ghante mein gifts par kharch diamonds (naya gift aane par dobara)
    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            if (m is ServerMessage.PartyTrophy && m.mode == "24h") {
                main.post { trophy24 = m.total }
            } else if (m is ServerMessage.PartyGift) {
                main.postDelayed({ BackendClient.partyTrophy("24h") }, 2000)
            }
        }
        BackendClient.addListener(l)
        BackendClient.partyTrophy("24h")
        onDispose { BackendClient.removeListener(l) }
    }
    var seatMenu by remember { mutableStateOf(false) }
    var seatActionIdx by remember { mutableStateOf(-1) }    // owner/admin ne khali seat par tap kiya -> Take / Lock / Invite popup
    var seatUserIdx by remember { mutableStateOf(-1) }      // owner/admin/Official ne mic par baithe bande par tap kiya -> Remove from the mic | View profile
    var inviteSeatIdx by remember { mutableStateOf(-1) }    // "Invite to the mic" -> users ki list
    var micModeDlg by remember { mutableStateOf(false) }    // 3-dots menu > Mic Mode (5 / 10 mic)
    var showRoomLock by remember { mutableStateOf(false) }  // 3-dots menu > Room Lock (owner)
    val userMicOn = PartyStore.userMicOn // Keep karke wapas aane par bhi wahi state; default OFF (khud ON karo tab hi chalta hai)
    var dmWith by remember { mutableStateOf(0L) }            // user card se Message -> room ke andar hi DM chat
    var pendingSeat by remember { mutableStateOf(-1) }
    var leaving by remember { mutableStateOf(false) }
    var draftV by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue("")) } // cursor (selection) bhi yaad rakhta hai
    val draft = draftV.text
    var replyTo by remember { mutableStateOf<PartyChatLine?>(null) }  // Reply chuna -> uska jawab bhejna
    var msgMenu by remember { mutableStateOf<PartyChatLine?>(null) }  // kisi message par tap -> Reply / Report / Copy menu
    var reportMsg by remember { mutableStateOf<PartyChatLine?>(null) } // menu se Report -> report dialog
    val clipboardMgr = androidx.compose.ui.platform.LocalClipboardManager.current
    val sendDraft: () -> Unit = {
        BackendClient.partyChat(draft, replyTo?.name.orEmpty(), DmSticker.preview(replyTo?.text.orEmpty(), keepFaces = true), replyTo?.gameId ?: 0L)
        draftV = androidx.compose.ui.text.input.TextFieldValue("")
        replyTo = null
    }
    var showUsers by remember { mutableStateOf(false) }             // user-count icon par tap -> users ki poori list
    val chatFocus = remember { FocusRequester() }                    // @mention ke baad chat box mein keyboard
    var mentionTick by remember { mutableStateOf(0) }
    val mentionKb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(mentionTick) {
        // Entry patti / gaadi / naam par tap: @naam chat box mein + keyboard KHUD khule (box pehle se focus ho tab bhi —
        // pehle sirf focus hota tha, keyboard band ho chuka ho to dobara nahi khulta tha)
        if (mentionTick > 0) {
            delay(150)
            try { chatFocus.requestFocus() } catch (_: Throwable) { }
            delay(60)
            try { mentionKb?.show() } catch (_: Throwable) { }
        }
    }
    // @naam chat box mein + keyboard (user card ka "@" ya "entered the room" patti par tap)
    val mentionName: (String) -> Unit = { nm ->
        if (nm.isNotBlank()) {
            val tag = "@$nm "
            val cur = draftV.text
            if (!cur.contains(tag.trim())) {
                val next = if (cur.isBlank()) tag else cur.trimEnd() + " " + tag
                val fin = if (fitsChat(next, ROOM_CHAT_MAX, ROOM_CHAT_RAW_MAX)) next else cur // jagah na ho to purana hi (face token kat-ta nahi)
                // cursor hamesha naam ke BAAD (end) mein, taake likhna naam ke aage se shuru ho
                draftV = androidx.compose.ui.text.input.TextFieldValue(fin, androidx.compose.ui.text.TextRange(fin.length))
            }
            mentionTick++
        }
    }
    var showUpgrade by remember { mutableStateOf(false) }   // Crown icon / "..." menu -> Upgrade Room
    var showThemes by remember { mutableStateOf(false) }    // "..." menu -> Theme (Room Themes)
    var showPanel by remember { mutableStateOf(false) }     // DP tap -> Profile / Members / Moments
    var showSettings by remember { mutableStateOf(false) }  // panel ya Members ke gear se -> Settings
    var giftTo by remember { mutableStateOf(0L) }            // chat ke return-gift icon se: sheet mein pehle se select hone wala banda (0 = koi nahi)
    var viewPhoto by remember { mutableStateOf<String?>(null) } // chat ki photo par tap -> poori screen par photo
    var showEmoji by remember { mutableStateOf(false) }     // mic ke sath wala emoji button -> neeche emoji (GIF) sheet
    var showChatStickers by remember { mutableStateOf(false) } // chat box ke andar sticker icon -> GIF / Faces sheet (sab bhej sakte hain)
    var showGifts by remember { mutableStateOf(false) }     // gift icon -> neeche Stickers ka sheet (4-4 ki line)
    var cardUser by remember { mutableStateOf<ServerMessage.PartyUser?>(null) } // kisi ki DP par tap -> neeche card
    var stripBanner by remember { mutableStateOf<PartyJoinBanner?>(null) }
    var stripOn by remember { mutableStateOf(false) }
    // Royal Vehicle (diamonds se khareedi, soon_items.go): aane wale ki gaadi poori screen par ~6 sec ("" = kuch nahi)
    var vehicleOn by remember { mutableStateOf("") }
    var vehicleSeq by remember { mutableStateOf(0L) }
    var vehicleName by remember { mutableStateOf("") }
    var showMusic by remember { mutableStateOf(false) }     // Music icon -> Local Music page (songs from the phone)
    var showMiniMusic by remember { mutableStateOf(false) } // Music chal raha ho to Music icon par tap -> wahin chhota volume/play control
    var showGs by remember { mutableStateOf(false) }          // Gift Scoring screen
    var showPk by remember { mutableStateOf(false) }          // PK Battle ("Battle in Room") screen
    var gsResultClosedId by remember { mutableStateOf(0L) }   // jis Gift Scoring ka result screen band kar diya (dobara na khule)
    var pkResultClosedId by remember { mutableStateOf(0L) }   // jis battle ka result screen band kar diya (dobara na khule)
    var showGames by remember { mutableStateOf(false) }     // Gamepad icon -> Fun Center (Yalla-style games, pics copied, code apna)
    var showYt by remember { mutableStateOf(false) }        // YouTube icon -> co-watch panel (room sync)
    var showActivity by remember { mutableStateOf(false) }  // Fun Center > Activity (RoomActivity.kt)
    // Background mein awaz band na ho: phone ki battery-saver se app ko bahar rakhne ki darkhwast (BatteryHelper)
    var showBatteryAsk by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(5000)
        if (com.voiceludo.app.audio.BatteryHelper.shouldAsk(context)) showBatteryAsk = true
    }
    // YouTube player room ke saath jeeta hai (panel band hone par bhi chalta rehta hai); video 10 mic ke neeche dikhti hai
    val ytHost = rememberYouTubeRoomHost(st?.roomId)
    // Isi screen par room badle (jaise invite se) to purane room ka YouTube panel khula na reh jaye
    LaunchedEffect(st?.roomId) { showYt = false }
    // Room mein aate hi "Loading..." popup (admin: Screens > Room: Loading popup). Kam az kam ~1 sec, room ka data aate hi band.
    // Keep kiye hue room mein wapas aana (bubble / lobby / search se): room pehle se chal raha hai, isliye na Loading popup,
    // na dobara "entered the room" patti. Sirf naye join par (reentry = false) pehle jaisa chalta hai.
    val reentry = remember { PartyStore.state != null && PartyStore.kept }
    val staleBannerSeq = remember { if (reentry) PartyStore.joinBanner?.seq else null }
    var roomLoading by remember { mutableStateOf(!reentry) }
    LaunchedEffect(Unit) {
        if (!roomLoading) return@LaunchedEffect
        kotlinx.coroutines.delay(900)
        var waited = 900L
        while (PartyStore.state == null && waited < 5000L) { kotlinx.coroutines.delay(100); waited += 100 }
        roomLoading = false
    }

    val mySeat = st?.mySeat ?: -1

    // Keyboard khule to poori screen upar/neeche na khisake: window ko resize/pan na karo,
    // sirf neeche ki "Say something" bar keyboard ke upar aaye (ime inset se). Room se bahar aate hi purani setting wapis.
    // Status/navigation bar hamesha hidden (immersive) hain, un ke aane-jaane se layout na hile isliye sirf cutout + keyboard use hota hai.
    val roomInsets = WindowInsets.displayCutout.union(WindowInsets.ime)
    // Keyboard khula hai (user message likh raha hai) -> YouTube video ooper chali jati hai taake chat/message neeche se saaf dikhe
    val imeUp = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    ChatKeyboardGuard(imeUp) // keyboard band hote hi chat box ka focus hata do (keyboard baar baar na khule)
    var chatTopPx by remember { mutableStateOf(0f) }    // chat area ka top (window Y): gift patti iske upar-neeche mic ke NEECHE chalti hai
    var seatsTopPx by remember { mutableStateOf(0f) }   // seats ka top (window Y): video itni ooper tak jati hai
    val roomActivity = LocalContext.current as? android.app.Activity
    DisposableEffect(Unit) {
        val win = roomActivity?.window
        val oldMode = win?.attributes?.softInputMode
        if (win != null) {
            // ADJUST_NOTHING kai phones (Tecno / Infinix / Xiaomi waghera) par keyboard ki unchai app ko batata hi nahi tha —
            // likhne wali patti keyboard ke peeche chali jati thi. ADJUST_RESIZE: edge-to-edge mein screen khud nahi khisakti,
            // bas keyboard ki unchai (ime inset) har phone par milti hai aur patti keyboard ke upar aati hai.
            win.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        onDispose { if (win != null && oldMode != null) win.setSoftInputMode(oldMode) }
    }

    // Room mein screen apne aap band / lock na ho: jab tak user room mein hai, screen on rahe.
    // (Pehle sirf touch karne se screen wapis chalti thi — ab screen timeout is par lagu nahi hota.)
    DisposableEffect(Unit) {
        val keepWin = roomActivity?.window
        keepWin?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { keepWin?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    // Mic permission (seat par baithne se pehle)
    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        VoiceEngine.onPermissionResult(appCtx, granted)
        VoiceEngine.setMic(false) // seat milne tak mic band; seat milte hi neeche wala effect chalu kar dega
        if (granted) {
            if (pendingSeat >= 0) { PartyStore.markSeatByUser(); BackendClient.partySeat(pendingSeat) }
        } else {
            toast(context, "Mic permission do taake aap bol saken")
        }
        pendingSeat = -1
    }

    // Room ki apni DP (owner ki profile DP se alag): photo chuno -> /avatar par upload -> room ki DP set
    val pickRoomPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            try {
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes == null) {
                    toast(context, "Couldn't read the photo")
                } else {
                    toast(context, "Uploading room photo...")
                    // Gallery ki asal photo 3MB se bari / HEIC ho sakti hai (server mana kar deta tha — room photo nahi lagti thi).
                    // GIF (Royal 4 ki dynamic photo) ke ilawa har photo ko DP jaisa square 512px JPEG banao.
                    var upBytes: ByteArray = bytes
                    var upMime = mime
                    if (!mime.equals("image/gif", ignoreCase = true)) {
                        cropSquareImage(bytes, mime)?.let { (b, m) -> upBytes = b; upMime = m }
                    }
                    BackendClient.uploadAvatar(upBytes, upMime) { url, err ->
                        if (url != null) BackendClient.partyRoomAvatar(url)
                        else toast(context, err ?: "Couldn't upload the photo. Please try again.")
                    }
                }
            } catch (_: Exception) {
                toast(context, "Couldn't read the photo")
            }
        }
    }

    // Room chat mein photo bhejna (sirf Baron VIP): photo chuno -> chhoti karo -> /avatar par upload -> chat mein URL bhejo
    var sendingChatPhoto by remember { mutableStateOf(false) }
    val pickChatPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && !sendingChatPhoto) {
            val bytes = try { compressChatPhoto(context, uri) } catch (_: Exception) { null }
            if (bytes == null) {
                toast(context, "Couldn't read the photo")
            } else {
                sendingChatPhoto = true
                toast(context, "Sending photo...")
                BackendClient.uploadAvatar(bytes, "image/jpeg", kind = "chat") { url, err ->
                    sendingChatPhoto = false
                    if (url != null) BackendClient.partyPhoto(url)
                    else toast(context, err ?: "Couldn't upload the photo. Please try again.")
                }
            }
        }
    }

    // ---- Music: songs from the phone. Only the standard "music and audio" permission is needed (no screen capture). ----
    val audioPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) showMusic = true
        else toast(context, "Permission denied. Allow access to music and audio files to play songs in the room.")
    }
    DisposableEffect(Unit) {
        RoomMusicPlayer.onStarted = { toast(context, "Music is playing. Everyone in the room can hear it.") }
        RoomMusicPlayer.onError = { m -> toast(context, m) }
        onDispose { RoomMusicPlayer.onStarted = null; RoomMusicPlayer.onError = null }
    }
    // Leaving the mic seat stops the music (the server drops frames from users without a seat anyway)
    LaunchedEffect(mySeat) {
        if (mySeat < 0 && RoomMusicPlayer.current != null) RoomMusicPlayer.stop()
    }

    // Notification (foreground service ki) + bluetooth headphone ki permission — ek hi dafa maangi jati hai
    val extraPerms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        VoiceEngine.onBluetoothPermissionResult()
    }
    LaunchedEffect(Unit) {
        val need = mutableListOf<String>()
        val sp = context.getSharedPreferences("voice_prefs", Context.MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33 && !sp.getBoolean("asked_notif", false) &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            need += Manifest.permission.POST_NOTIFICATIONS
            sp.edit().putBoolean("asked_notif", true).apply()
        }
        if (Build.VERSION.SDK_INT >= 31 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED &&
            VoiceEngine.bluetoothOutputPresent(appCtx)
        ) need += Manifest.permission.BLUETOOTH_CONNECT
        if (need.isNotEmpty()) extraPerms.launch(need.toTypedArray())
    }

    // Room mein aate hi voice engine chalu; bahar jate hi band + room chhodo
    DisposableEffect(Unit) {
        VoiceEngine.start(appCtx)
        VoiceEngine.setMic(false) // seat par baithne tak mic band (privacy)
        onDispose {
            if (PartyStore.kept) return@onDispose // Keep: room aur awaz chalte rehte hain
            VoiceEngine.stop()
            if (BackendClient.inParty) BackendClient.partyLeave()
            PartyStore.reset()
        }
    }
    // Seat par KHUD baithne par mic chalu (tap / mic invite accept). Mute karna ho to mic button se.
    // Net lag / background / reconnect / auto-rejoin se seat wapas mile to mic ON NAHI hota — hamesha MUTE.
    // Keep karke wapas aane par (pehle se seat par) user ka mute badla nahi jata.
    var wasSeated by remember { mutableStateOf(mySeat >= 0) }
    LaunchedEffect(mySeat >= 0) {
        if (mySeat >= 0 && !wasSeated) PartyStore.userMicOn = PartyStore.consumeSeatIntent()
        wasSeated = mySeat >= 0
    }
    // Mic sirf tab chalta hai jab seat par ho aur user ne mute na kiya ho
    LaunchedEffect(mySeat, userMicOn) {
        VoiceEngine.setMic(mySeat >= 0 && userMicOn)
        if (mySeat >= 0) BackendClient.partyMic(userMicOn) // baqi sab ki screen par seat ka icon (on / off) badle
    }
    // Room band ho gaya / connection toota -> wapis lobby
    LaunchedEffect(st == null) {
        if (st == null && !leaving) {
            PartyStore.closedReason?.let { toast(context, it) }
            navController.safePop()
        }
    }

    // Server ke notice/error (Saved, mic permission, blocked word, kicked waghera) toast mein
    val roomNotice = PartyStore.notice
    LaunchedEffect(roomNotice) {
        if (roomNotice != null) {
            toast(context, roomNotice)
            PartyStore.notice = null
        }
    }

    // Koi bhi room mein aaye to 3 sec ke liye chat ke upar "entered the room" effect
    val joinBanner = PartyStore.joinBanner
    // NAYA: entry QATAAR (queue) mein — pehle koi aur aa jata to chalti patti / gaadi / baaz beech mein KAT jati thi aur
    // naya shuru ho jata tha ("entry chal rahi hoti hai, cut ho jati hai, phir baaz aata hai"). Ab har entry POORI chalti hai,
    // phir agli. Bahut log ek saath aayen to patti chhoti (3 sec) ho jati hai; qataar 6 se lambi ho to purani chhod di jati hai.
    val stripQueue = remember { mutableStateListOf<PartyJoinBanner>() }
    val vehQueue = remember { mutableStateListOf<Triple<String, Long, String>>() } // (file, seq, naam)
    LaunchedEffect(joinBanner) {
        // Keep ke baad wapas aane par purani (pehle ki) patti dobara nahi — sirf nayi entry par
        if (joinBanner != null && joinBanner.seq != staleBannerSeq) {
            val vf = vehicleFileOf(com.voiceludo.app.net.SoonStore.vehicleOf(joinBanner.gameId))
            if (vf != null && vehQueue.none { it.second == joinBanner.seq }) {
                if (vehQueue.size >= 6) vehQueue.removeAt(1.coerceAtMost(vehQueue.size - 1)) // chalti wali (0) kabhi nahi hat-ti
                vehQueue.add(Triple(vf, joinBanner.seq, joinBanner.name))
            }
            // User ne jo entry lagayi hai SIRF wahi: gaadi lagi ho to saath mein default "entered the room" patti nahi.
            // (Entry Effects se khud koi banner chuna ho to wo gaadi ke saath bhi chalta hai.)
            val chosenFx = com.voiceludo.app.net.EntryFxStore.fxOf(joinBanner.gameId)
            if ((vf == null || chosenFx.isNotBlank()) && stripQueue.none { it.seq == joinBanner.seq }) {
                if (stripQueue.size >= 6) stripQueue.removeAt(1.coerceAtMost(stripQueue.size - 1))
                stripQueue.add(joinBanner)
            }
        }
    }
    // Patti chalane wala: ek waqt mein ek, poori (5 sec; qataar ho to 3 sec), phir agli
    LaunchedEffect(Unit) {
        while (true) {
            val b = stripQueue.firstOrNull()
            if (b == null) { delay(120); continue }
            stripBanner = b
            stripOn = true
            delay(if (stripQueue.size > 1) 3000L else 5000L) // 5 sec: aaram se tap kar ke @naam likh sakein
            stripOn = false
            delay(400) // patti ke jaane ki animation poori ho
            if (stripQueue.isNotEmpty()) stripQueue.removeAt(0)
        }
    }
    // Gaadi / baaz chalane wala: chalti entry POORI khatam ho (SVG ka poora waqt + load), tab agli
    LaunchedEffect(Unit) {
        while (true) {
            val v = vehQueue.firstOrNull()
            if (v == null) { delay(120); continue }
            vehicleName = v.third
            vehicleSeq = v.second
            vehicleOn = v.first
            delay(vehicleShowMs(v.first))
            vehicleOn = ""
            delay(350)
            if (vehQueue.isNotEmpty()) vehQueue.removeAt(0)
        }
    }

    val leave = {
        leaving = true
        BackendClient.partyLeave()
        navController.safePop()
    }
    BackHandler { confirmExit = true }
    // DM khuli ho to back sirf DM band kare (room se bahar na nikle)
    BackHandler(enabled = dmWith != 0L) { dmWith = 0L }

    val speaking = VoiceEngine.speaking
    // DM aate hi Messages par laal ginti foran aaye: friends/DM listener room mein bhi register rahe
    androidx.compose.runtime.LaunchedEffect(Unit) { FriendsStore.ensure(context) }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(RoomTop, RoomMid, RoomBottom)))) {
        // Default room background: sunset photo (admin panel wallpaper set ho to wo isse upar aa jati hai)
        AsyncImage(
            model = ROOM_BG,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // Halka sa dark layer taake mic seats, naam aur chat saaf padhe jayen
        Box(Modifier.fillMaxSize().background(Color(0x33000000)))
        // Admin panel ki "Voice Party room" screen: wallpaper + peeche wale items (agar set hon)
        ConfigScreenBackground("room")
        // Owner ki lagayi hui Room Theme: poori screen par (admin wallpaper / default se upar, items ke neeche)
        val themeBg = st?.roomTheme.orEmpty()
        if (themeBg.isNotBlank()) {
            AsyncImage(
                model = if (themeBg.startsWith("/")) HTTP_BASE + themeBg else themeBg,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(Modifier.fillMaxSize().background(Color(0x33000000)))
        }
        ConfigScreenElements("room", navController, "back")
        // NightSky (taare + shehar) hata diya — ab sunset photo background hai

        // ---- Right side floating shortcuts (Official style) ----
        // NOTE: Ye block jaan-boojh kar main room Column se PEHLE hai: Compose mein pehle likha hua neeche draw hota hai,
        // isliye Messages / Music / YouTube icons YouTube video ke PEECHE rehte hain (video ke upar nahi aate).
        // Chat list ke end padding (86dp) ki wajah se icons ke tap phir bhi seedhe un tak pahunchte hain.
        Column(
            Modifier.align(Alignment.BottomEnd).windowInsetsPadding(roomInsets)
                .padding(end = 8.dp, bottom = 74.dp).width(62.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Game icon ab neeche bar mein hai (message box ke bagal mein). YouTube ab Fun Center (game) ke andar hai.
            // Messages icon sirf tab dikhta hai jab koi naya (padha nahi gaya) message aaye.
            if (FriendsStore.totalUnread() > 0) {
                SideShortcut("rmShort1", navController, "\uD83D\uDCAC", "Messages", badge = FriendsStore.totalUnread(), bareRes = R.drawable.icon_message_box) {
                    // Social ka Messages (chat) box kholo. Room chhodna nahi: "Keep" jaisa — room aur awaz chalte rehte hain, back par wapas room
                    if (PartyStore.state != null) PartyStore.kept = true
                    SocialLaunch.messagesFirst = true
                    navController.safeNavigate("vp_social") { launchSingleTop = true }
                }
            }
            SideShortcut("rmShort2", navController, "\uD83D\uDCBF", "Music", bareRes = R.drawable.yalla_room_music) {
                when {
                    mySeat < 0 -> toast(context, "Take a mic seat first to play music.")
                    !VoiceEngine.hasPermission -> toast(context, "Allow microphone access first to play music in the room.")
                    !MusicLibrary.hasPermission(context) -> audioPerm.launch(MusicLibrary.permissionName())
                    // Music pehle se chal raha hai: Music page nahi, wahin chhota control (volume etc.); X se hide
                    RoomMusicPlayer.current != null -> showMiniMusic = !showMiniMusic
                    else -> showMusic = true
                }
            }
        }

        // 15 mic par keyboard khule to upar ka hissa (naam + mic seats) itna lamba tha ke "Say something" patti keyboard ke
        // NEECHE chali jati thi (likha hua nazar hi nahi aata tha). Ab likhte waqt upar ka hissa bachi jagah tak simat jata hai
        // (andar scroll ho sakta hai) — likhne wali patti + thodi chat HAMESHA keyboard ke upar.
        var roomColH by remember { mutableStateOf(0) }
        val topScroll = rememberScrollState()
        val roomDensity = androidx.compose.ui.platform.LocalDensity.current
        LaunchedEffect(imeUp) { if (!imeUp) topScroll.scrollTo(0) }
        Column(Modifier.fillMaxSize().windowInsetsPadding(roomInsets).onSizeChanged { roomColH = it.height }) {
            val topMax = with(roomDensity) { roomColH.toDp() } - 190.dp // 190 = likhne wali patti + reply + kam se kam 2-3 chat lines
            Column(
                if (imeUp && roomColH > 0) Modifier.fillMaxWidth().heightIn(max = topMax.coerceAtLeast(60.dp)).verticalScroll(topScroll)
                else Modifier.fillMaxWidth()
            ) {
            // ---- Top: room name + user ID, ... , power ----
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.weight(1f).height(58.dp).clip(RoundedCornerShape(topEnd = 29.dp, bottomEnd = 29.dp))
                        .background(Color(0x66000000)).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Room ki DP: room ki apni photo -> owner ki DP -> (owner main hoon to meri DP / room mein owner ki DP).
                    // Pehle server se DP khali aati to upar blank dikhta tha.
                    val roomDpUrl = absAvatarUrl(
                        (st?.roomAvatar ?: "").ifBlank { st?.ownerAvatar ?: "" }
                            .ifBlank { if (st?.isOwner == true) BackendClient.myAvatar else "" }
                            .ifBlank { st?.users?.firstOrNull { it.role == "owner" || ((st?.ownerGameId ?: 0L) != 0L && it.gameId == st?.ownerGameId) }?.avatar ?: "" }
                    )
                    // Room owner backend se OFFICIAL hai to DP ke TOP-LEFT par gold OFFICIAL ribbon (sirf official rooms par)
                    val ownerOfficial = st?.ownerOfficial == true ||
                        st?.users?.firstOrNull { it.role == "owner" || ((st?.ownerGameId ?: 0L) != 0L && it.gameId == st?.ownerGameId) }?.officialUser == true
                    CfgSlot("rmAvatar", 58.dp, 58.dp, navController, onTap = { SoundManager.playClick(); showPanel = true }, imageAsOverlay = true) {
                        Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
                            RoomDpImage(roomDpUrl, 52.dp, 11.dp)
                            if (ownerOfficial) {
                                Image(
                                    painter = painterResource(R.drawable.official_ribbon),
                                    contentDescription = "Official",
                                    modifier = Modifier.align(Alignment.TopStart).size(36.dp).offset(x = (-5).dp, y = (-5).dp),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f).clickable { SoundManager.playClick(); showPanel = true }) {
                        // Naam aur ID number: panel se font size, jagah, size, chhupana, animation
                        val nameCfg = AppConfigStore.element("rmRoomName")
                        val idCfg = AppConfigStore.element("rmRoomId")
                        // Lamba naam: patti par chalta (marquee) — poora naam padha ja sake; chhota naam seedha khada rehta hai
                        if (nameCfg.visible) Text(
                            st?.name ?: "", color = Color.White, fontSize = (if (nameCfg.fontSize > 0) nameCfg.fontSize else 16).sp,
                            fontWeight = FontWeight.Black, maxLines = 1, softWrap = false,
                            modifier = Modifier.cfgElement("rmRoomName").basicMarquee(
                                iterations = Int.MAX_VALUE, delayMillis = 1500, initialDelayMillis = 1200, velocity = 40.dp
                            )
                        )
                        if (idCfg.visible) GameIdLabel(
                            st?.ownerGameId ?: 0L, (if (idCfg.fontSize > 0) idCfg.fontSize else 13).sp, Color(0xFFE0DDFF),
                            FontWeight.Normal, modifier = Modifier.cfgElement("rmRoomId")
                        )
                    }
                    // imageOverride = "" -> panel ki purani image is jagah nahi lagti; APK wali SVGA hi chalti hai (jagah/size panel se)
                    CfgSlot("rmCrown", 40.dp, 40.dp, navController, imageOverride = "", onTap = { SoundManager.playClick(); showUpgrade = true }) {
                        SvgaAssetBadge("svga/room_member_group_icon.svga", 40.dp)
                    }
                }
                Spacer(Modifier.width(10.dp))
                // Share (Yalla-style): room share karo
                CfgSlot("rmShare", 38.dp, 38.dp, navController, onTap = { SoundManager.playClick(); showShare = true }) {
                    Image(painterResource(R.drawable.yalla_room_share), "Share room", Modifier.size(30.dp), contentScale = ContentScale.Fit)
                }
                CfgSlot("rmMore", 38.dp, 38.dp, navController, onTap = { showInfo = true }) {
                    Image(painterResource(R.drawable.yalla_room_more), "More", Modifier.size(30.dp), contentScale = ContentScale.Fit)
                }
                CfgSlot("rmPower", 38.dp, 38.dp, navController, imageOverride = "", onTap = { confirmExit = true }) {
                    Image(painterResource(R.drawable.yalla_room_close), "Leave room", Modifier.height(32.dp), contentScale = ContentScale.Fit)
                }
            }

            // ---- Trophy chip + members ----
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.cfgElement("rmTrophy").clip(RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp))
                        .background(Color(0x66808090)).clickable { showTrophy = true }.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(painterResource(R.drawable.yalla_room_trophy), "Trophy", Modifier.size(28.dp), contentScale = ContentScale.Fit)
                    Spacer(Modifier.width(10.dp))
                    Text(trophyShort(trophy24) + " >", color = Color(0xFF3FD3FF), fontSize = 15.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.weight(1f))
                // Room mein jo log hain unki DP (3-4 tak); kisi par tap -> neeche card
                val shownUsers = roomTopUsers(st?.users ?: emptyList()) // sirf asal log, meri ID sab se pehle; bots kabhi nahi
                if (shownUsers.isEmpty()) {
                    AvatarImage(
                        BackendClient.myAvatar
                            .ifBlank { ProfileStore.get(context).avatarUri.takeIf { it.startsWith("http") } ?: "" }
                            .ifBlank { st?.seats?.getOrNull(mySeat)?.avatar ?: "" },
                        44.dp
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        shownUsers.forEach { u ->
                            Box(contentAlignment = Alignment.Center) {
                                // Top-right DP par koi gola/ring/frame nahi — sirf DP (size wahi 40dp)
                                Box(
                                    Modifier.size(40.dp).clip(CircleShape)
                                        .clickable { SoundManager.playClick(); cardUser = u },
                                    contentAlignment = Alignment.Center
                                ) { AvatarImage(u.avatar, 40.dp, u.gameId) }
                                DpBadgeRow(u.royal, u.vip, 20.dp, roomMode = true, modifier = Modifier.align(Alignment.BottomCenter).offset(y = 10.dp))
                                if (u.banned) BanBadge(17.dp, Modifier.align(Alignment.TopEnd))
                            }
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(Color(0xCC2A2A45)).cfgElement("rmMembers")
                        .clickable { SoundManager.playClick(); showUsers = true },
                    contentAlignment = Alignment.Center
                ) {
                    AppConfigStore.element("rmMembers").image.takeIf { it.isNotBlank() }?.let {
                        RemoteArt(it, Modifier.fillMaxSize(), ContentScale.Fit)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PersonIcon(17.dp, Color(0xFF8FD8FF))
                        Text("${st?.members ?: 1}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.fillMaxWidth().height(0.dp).onGloballyPositioned { seatsTopPx = it.positionInRoot().y })
            // ---- 5 / 10 / 15 mic seats (har line mein 5). 15 mic: Official room ya room level 30 par ----
            val seatsShown = st?.seatsShown ?: 10
            val teamMode = st?.teamMode == true && seatsShown == 10
            // Ek seat (index i) — normal aur Team Mode dono layout isi ko istemal karte hain
            val seatSlot: @Composable (Int) -> Unit = { i ->
                        val seat = st?.seats?.getOrNull(i)
                        val locked = seat?.locked ?: (i >= 5)
                        val ownerLocked = seat?.ownerLocked == true
                        val isMe = i == mySeat
                        val isSpeaking = (i in speaking) || (isMe && VoiceEngine.SELF_SLOT in speaking)
                        MicSeat(
                            index = i, name = seat?.name ?: "", avatar = seat?.avatar ?: "",
                            taken = seat?.taken == true, mine = isMe, speaking = isSpeaking,
                            muted = isMe && !userMicOn, locked = locked, // doosron ka mute icon nahi dikhta (sirf apna)
                            // Music-notes sirf jab gaana sach mein chal raha ho: band / pause karte hi ruk jate hain
                            music = if (isMe) userMicOn && ((seat?.music == true) || VoiceEngine.musicOn) &&
                                !(com.voiceludo.app.audio.RoomMusicPlayer.current != null && !com.voiceludo.app.audio.RoomMusicPlayer.playing)
                            else seat?.music == true,
                            royal = seat?.royal ?: 0, vip = seat?.vip ?: "", official = seat?.officialUser ?: false,
                            gameId = seat?.gameId ?: 0L,
                            frame = com.voiceludo.app.net.FrameStore.frameOf(seat?.gameId ?: 0L),
                            takeMic = PartyStore.takeMic[i],
                            emoji = PartyStore.emoji[i]
                        ) {
                            when {
                                locked && !ownerLocked -> toast(
                                    context,
                                    if (i >= 10) {
                                        if (st?.seats15Available == true) "This room is set to ${seatsShown} mic. Owner can change it in Settings > Mic Settings."
                                        else "Room Level ${st?.seats15Level ?: 30} required to unlock mic seats 11 to 15."
                                    } else "This room is set to 5 mic. Owner can change it in Settings > Mic Settings."
                                )
                                isMe -> seatMenu = true
                                // Owner/admin/Official: mic par baithe bande par tap (room owner aur Official par nahi) -> Remove from the mic | View profile
                                seat != null && seat.taken && st?.isAdmin == true && !seat.officialUser && seat.gameId != 0L && seat.gameId != (st?.ownerGameId ?: 0L) -> seatUserIdx = i
                                seat != null && seat.taken -> {
                                    cardUser = st?.users?.firstOrNull { it.gameId == seat.gameId && seat.gameId != 0L }
                                        ?: ServerMessage.PartyUser(seat.gameId, seat.name, seat.avatar, "guest", false, seat.royal, seat.vip)
                                }
                                // Owner/admin: khali seat par Take / Lock / Invite menu
                                st?.isAdmin == true -> seatActionIdx = i
                                ownerLocked -> toast(context, "This mic is locked by the room owner.")
                                else -> {
                                    if (VoiceEngine.hasPermission) { PartyStore.markSeatByUser(); BackendClient.partySeat(i) }
                                    else { pendingSeat = i; micPerm.launch(Manifest.permission.RECORD_AUDIO) }
                                }
                            }
                        }
            }
            val gsNow = PartyStore.gs
            // Gift Scoring chal raha ho to mic par baithe har bande ke neeche points ka dabba
            val seatGs: @Composable (Int) -> Unit = { i ->
                val sInfo = st?.seats?.getOrNull(i)
                if (gsNow == null || sInfo?.taken != true) seatSlot(i)
                else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    seatSlot(i)
                    GsPill(gsNow.scores[sInfo?.gameId ?: 0L] ?: 0L)
                }
            }
            if (gsNow != null && PartyStore.pk == null) GsBanner(gsNow)
            val pkNow = PartyStore.pk
            if (pkNow != null) {
                // PK Battle: 8 mic — laal team (seat 1-4) vs neeli team (seat 5-8), beech mein PK logo + timer, neeche patti
                PkRoomBoard(
                    pk = pkNow, seatSlot = seatSlot,
                    seatTaken = { i -> st?.seats?.getOrNull(i)?.taken == true },
                    seatGameId = { i -> st?.seats?.getOrNull(i)?.gameId ?: 0L }
                )
            } else if (teamMode) {
                // Team Mode: 2-2 ki jodi — pehli line mein 1 jodi (mic 1-2), phir 2 line mein 2-2 jodiyan
                val heartT = rememberHeartClock()
                val teamGap = teamSeatGap()
                for ((rowNo, pairs) in listOf(listOf(0), listOf(1, 2), listOf(3, 4)).withIndex()) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = if (rowNo == 0) 10.dp else 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(teamGap, Alignment.CenterHorizontally)
                    ) {
                        for (p in pairs) {
                            TeamPairSlot(heartT, teamGap, { seatGs(p * 2) }, { seatGs(p * 2 + 1) })
                        }
                    }
                }
            } else for (rowStart in if (seatsShown >= 15) listOf(0, 5, 10) else if (seatsShown >= 10) listOf(0, 5) else listOf(0)) {
                Row(
                    // SpaceBetween + kam side padding: pehla mic thoda left, 5va thoda right, beech wale bhi thode failte hain
                    Modifier.fillMaxWidth().padding(top = if (rowStart == 0) 10.dp else 8.dp, start = 4.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    for (i in rowStart until rowStart + 5) seatGs(i)
                }
            }

            // ---- YouTube video screen: 10 mic ke neeche (video chalne par hi dikhti hai) ----
            YouTubeInlinePlayer(
                host = ytHost,
                canControl = st?.canYt == true,                             // controls: owner / deputy owner / Official (server bhi yahi check karta hai)
                isOwner = st?.isOwner == true,                              // Close (X): owner
                isOfficial = st?.isOfficial == true,                        // Close (X): Official ID bhi (kisi bhi room mein)
                onPickVideo = { showYt = true },                            // Next ki list khatam -> YouTube chunne wala panel
                lifted = imeUp,                                             // message likhte waqt video ooper, baad mein wapis
                liftTargetTopPx = seatsTopPx
            )

            // (Magic Card picker + "card laga" popup ab neeche root layer par hain — Column ke andar fillMaxSize
            //  hone se chat neeche khisak jati thi.)

            // ---- Lucky Draw: mic ke neeche, room ke SAB ko dikhta hai (server ka draw) ----
            PartyStore.lucky?.let { LuckyInlinePanel(it, canClose = st?.isOwner == true || st?.isAdmin == true) }
            } // upar ka hissa (keyboard par simatne wala)

            // ---- Welcome + chat ----
            Spacer(Modifier.height(14.dp))
            val listState = rememberLazyListState()
            val chat = PartyStore.chat
            // Naya message aate hi sach-much aakhri item tak (welcome / announcement ke extra items gin kar) neeche tak jao
            LaunchedEffect(chat.size) { if (chat.isNotEmpty()) listState.scrollToChatBottom() }
            // Keyboard khulne/band hone ya video ooper-neeche hone se chat ki jagah (height) badle to bhi neeche hi tiki rahe
            LaunchedEffect(listState) {
                snapshotFlow { listState.layoutInfo.viewportSize.height }.distinctUntilChanged().drop(1)
                    .collect { if (PartyStore.chat.isNotEmpty()) listState.scrollToChatBottom() }
            }
            Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { chatTopPx = it.positionInRoot().y }) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(start = 12.dp, end = 72.dp), // chat patti thodi chaudi (icons ka column 70dp ka hai)
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    val wc = AppConfigStore.element("rmWelcome")
                    if (wc.visible) Text(
                        AppConfigStore.setting("party_welcome_room", PARTY_WELCOME_TEXT).ifBlank { PARTY_WELCOME_TEXT }, color = Color(0xFF3FE0B0),
                        fontSize = (if (wc.fontSize > 0) wc.fontSize else 13).sp, fontWeight = FontWeight.Bold,
                        style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), androidx.compose.ui.geometry.Offset(1f, 1f), 4f)),
                        modifier = Modifier.cfgElement("rmWelcome").padding(12.dp)
                    )
                }
                if (!st?.announcement.isNullOrBlank()) {
                    item {
                        Text(
                            "\uD83D\uDCE2 " + (st?.announcement ?: ""), color = Color(0xFFFFE08A), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                items(chat.size) { idx ->
                    val line = chat[idx]
                    val actLine = line.act
                    if (actLine != null) {
                        RoomActivityChatCard(actLine) { SoundManager.playClick(); showActivity = true }
                        return@items
                    }
                    if (line.official) {
                        // Game ki taraf se "Official" message (jaise club join par welcome)
                        Text(
                            androidx.compose.ui.text.buildAnnotatedString {
                                pushStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFFFFD84A), fontWeight = FontWeight.Black))
                                append("\u2605 Official: ")
                                pop()
                                append(line.text)
                            },
                            color = Color(0xFFFFF3C4), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xCC3A2A00))
                                .border(1.dp, Color(0xFFFFD84A), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                        return@items
                    }
                    val g = line.gift
                    if (g != null) {
                        GiftChatLine(
                            line = g, senderName = line.name, mine = line.mine,
                            // Return-gift icon sirf us ko jise gift mila
                            showReturn = g.toGameId != 0L && g.toGameId == BackendClient.gameId,
                            onReturn = { SoundManager.playClick(); giftTo = g.fromGameId; showGifts = true }
                        )
                        return@items
                    }
                    // Chat mein kisi ki DP par tap = us ka card (Profile / Message / Gift / @) foran
                    val openLineUser: () -> Unit = {
                        if (line.gameId != 0L) {
                            SoundManager.playClick()
                            cardUser = st?.users?.firstOrNull { it.gameId == line.gameId }
                                ?: ServerMessage.PartyUser(line.gameId, line.name, line.avatar, "guest", false, line.royal, line.vip, line.officialUser)
                        }
                    }
                    if (line.image.isNotBlank()) {
                        // Baron VIP ki bheji hui photo: naam ke neeche chhoti si photo
                        Column(
                            Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.clip(CircleShape).clickable { openLineUser() }) { AvatarImage(line.avatar, 24.dp) }
                                Spacer(Modifier.width(4.dp))
                                if (line.vip.lowercase() == "baron") { VipTag("baron", 22.dp); Spacer(Modifier.width(2.dp)) }
                                Text(line.name + ":", color = if (line.mine) Color(0xFFFFD84A) else Color(0xFF8FD8FF), fontSize = 13.sp, fontWeight = FontWeight.Black)
                            }
                            Spacer(Modifier.height(4.dp))
                            coil.compose.AsyncImage(
                                model = line.image, contentDescription = "Photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(150.dp).clip(RoundedCornerShape(10.dp))
                                    .clickable { SoundManager.playClick(); viewPhoto = line.image }
                            )
                        }
                        return@items
                    }
                    // Normal message (apna bhi, doosron ka bhi): DP aage, uske saath upar naam + badges, neeche gehri patti (bubble) mein message.
                    // Lamba message ho to patti poori chaudai ki, text lambi line mein; chhota ho to patti message jitni.
                    var multi by remember(idx) { mutableStateOf(false) }
                    val vipLower = line.vip.lowercase()
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Box(Modifier.clip(CircleShape).clickable { openLineUser() }) { AvatarImage(line.avatar, 36.dp, line.gameId) }
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (vipLower == "knight" || vipLower == "baron") { VipTag(vipLower, 22.dp); Spacer(Modifier.width(2.dp)) }
                                if (line.royal in 1..5) { RoyalCrown(line.royal, 22.dp); Spacer(Modifier.width(2.dp)) }
                                if (line.officialUser) { OfficialLogo(height = 20.dp); Spacer(Modifier.width(2.dp)) }
                                // Royal fayda "Shining Nickname": naam sunehri chamak ke saath (sirf jis Royal level mein yeh fayda hai)
                                val shining = RoyalStore.levelHas(line.royal, "shining")
                                Text(
                                    line.name, color = if (shining) Color(0xFFFFE066) else if (line.mine) Color(0xFFFFD84A) else Color(0xFF8FD8FF), fontSize = 13.sp, fontWeight = FontWeight.Black,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = androidx.compose.ui.text.TextStyle(shadow = if (shining) androidx.compose.ui.graphics.Shadow(Color(0xFFFF9800), androidx.compose.ui.geometry.Offset(0f, 0f), 10f)
                                        else androidx.compose.ui.graphics.Shadow(Color(0xCC000000), androidx.compose.ui.geometry.Offset(1f, 1f), 4f))
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            ChatBodyText(
                                line, st?.users.orEmpty(), { u -> cardUser = u },
                                (if (multi) Modifier.fillMaxWidth() else Modifier)
                                    .clip(RoundedCornerShape(12.dp)).background(Color(0x66000000))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                onMultiLine = { multi = it },
                                onReply = { msgMenu = it },
                                showName = false, fontSize = 14.sp, fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            // ---- "<role> / <naam> entered the room" effect (jab bhi koi aaye) ----
            androidx.compose.animation.AnimatedVisibility(
                visible = stripOn,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 4.dp),
                enter = slideInHorizontally { it } + fadeIn(),
                exit = slideOutHorizontally { -it } + fadeOut()
            ) {
                // Patti par tap = us ka @naam foran chat box mein, keyboard khul jata hai (khud likhna nahi padta)
                stripBanner?.let { b ->
                    Box(Modifier.clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null
                    ) { SoundManager.playClick(); mentionName(b.name) }) { JoinEnterEffect(b) }
                }
            }
            // Room Clock (Stopwatch/Timer): owner/admin chalate hain, room ke sab ko dikhta hai
            PartyStore.clock?.let { RoomClockBanner(it, Modifier.align(Alignment.TopCenter).padding(top = 4.dp)) }
            }

            // ---- Reply preview: jis message ka jawab de rahe hain (X se hata sakte hain) ----
            replyTo?.let { rt ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xCC0A0A22))
                        .padding(start = 8.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.width(3.dp).height(30.dp).background(Color(0xFFFFD84A)))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Replying to " + rt.name, color = Color(0xFFFFD84A), fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        FaceInlineText(DmSticker.preview(rt.text, keepFaces = true), Color(0xFFD6E6F2), 12.sp, maxLines = 1)
                    }
                    com.voiceludo.app.ui.voiceparty.GameCloseIcon(22.dp, Modifier.clickable { replyTo = null }.padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }

            val typing = draft.isNotBlank() // message likh rahe ho (draft mein text hai)
            // ---- Bottom bar: speaker | Say something | game | gift ----
            Row(
                // Speaker / mic / emoji ab thode LEFT par (start padding kam) taake "Say something" bar left-right se badi ho
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Keyboard khula ho (message likh rahe ho) to speaker / mic / skip hat jate hain taake input poori chaudai le (lambi line)
                if (!typing) {
                // Room mute / unmute (speaker): band hone par room ki awaz aani band, dobara dabane par wapas
                // Pehle wala (original) speaker icon wapas — Yalla wala speaker hata diya (user ne bola purana lagao).
                val roomMuted = VoiceEngine.roomMuted
                CfgSlot("rmSpeaker", 40.dp, 40.dp, navController,
                    imageOverride = if (roomMuted) AppConfigStore.element("rmSpeakerOff").image else AppConfigStore.element("rmSpeaker").image,
                    onTap = {
                    SoundManager.playClick()
                    VoiceEngine.roomMuted = !roomMuted
                    toast(context, if (VoiceEngine.roomMuted) "Room muted" else "Room unmuted")
                }) {
                    // Naye icons (user ke bheje hue): room mute = room_ic_input_sound_off, room chalu = room_ic_input_sound.
                    // In icons ka apna gol background hai, isliye upar se glass circle nahi lagta (glass = false).
                    RoomGlassIcon(
                        if (roomMuted) R.drawable.room_ic_input_sound_off else R.drawable.room_ic_input_sound,
                        if (roomMuted) "Unmute room" else "Mute room", glass = false
                    )
                }
                // Apna mic (sirf mic seat par baithe ho to): neela (firozi) icon — on = mic khula, off = slash wala. Sab ke liye same.
                if (mySeat >= 0) {
                    // Naye icons: mic khula = room_ic_input_mic, mic mute = room_ic_room_mic_self_mute
                    val micRes = if (userMicOn) R.drawable.room_ic_input_mic else R.drawable.room_ic_room_mic_self_mute
                    Spacer(Modifier.width(4.dp))
                    CfgSlot("rmMic", 40.dp, 40.dp, navController,
                        imageOverride = if (userMicOn) AppConfigStore.element("rmMic").image else AppConfigStore.element("rmMicOff").image,
                        onTap = { SoundManager.playClick(); PartyStore.userMicOn = !PartyStore.userMicOn }) {
                        RoomGlassIcon(micRes, if (userMicOn) "Mute mic" else "Unmute mic", glass = false)
                    }
                    // Emoji button (mic ke sath): tap par emoji sheet
                    Spacer(Modifier.width(4.dp))
                    RoomGlassIcon(R.drawable.rmb_emoji_mic, "Emoji", Modifier.clickable { SoundManager.playClick(); showEmoji = true })
                }
                // Gift ki VIDEO chal rahi ho to hi Skip dikhta hai: tap karte hi wo video gayab (sticker / banner nahi hatte)
                if (GiftVideoQueue.current != null) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier.height(40.dp).clip(CircleShape).background(Color(0xCC2A2A45))
                            .border(1.dp, Color(0x55FFFFFF), CircleShape)
                            .clickable {
                                SoundManager.playClick()
                                GiftVideoQueue.skip()
                            }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("Skip \u23ED", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black) }
                }
                }
                Spacer(Modifier.width(6.dp))
                Row(
                    Modifier.weight(1f).cfgElement("rmChatBar").heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp))
                        .background(Color(0x99000000)).border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(12.dp))
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(painterResource(R.drawable.yalla_room_pencil_v2), "Write", Modifier.size(18.dp), contentScale = ContentScale.Fit)
                    Spacer(Modifier.width(5.dp))
                    // Keyboard khula: 4 line tak badhta hai; band: 1 line. Field khud scroll nahi karta (bahar ka verticalScroll),
                    // taake message box mein apni PNG faces apni sahi jagah dikhein (FaceFieldOverlay) — phone wala emoji nahi.
                    var chatFieldLayout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
                    Box(
                        Modifier.weight(1f).heightIn(max = if (imeUp) 98.dp else 24.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = if (imeUp) 7.dp else 0.dp)
                    ) {
                        if (draft.isEmpty()) Text(
                            "Say something", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                        )
                        BasicTextField(
                            value = draftV,
                            onValueChange = { nv ->
                                // Lamba paste radd nahi hota — hadd tak kat kar aata hai
                                val clipped = clipChat(nv.text, ROOM_CHAT_MAX, ROOM_CHAT_RAW_MAX)
                                val base = if (clipped.length == nv.text.length) nv
                                    else nv.copy(text = clipped, selection = androidx.compose.ui.text.TextRange(clipped.length))
                                draftV = if (base.text.contains('\n')) base.copy(text = base.text.replace('\n', ' ')) else base
                            },
                            singleLine = false,
                            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp),
                            visualTransformation = FaceFieldTransformation(),
                            onTextLayout = { chatFieldLayout = it },
                            cursorBrush = SolidColor(Color.White),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { sendDraft() }),
                            modifier = Modifier.fillMaxWidth().focusRequester(chatFocus),
                            decorationBox = { inner -> Box { inner(); FaceFieldOverlay(draftV.text, chatFieldLayout) } }
                        )
                    }
                    // (Message box ke andar wala peela emoji icon hata diya — sticker sheet bahar wale emoji button se khulti hai)
                }
                Spacer(Modifier.width(6.dp))
                // Game icon ab neeche bar mein nahi, right side ke shortcuts mein Messages ke upar hai (chat bar badi karne ke liye)
                // Message likhte hi: game icon ki jagah photo-send icon, gift icon ki jagah message-send icon
                // Message likhte hi: game icon ki jagah photo icon, gift ki jagah send button. Admin ki image / "tap par kaam"
                // is halat mein nahi lagti (warna admin ka gift icon dikhta rehta aur tap par gifts khulte) — sirf jagah (position) wahi rehti hai.
                // Message likhte hi: game + emoji ki jagah sirf SEND button. Khali box: emoji (photo ki jagah), game, gift.
                // Photo button wapas: message likhte waqt SEND ke saath (bayen taraf) photo icon — room chat mein photo bhejo.
                // (Server sirf Baron VIP ki photo leta hai — "Send Pictures" Baron ka fayda hai; doosron ko pehle hi bata do.)
                val gameBtn: @Composable () -> Unit = {
                    RoomGlassIcon(R.drawable.rmb_game, "Games", Modifier.clickable { SoundManager.playClick(); showGames = true })
                }
                if (typing) {
                    Box(
                        Modifier.size(40.dp).clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !sendingChatPhoto) {
                                SoundManager.playClick()
                                val myVip = st?.users?.firstOrNull { it.gameId == BackendClient.gameId && it.gameId != 0L }?.vip?.lowercase()
                                if (myVip != null && myVip != "baron") toast(context, "Sending photos in the room is for Baron VIP only")
                                else pickChatPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(R.drawable.chat_photo_btn), contentDescription = "Send photo",
                            modifier = Modifier.size(32.dp).alpha(if (sendingChatPhoto) 0.5f else 1f), contentScale = ContentScale.Fit
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    // Naya send icon (hara paper-plane, room_ic_message_send). Purane neele gole ki zaroorat nahi —
                    // icon khud transparent hai; 46dp ka box sirf tap ki jagah ke liye.
                    Box(
                        Modifier.size(46.dp).cfgElement("rmGift").clip(CircleShape)
                            .clickable { SoundManager.playClick(); sendDraft() },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(R.drawable.room_ic_message_send),
                            contentDescription = "Send",
                            modifier = Modifier.size(36.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                } else {
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).background(Color(0xCC2A2A45))
                            .border(1.dp, Color(0x55FFFFFF), CircleShape)
                            .clickable { SoundManager.playClick(); showChatStickers = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(R.drawable.dm_ic_emoji),
                            contentDescription = "Emoji",
                            modifier = Modifier.size(24.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    gameBtn()
                    Spacer(Modifier.width(6.dp))
                    CfgSlot("rmGift", 56.dp, 56.dp, navController, imageOverride = "", onTap = { showGifts = true }, onOpenGifts = { showGifts = true }) {
                        SvgaAssetBadge("svga/room_gift.svga", 56.dp)
                    }
                }
            }
        }

        // ---- Chat photo full screen: tap par band, pinch se zoom, double tap se reset ----
        viewPhoto?.let { url ->
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { viewPhoto = null },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
            ) {
                var scale by remember(url) { mutableStateOf(1f) }
                var off by remember(url) { mutableStateOf(Offset.Zero) }
                Box(
                    Modifier.fillMaxSize().background(Color(0xF2000000))
                        .pointerInput(url) {
                            detectTapGestures(
                                onTap = { viewPhoto = null },
                                onDoubleTap = { scale = 1f; off = Offset.Zero }
                            )
                        }
                        .pointerInput(url) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 5f)
                                off = if (scale > 1f) off + pan else Offset.Zero
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    coil.compose.AsyncImage(
                        model = url, contentDescription = "Photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().graphicsLayer(
                            scaleX = scale, scaleY = scale, translationX = off.x, translationY = off.y
                        )
                    )
                    Row(
                        Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Download button: photo ko Downloads folder mein save karo
                        Box(
                            Modifier.size(38.dp).clip(CircleShape).background(Color(0x99000000))
                                .clickable {
                                    SoundManager.playClick()
                                    try {
                                        val dm = context.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
                                        val req = android.app.DownloadManager.Request(android.net.Uri.parse(url))
                                            .setTitle("Hina Ludo Party photo")
                                            .setDescription("Room chat photo")
                                            .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                            .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, "hina-photo-${System.currentTimeMillis()}.jpg")
                                            .setAllowedOverMetered(true).setAllowedOverRoaming(true)
                                        dm.enqueue(req)
                                        toast(context, "Downloading photo...")
                                    } catch (e: Exception) {
                                        toast(context, "Download failed")
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(R.drawable.chat_download_btn),
                                contentDescription = "Download photo",
                                modifier = Modifier.size(24.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                        Box(
                            Modifier.size(38.dp)
                                .clip(CircleShape).background(Color(0x99000000))
                                .clickable { viewPhoto = null },
                            contentAlignment = Alignment.Center
                        ) { com.voiceludo.app.ui.voiceparty.GameCloseIcon(22.dp) }
                    }
                }
            }
        }

        // ---- Music page: Local Music list, Local Upload (folder scan) and the player ----
        if (showMusic) {
            RoomMusicOverlay(
                navController = navController,
                modifier = Modifier.windowInsetsPadding(roomInsets),
                onClose = { showMusic = false }
            )
        }

        if (showMiniMusic && !showMusic && RoomMusicPlayer.current != null) {
            // Poora player neeche (screenshot jaisa). Bahar kahin bhi tap = band; music chalta rehta hai.
            Box(
                Modifier.fillMaxSize().background(Color(0x66000000))
                    .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { showMiniMusic = false }
            )
            RoomMusicMini(
                modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(roomInsets).padding(horizontal = 8.dp, vertical = 8.dp),
                onClose = { showMiniMusic = false },
                onOpenList = { showMiniMusic = false; showMusic = true }
            )
        }

        val ytController = ytHost.controller
        if (showYt && st != null && ytController != null) {
            YouTubeRoomPanel(
                controller = ytController,
                canControl = st.canYt,   // ek room = ek YouTube: sirf owner / deputy owner (aur Official) chunte aur chalate hain
                isOwner = st.isOwner,
                modifier = Modifier.fillMaxSize().windowInsetsPadding(roomInsets),
                onClose = { showYt = false }
            )
        }

        // ---- Room panel + Settings (DP par tap) ----
        if (showUpgrade) RoomUpgradeOverlay { showUpgrade = false }
        if (showThemes) RoomThemeOverlay { showThemes = false }
        if (showRoomLock) RoomLockOverlay { showRoomLock = false }
        if (showShare && st != null) {
            RoomShareDialog(st.roomId, st.name, st.roomAvatar.ifBlank { st.ownerAvatar }, st.ownerGameId) { showShare = false }
        }
        // "..." menu (Share, Theme, Room Lock, Mic Mode, Message Cleanup, Upgrade, Daily Bonus, Settings)
        if (showInfo) {
            RoomMenuSheet(
                isOwner = st?.isOwner == true,
                isAdmin = st?.isAdmin == true,
                onDismiss = { showInfo = false },
                onShare = { showShare = true },
                onTheme = { if (st?.isOwner == true || st?.isAdmin == true) showThemes = true else toast(context, "Only the room owner or admins can open themes") },
                onRoomLock = { if (st?.isOwner == true) showRoomLock = true else toast(context, "Only the room owner can use Room Lock") },
                onMicMode = {
                    if (st?.isOwner == true) micModeDlg = true else toast(context, "Only the room owner can change this")
                },
                onCleanup = { PartyStore.chat.clear(); BackendClient.partyChatClear(); toast(context, "Chat cleared") },
                onUpgrade = { showUpgrade = true },
                onDailyBonus = { toast(context, "Daily bonus is coming soon") },
                onSettings = { showSettings = true }
            )
        }
        // Owner/admin: khali mic seat par Take / Lock / Invite
        if (seatActionIdx >= 0) {
            val idx = seatActionIdx
            val isOwnerLockedSeat = st?.seats?.getOrNull(idx)?.ownerLocked == true
            SeatActionPopup(
                ownerLocked = isOwnerLockedSeat,
                onTake = {
                    seatActionIdx = -1
                    if (VoiceEngine.hasPermission) { PartyStore.markSeatByUser(); BackendClient.partySeat(idx) }
                    else { pendingSeat = idx; micPerm.launch(Manifest.permission.RECORD_AUDIO) }
                },
                onLockToggle = { seatActionIdx = -1; BackendClient.partySeatLock(idx, !isOwnerLockedSeat) },
                onInvite = { seatActionIdx = -1; inviteSeatIdx = idx },
                onDismiss = { seatActionIdx = -1 }
            )
        }
        // Owner/admin/Official: mic par baithe bande par tap -> Remove from the mic | View profile (server: party_admin mic_remove)
        if (seatUserIdx >= 0) {
            val su = st?.seats?.getOrNull(seatUserIdx)?.takeIf { it.taken }
            if (su != null) {
                SeatUserMenuDialog(
                    name = su.name, avatar = su.avatar,
                    onProfile = {
                        seatUserIdx = -1
                        cardUser = st?.users?.firstOrNull { it.gameId == su.gameId && su.gameId != 0L }
                            ?: ServerMessage.PartyUser(su.gameId, su.name, su.avatar, "guest", false, su.royal, su.vip)
                    },
                    onRemove = { seatUserIdx = -1; BackendClient.partyAdminGame("mic_remove", su.gameId) },
                    onDismiss = { seatUserIdx = -1 }
                )
            }
        }
        if (showPanel) {
            RoomPanelOverlay(
                navController = navController,
                modifier = Modifier.windowInsetsPadding(roomInsets),
                onClose = { showPanel = false },
                onOpenSettings = { showSettings = true },
                onEditPhoto = {
                    if (st?.isOwner == true) {
                        pickRoomPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    } else {
                        toast(context, "Only the room owner can change the room photo")
                    }
                }
            )
        }
        // ---- Message par tap: Reply / Copy / Report ----
        msgMenu?.let { ml ->
            androidx.compose.ui.window.Dialog(onDismissRequest = { msgMenu = null }) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF1B1F3A)).padding(vertical = 8.dp)
                ) {
                    FaceInlineText(
                        ml.name + ": " + DmSticker.preview(ml.text, keepFaces = true), Color(0xFFB9C7E8), 12.sp, maxLines = 2,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                    )
                    MsgMenuRow("Reply", Color.White) { replyTo = ml; msgMenu = null; chatFocus.requestFocus() }
                    MsgMenuRow("Copy", Color.White) {
                        clipboardMgr.setText(androidx.compose.ui.text.AnnotatedString(ml.text))
                        toast(context, "Message copied"); msgMenu = null
                    }
                    if (ml.gameId != 0L && ml.gameId != BackendClient.gameId) MsgMenuRow("Report", Color(0xFFFF6B6B)) { reportMsg = ml; msgMenu = null }
                }
            }
        }
        reportMsg?.let { rm ->
            UpReportDialog(rm.name, rm.avatar, "", onClose = { reportMsg = null }, message = rm.text) { reason ->
                BackendClient.reportUser(rm.gameId, reason, rm.text)
                toast(context, "Report submitted. Thank you.")
                reportMsg = null
            }
        }
        cardUser?.let { u ->
            RoomUserCardSheet(
                user = u, st = st, onDismiss = { cardUser = null },
                onMessage = { gid -> dmWith = gid },
                onSendGift = { gid -> giftTo = gid; showGifts = true },
                onOpenProfile = { pu -> navController.openUserProfile(pu.gameId, pu.name, pu.avatar, pu.royal, pu.vip) },
                onMention = { mu -> mentionName(mu.name) } // @naam chat box mein (draft 300 se lamba na ho)
            )
        }
        if (showUsers) {
            RoomUsersSheet(
                users = st?.users ?: emptyList(),
                totalCount = st?.members ?: 1,
                onPick = { u -> showUsers = false; cardUser = u },
                onDismiss = { showUsers = false }
            )
        }
        if (showSettings) {
            RoomSettingsOverlay(
                navController = navController,
                modifier = Modifier.windowInsetsPadding(roomInsets),
                onClose = { showSettings = false },
                onEditPhoto = {
                    if (st?.isOwner == true) {
                        pickRoomPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    } else {
                        toast(context, "Only the room owner can change the room photo")
                    }
                }
            )
        }
        // Message: room chhode bagair DM chat (back = sirf DM band)
        if (dmWith != 0L) {
            Box(Modifier.fillMaxSize()) {
                DmChatScreen(navController, dmWith.toString(), onBack = { dmWith = 0L })
            }
        }
        // Stickers: sab ke liye jo sticker aaye woh screen par; gift icon dabane par neeche 4-4 ka sheet
        StickerOverlay(PartyStore.stickerQueue)
        GiftVideoOverlay()
        MoneyRainOverlay()
        // Magic Card laga: sab ke saamne bada card (kaun sa, kis ne kis par, 10 min), ~3.5 sec
        MagicAnnounceOverlay()
        GiftBannerOverlay(PartyStore.bannerQueue, topPx = chatTopPx)
        // PK Battle ke score pill sab animation / sticker / banner ke upar — lekin koi panel / sheet / card khula ho
        // (room Profile / Settings / Members, gift sheet, user card waghera) to NAHI — pehle wo panel ke upar bhi aa jate the.
        val anyPanelOpen = showPanel || showSettings || showUsers || showGifts || showInfo || showUpgrade || showThemes ||
            showMusic || showGames || showGs || showPk || showYt || showActivity || showShare || showTrophy || showRoomLock ||
            showEmoji || showChatStickers || cardUser != null
        if (!anyPanelOpen) PkPillTopLayer()
        // Magic Card picker (user card se khulta hai) — poori screen par neeche se sheet
        MagicCardPickerHost()
        if (showChatStickers) {
            DmStickerSheet(
                onPick = { token ->
                    if (DmSticker.parse(token)?.kind == "face") {
                        // Face: phone ke emoji ki tarah message box mein (cursor par) judti hai — alag "gift jaisa" message nahi.
                        // Sheet khula rehta hai taake kai faces ek saath daal sako; phir Send.
                        // Har face sirf 1 harf gini jati hai — ek message mein jitni marzi faces
                        if (fitsChat(draftV.text + token, ROOM_CHAT_MAX, ROOM_CHAT_RAW_MAX)) {
                            val sel = draftV.selection
                            val a = minOf(sel.start, sel.end).coerceIn(0, draftV.text.length)
                            val b = maxOf(sel.start, sel.end).coerceIn(0, draftV.text.length)
                            val t = draftV.text.substring(0, a) + token + draftV.text.substring(b)
                            draftV = androidx.compose.ui.text.input.TextFieldValue(t, androidx.compose.ui.text.TextRange(a + token.length))
                        }
                    } else {
                        // GIF sticker: pehle jaisa seedha chat mein
                        BackendClient.partyChat(token); showChatStickers = false
                    }
                },
                onDismiss = { showChatStickers = false }
            )
        }
        if (showEmoji) {
            EmojiSheet(
                onPick = { id ->
                    // Sirf mic seat par baithe user ke liye (button bhi tabhi dikhta hai)
                    if (mySeat >= 0) BackendClient.partyEmoji(id)
                    showEmoji = false
                },
                onDismiss = { showEmoji = false }
            )
        }
        if (showGifts) {
            StickerSheet(
                initialTo = giftTo,
                // Mic par baithe pehle, phir room ke baaki log — apne aap ko bhi gift bhej sakte hain ("Me")
                recipients = run {
                    val s = PartyStore.state
                    val me = BackendClient.gameId
                    val fromSeats = (s?.seats ?: emptyList()).filter { it.taken }.map { GiftRecipient(it.gameId, it.name, it.avatar) }
                    val fromUsers = (s?.users ?: emptyList()).map { GiftRecipient(it.gameId, it.name, it.avatar) }
                    (fromSeats + fromUsers).filter { it.gameId != 0L }.distinctBy { it.gameId }
                        .map { if (it.gameId == me) it.copy(name = "Me") else it }
                },
                // Everyone: room ke saare asal (bots nahi) log, apne aap ko chhod kar
                everyoneCount = run {
                    val s = PartyStore.state
                    val me = BackendClient.gameId
                    ((s?.seats ?: emptyList()).filter { it.taken }.map { it.gameId } + (s?.users ?: emptyList()).map { it.gameId })
                        .filter { it != 0L && it != me && !isRoomBotId(it) }.distinct().size
                },
                onSend = { id, n, to ->
                    // Pichla gift abhi process ho raha ho to dobara na bhejo (double charge se bachne ke liye)
                    if (!giftPending) {
                        if (to == GIFT_EVERYONE) {
                            val s = PartyStore.state
                            val me = BackendClient.gameId
                            val targets = ((s?.seats ?: emptyList()).filter { it.taken }.map { it.gameId } + (s?.users ?: emptyList()).map { it.gameId })
                                .filter { it != 0L && it != me && !isRoomBotId(it) }.distinct()
                            giftToEveryone(context, id, n, targets) { giftTo = 0L } // sheet khula rehta hai: dobara Send = wahi banda
                        } else {
                            BackendClient.partyGift(id, n, to)
                            giftReplyWatch(context) { giftTo = 0L } // sheet khula rehta hai: dobara Send = wahi banda
                        }
                    }
                },
                onDismiss = { showGifts = false; giftTo = 0L },
                // Backpack se (CDK wale free gifts) — sirf ek bande ko; server bag se nikalta hai (cdk.go)
                onSendBag = { id, n, to ->
                    if (!giftPending) {
                        if (to == GIFT_EVERYONE) {
                            // Everyone: room ke har asli active bande ko (bots nahi, apne aap ko nahi) ek ek
                            val s = PartyStore.state
                            val me = BackendClient.gameId
                            val targets = ((s?.seats ?: emptyList()).filter { it.taken }.map { it.gameId } + (s?.users ?: emptyList()).map { it.gameId })
                                .filter { it != 0L && it != me && !isRoomBotId(it) }.distinct()
                            giftToEveryone(context, id, n, targets, fromBag = true) { giftTo = 0L }
                        } else {
                            BackendClient.partyGiftBag(id, n, to)
                            giftReplyWatch(context) { giftTo = 0L } // sheet khula rehta hai: dobara Send = wahi banda
                        }
                    }
                }
            )
        }
        if (showTrophy) TrophyDialog(onDismiss = { showTrophy = false })
        if (showGames) FunCenterDialog(canControl = st?.isOwner == true || st?.isAdmin == true, onPkBattle = { showGames = false; showPk = true }, onGiftScoring = { showGames = false; showGs = true }, onYouTube = { showGames = false; ytHost.ensure(); showYt = true }, onActivity = { showGames = false; showActivity = true }, onDismiss = { showGames = false })
        if (showBatteryAsk) androidx.compose.material3.AlertDialog(
            onDismissRequest = { com.voiceludo.app.audio.BatteryHelper.markAsked(context); showBatteryAsk = false },
            title = { Text("Keep voice running", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Your phone's battery saver can stop the voice when the app is in the background or the screen is off. " +
                        "Tap Allow so others can keep hearing you and you can keep hearing them."
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    showBatteryAsk = false
                    com.voiceludo.app.audio.BatteryHelper.request(context)
                }) { Text("Allow") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = {
                    com.voiceludo.app.audio.BatteryHelper.markAsked(context); showBatteryAsk = false
                }) { Text("Later") }
            }
        )
        if (showActivity) RoomActivitySheet(canEdit = st?.isOwner == true || st?.isAdmin == true || st?.isOfficial == true, onDismiss = { showActivity = false })
        if (showGs) GsSheet(canControl = st?.isOwner == true || st?.isAdmin == true, onDismiss = { showGs = false })
        if (showPk) PkBattleSheet(canControl = st?.isOwner == true || st?.isAdmin == true, onDismiss = { showPk = false })
        // Gift Scoring ka time khatam: sab se zyada points wala "NO.1" (DP + naam + points), neeche 2, 3 ... ; X se band (har baar ek hi baar)
        val gsRes = PartyStore.gs
        if (gsRes != null && gsRes.phase == "done" && gsRes.ranking.isNotEmpty() && gsRes.gsId != gsResultClosedId) {
            GsResultDialog(gsRes, onClose = { gsResultClosedId = gsRes.gsId })
        }
        // PK khatam hote hi result: jeetne wali team ka sab se zyada score wala sab se ooper (naam + DP), phir baaki; Close se band (har battle ek hi baar)
        val pkRes = PartyStore.pk
        if (pkRes != null && pkRes.phase == "celebrate" && pkRes.ranking.isNotEmpty() && pkRes.battleId != pkResultClosedId) {
            PkResultDialog(pkRes, onClose = { pkResultClosedId = pkRes.battleId })
        }
        // Royal Vehicle ki entry: screen ke beech poori chaurai mein gaadi + naam (~6.5 sec, phir khud hat jati hai)
        if (vehicleOn.isNotBlank()) {
            key(vehicleSeq) {
                // Gaadi / baaz par tap se @naam BAND: wo screen ke beech mein hoti hai aur keyboard khula ho to message box /
                // send button ke upar aa jati thi — likhte waqt khud naam aa jata tha. Naam sirf "entered the room" PATTI par tap se.
                VehicleRoomEntry(vehicleOn, vehicleName, Modifier.align(Alignment.Center), onTap = null)
            }
            // (Kab hat-na hai: upar wala qataar chalane wala LaunchedEffect — poora waqt chal kar hi hat-ta hai)
        }
        // Room Activity: room mein aate hi (ya nayi activity lagte hi) neeche photo wala card ~8 sec; tap = poori activity
        // (Neeche wala popup card band — activity ab chat ke andar card ki tarah aati hai: RoomActivityChatCard)
        // Admin panel ke aage / sabse upar wale items (icons, GIF, text, buttons)
        ConfigScreenElements("room", navController, "front")
        ConfigScreenElements("room", navController, "top")
        if (roomLoading) com.voiceludo.app.ui.common.RoomLoadingPopup(navController)
    }

    // ---- Dialogs ----
    if (confirmExit) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { confirmExit = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                Modifier.fillMaxSize().clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null
                ) { confirmExit = false },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        painterResource(R.drawable.room_keep), "Keep",
                        Modifier.size(84.dp).clickable { confirmExit = false; PartyStore.kept = true; navController.safePop() }
                    )
                    Text("Keep", color = Color(0xFF7FF0CF), fontSize = 20.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(44.dp))
                    Image(
                        painterResource(R.drawable.room_exit), "Exit",
                        Modifier.size(84.dp).clickable { confirmExit = false; leave() }
                    )
                    Text("Exit", color = Color(0xFF7FF0CF), fontSize = 20.sp, fontWeight = FontWeight.Black)
                }
            }
        }
    }
    if (inviteSeatIdx >= 0) {
        val takenIds = (st?.seats ?: emptyList()).filter { it.taken }.map { it.gameId }.toSet()
        InviteToMicDialog(
            users = (st?.users ?: emptyList()).filter { it.gameId != 0L && it.gameId != BackendClient.gameId && it.gameId !in takenIds },
            onInvite = { gid ->
                BackendClient.partyInvite(inviteSeatIdx, gid)
                toast(context, "Invitation sent")
                inviteSeatIdx = -1
            },
            onDismiss = { inviteSeatIdx = -1 }
        )
    }
    // Mujhe owner/admin ne mic par bulaya
    PartyStore.invite?.let { inv ->
        RoomConfirmDialog(
            "Mic Invitation", "${inv.name} invited you to take the mic.", "Take Mic",
            { PartyStore.invite = null }
        ) {
            PartyStore.invite = null
            if (VoiceEngine.hasPermission) { PartyStore.markSeatByUser(); BackendClient.partySeat(inv.seat) }
            else { pendingSeat = inv.seat; micPerm.launch(Manifest.permission.RECORD_AUDIO) }
        }
    }
    // Mujhe owner/admin ne room ka member banne ko bulaya (Set Role) — marzi meri: Join dabaoon to hi member banta hoon
    PartyStore.memberInvite?.let { inv ->
        RoomConfirmDialog(
            "Room Invitation", "${inv.name} invited you to join this room as a member.", "Join",
            { PartyStore.memberInvite = null }
        ) {
            PartyStore.memberInvite = null
            BackendClient.partyMember("join")
        }
    }
    if (micModeDlg) {
        RoomChoiceDialog(
            "Mic Mode",
            listOf(
                "5" to "5 Mic  (hide the locked mics)", "10" to "10 Mic",
                "15" to (if (st?.seats15Available == true) "15 Mic" else "15 Mic  (Room Level ${st?.seats15Level ?: 30} or Official room)"),
                "team" to "Team Mode  (2 mics together)"
            ),
            if (st?.teamMode == true) "team" else (st?.seatsShown ?: 10).let { if (it >= 15) "15" else if (it >= 10) "10" else "5" },
            onPick = {
                if (it == "team") BackendClient.partySetTeamMode(true) else BackendClient.partySetSeatMode(it.toInt())
                micModeDlg = false
            },
            onDismiss = { micModeDlg = false }
        )
    }
    if (seatMenu) {
        // Apni seat par tap: "Leave the mic" / "Open my Profile" (MicSelfMenu.kt). Mute ab neeche bar ke mic button se.
        MicSelfMenu(
            onLeaveMic = { seatMenu = false; BackendClient.partySeat(-1) },
            onOpenProfile = {
                seatMenu = false
                val myId = BackendClient.gameId
                val mine = st?.seats?.getOrNull(mySeat)
                cardUser = st?.users?.firstOrNull { it.gameId == myId && myId != 0L }
                    ?: mine?.let { ServerMessage.PartyUser(it.gameId, it.name, it.avatar, "guest", false, it.royal, it.vip) }
            },
            onDismiss = { seatMenu = false }
        )
    }
}

// Royal 3 / 4 / 5 ki entry patti. SVGA ka asli size 560x140 (4:1) hai, isliye patti 300dp x 75dp par bina kheenche dikhti hai.
// SVGA ke andar lambi patti (pill) x 2%..98% aur y 32%..87% mein hai (upar crown + wings, neeche heera) —
// DP aur text usi pill ke andar rakhe hain: pill = start 6dp..294dp, upar 24dp, neeche 10dp (41dp unchai).
@Composable
internal fun RoyalEnterPanel(b: PartyJoinBanner, level: Int, roleText: String, preview: Boolean = false) {
    val shadow = androidx.compose.ui.text.TextStyle(
        shadow = androidx.compose.ui.graphics.Shadow(Color(0x99000000), Offset(0f, 2f), 4f)
    )
    Box(Modifier.width(300.dp).aspectRatio(4f)) {
        // Admin panel se apni SVGA lagi ho to wohi; warna APK ke andar wali (RoyalFxStore: server ki ijazat par)
        val customEntry = royalEntryBgUrl(level)
        if (customEntry.isNotBlank()) SvgaStretch(customEntry, "", Modifier.matchParentSize())
        else SvgaFx("entry", level, Modifier.matchParentSize(), preview = preview)
        Row(
            Modifier.fillMaxSize().padding(start = 14.dp, end = 20.dp, top = 24.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(35.dp).clip(CircleShape).background(Color(0xFF1B1038)).border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) { AvatarImage(b.avatar, 32.dp) }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                if (roleText.isNotEmpty()) {
                    Text(roleText, color = Color(0xFFFFF3C4), fontSize = 10.sp, fontWeight = FontWeight.Black, maxLines = 1, style = shadow)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Official ID wale ka OFFICIAL logo naam ke aage (thode wakfe se)
                    if (b.officialUser) {
                        OfficialLogo(height = 14.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        b.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, style = shadow,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(" entered the room", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1, style = shadow)
                }
            }
        }
    }
}

// Entry Effect "Red Rose Banner": animated gulab wali patti (EntryBannerFx), DP aur naam patti ke andar.
// Patti 300dp x 105dp (830:290) hai; andar ki lambi bar upar 39dp se neeche 80dp tak hai.
@Composable
internal fun BannerEnterPanel(b: PartyJoinBanner, roleText: String) {
    val shadow = androidx.compose.ui.text.TextStyle(
        shadow = androidx.compose.ui.graphics.Shadow(Color(0x99000000), Offset(0f, 2f), 4f)
    )
    Box(Modifier.width(300.dp).aspectRatio(830f / 290f)) {
        EntryBannerFx(Modifier.matchParentSize())
        Row(
            Modifier.fillMaxSize().padding(start = 24.dp, end = 26.dp, top = 38.dp, bottom = 25.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(31.dp).clip(CircleShape).background(Color(0xFF3A0A12)).border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) { AvatarImage(b.avatar, 28.dp) }
            Spacer(Modifier.width(7.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                if (roleText.isNotEmpty()) {
                    Text(roleText, color = Color(0xFFFFF3C4), fontSize = 9.sp, fontWeight = FontWeight.Black, maxLines = 1, style = shadow)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (b.officialUser) {
                        OfficialLogo(height = 12.dp)
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        b.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, style = shadow,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(" entered the room", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, style = shadow)
                }
            }
        }
    }
}

// Khareeda hua naya animated banner (assets/entryfx/<file>.svg): banner chalta hua, us ke beech wale panel par DP + naam.
// Chaurai 300dp, unchai SVG ke asli naap (w/h) se; naam banner ke panel ke centre (fx.nameY) par.
@Composable
internal fun SoonBannerEnterPanel(b: PartyJoinBanner, roleText: String, fx: SoonFx) {
    val shadow = androidx.compose.ui.text.TextStyle(
        shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), Offset(0f, 2f), 5f)
    )
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.width(300.dp).aspectRatio(fx.w / fx.h)) {
        AssetSvgAnim("entryfx/${fx.file}.svg", Modifier.matchParentSize())
        Row(
            Modifier.fillMaxWidth().padding(horizontal = maxWidth * 0.13f)
                .align(Alignment.TopCenter).padding(top = (maxHeight * fx.nameY - 14.dp).coerceAtLeast(0.dp)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(Color(0xFF1B1038)).border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) { AvatarImage(b.avatar, 25.dp) }
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.Center) {
                if (roleText.isNotEmpty()) {
                    Text(roleText, color = Color(0xFFFFF3C4), fontSize = 9.sp, fontWeight = FontWeight.Black, maxLines = 1, style = shadow)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (b.officialUser) {
                        OfficialLogo(height = 12.dp)
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        b.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, style = shadow,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(" entered the room", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, style = shadow)
                }
            }
        }
    }
}

// Room mein koi aaye to dikhne wala effect: [DP]  Owner / <naam> entered the room  (role ke hisab se rang)
@Composable
private fun JoinEnterEffect(b: PartyJoinBanner) {
    val (c1, c2) = when (b.role) {
        "owner" -> Color(0xFFB14DFF) to Color(0xFF3B2A9A)
        "admin" -> Color(0xFF2FA8FF) to Color(0xFF2A3F9A)
        "member" -> Color(0xFF2FD3A0) to Color(0xFF2A5A9A)
        else -> Color(0xFF6C5CE7) to Color(0xFF2A2A6A)
    }
    val roleText = when (b.role) { "owner" -> "Owner"; "admin" -> "Admin"; "member" -> "Member"; else -> "" }
    // Royal 3 / 4 / 5 wale ki entry par uska apna chalta hua SVGA patti (purple / hara / laal); baaki ke liye pehle jaisi gradient patti
    // Entry Effects (shop) mein user ne jo chuna ho wahi: "banner_red" = gulab wala animated banner, "royal3/4/5" = us level ki patti;
    // kuch nahi chuna to pehle jaisa (apne Royal level ki patti)
    val chosenFx = com.voiceludo.app.net.EntryFxStore.fxOf(b.gameId)
    if (chosenFx == com.voiceludo.app.net.EntryFxStore.BANNER_RED) {
        BannerEnterPanel(b, roleText)
        return
    }
    // Diamonds se khareeda hua naya banner (fx_green / fx_pink ... — Entry Effects screen, soon_items.go)
    soonFxOf(chosenFx)?.let { fx ->
        SoonBannerEnterPanel(b, roleText, fx)
        return
    }
    val chosenLevel = if (chosenFx.startsWith("royal")) chosenFx.removePrefix("royal").toIntOrNull() ?: 0 else 0
    val entryR = if (chosenLevel in 3..5) chosenLevel else if (b.royal >= 3) b.royal.coerceAtMost(5) else 0
    if (entryR > 0) {
        RoyalEnterPanel(b, entryR, roleText)
        return
    }
    Box(Modifier.widthIn(max = 300.dp)) {
        Box(
            Modifier.padding(start = 24.dp).clip(RoundedCornerShape(topEnd = 22.dp, bottomEnd = 22.dp, topStart = 12.dp, bottomStart = 12.dp))
        ) {
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(c1, c2))))
        Column(
            Modifier.padding(start = 32.dp, end = 14.dp, top = 5.dp, bottom = 7.dp)
        ) {
            if (roleText.isNotEmpty()) {
                Text(roleText, color = Color(0xFFEBDDFF), fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    b.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                Text("  entered the room", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black, maxLines = 1)
            }
        }
        }
        Box(
            Modifier.align(Alignment.CenterStart).size(50.dp).clip(CircleShape)
                .background(Color(0xFF1B1038)).border(2.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center
        ) { AvatarImage(b.avatar, 44.dp) }
        // Royal / VIP DP ke neeche chhote badge
        DpBadgeRow(b.royal, b.vip, 20.dp, roomMode = true, official = b.officialUser, modifier = Modifier.align(Alignment.BottomStart).offset(x = 5.dp, y = 4.dp))
    }
}

// on_mic.svga (assets/img) ka size — DP (54dp) ke around ring ki chaurai; chhota/bada karna ho to yahan badlein
private val MIC_WAVE_SIZE = 90.dp
private const val MIC_WAVE_KEY = "asset://on_mic.svga"

// Bolte waqt DP ke around safed ripple (design: 3 bhare gole, radius DP ke 1.04x se 1.42x tak phailte hain,
// opacity .7 -> .65 -> .5 -> 0, 1.44s ka cycle, har gola 0.48s ke fark se). DP ke andar ka hissa khali rehta hai.
// Royal level ke hisaab se ripple ka rang (level server se aata hai: seat.royal):
// 0-1 safed (normal), 2 neela, 3 peela, 4 hara, 5 laal + peela mix.
private val RIPPLE_BLUE = Color(0xFF3FA9FF)
private val RIPPLE_YELLOW = Color(0xFFFFD84A)
private val RIPPLE_GREEN = Color(0xFF3CE06B)
private val RIPPLE_RED = Color(0xFFFF3B3B)

@Composable
private fun MicSpeakingRipple(avatarSize: Dp, royal: Int = 0, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "micRipple")
    val p by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1440, easing = LinearEasing)),
        label = "micRippleP"
    )
    Canvas(modifier) {
        val c = center
        val hole = avatarSize.toPx() / 2f
        val unit = hole / 34f // design mein DP ka radius 34 unit
        val holePath = androidx.compose.ui.graphics.Path().apply {
            addOval(androidx.compose.ui.geometry.Rect(c, hole))
        }
        clipPath(holePath, androidx.compose.ui.graphics.ClipOp.Difference) {
            for (k in 0..2) {
                val f = (p + k / 3f) % 1f
                val a = when {
                    f < 0.4f -> 0.7f + (0.65f - 0.7f) * (f / 0.4f)
                    f < 0.7f -> 0.65f + (0.5f - 0.65f) * ((f - 0.4f) / 0.3f)
                    else -> 0.5f * (1f - (f - 0.7f) / 0.3f)
                }
                val rad = (35.4f + (48.2f - 35.4f) * f) * unit
                if (royal >= 5) {
                    // Royal 5: andar se peela, bahar ki taraf laal — dono mix
                    val h = (hole / rad).coerceIn(0.01f, 0.99f)
                    drawCircle(
                        brush = androidx.compose.ui.graphics.Brush.radialGradient(
                            colorStops = arrayOf(0f to RIPPLE_YELLOW.copy(alpha = a), h to RIPPLE_YELLOW.copy(alpha = a), 1f to RIPPLE_RED.copy(alpha = a)),
                            center = c, radius = rad
                        ),
                        radius = rad, center = c
                    )
                } else {
                    val col = when (royal) {
                        2 -> RIPPLE_BLUE
                        3 -> RIPPLE_YELLOW
                        4 -> RIPPLE_GREEN
                        else -> Color.White
                    }
                    drawCircle(col.copy(alpha = a), radius = rad, center = c)
                }
            }
        }
    }
}

@Composable
private fun MicSpeakingWave(modifier: Modifier = Modifier) {
    val holder = remember { arrayOfNulls<com.opensource.svgaplayer.SVGAImageView>(1) }
    DisposableEffect(Unit) {
        onDispose { holder[0]?.stopAnimation(true); holder[0] = null }
    }
    androidx.compose.ui.viewinterop.AndroidView(
        modifier = modifier,
        factory = { ctx ->
            com.opensource.svgaplayer.SVGAImageView(ctx).apply {
                holder[0] = this
                loops = 0 // jab tak bol raha hai chalti rahe
                clearsAfterStop = true
                scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                isClickable = false
                isFocusable = false
                val self = this
                val cached = com.voiceludo.app.net.ConfigAssetCache.svgaEntity(MIC_WAVE_KEY)
                if (cached != null) {
                    self.setVideoItem(cached); self.startAnimation()
                } else runCatching {
                    com.opensource.svgaplayer.SVGAParser(ctx).decodeFromAssets("img/on_mic.svga",
                        object : com.opensource.svgaplayer.SVGAParser.ParseCompletion {
                            override fun onComplete(videoItem: com.opensource.svgaplayer.SVGAVideoEntity) {
                                com.voiceludo.app.net.ConfigAssetCache.putSvga(MIC_WAVE_KEY, videoItem)
                                self.setVideoItem(videoItem); self.startAnimation()
                            }
                            override fun onError() {}
                        })
                }
            }
        }
    )
}

// Take-mic SVGA ka size (asal canvas 222x222 hai, art lagbhag 55% mein) — seat DP (54dp) ke around ring/roshni
private val TAKE_MIC_ANIM_SIZE = 120.dp

// Mute hone par seat par "mic off" icon kitna opaque rahe (1.0 = DP bilkul chhup jaye, kam karo to DP zyada nazar aayegi)
private const val SEAT_MUTED_OVERLAY_ALPHA = 0.55f

// Mic seat ka size: pehle 54dp tha, ab 2dp chhota (log paas paas baithte the). Column ki chaudai size se 2dp zyada.
private val MIC_SEAT_SIZE = 52.dp
private val MIC_SEAT_W = 54.dp

// Magic Card seat par: card DP ke UPAR (saamne) draw hota hai; card ka beech transparent hai to DP andar se
// nazar aati hai. Card laga ho to DP us gol hisse jitni (MAGIC_CARD_DP_FIT), card na ho to poori 52dp.
// 70dp card = DP se har taraf ~9dp bahar. Seats ka faasla ~74dp hai, to card paas wali seat tak nahi pohanchta.
// MAGIC_CARD_LIFT ab 0: card ab DP ke upar hai, is liye uska gol hissa DP ke bilkul beech mein hona chahiye
// (pehle -5dp tha — upar khiska hua frame DP ke sar ko zyada dhakta aur neeche se khali dikhta).
private val MAGIC_CARD_MAX = 70.dp
private val MAGIC_CARD_LIFT = 0.dp
// Card laga ho to DP card ke andar wale gol hisse se kitni badi ho (1.06 = 6% badi, kinara frame ke neeche chhupta hai)
private const val MAGIC_CARD_DP_FIT = 1.06f
// Card laga ho to DP ka size — HAR card par ek jaisa (pehle chhote gol hisse wale cards DP ko 26-35dp kar dete the).
// Card is ke hisaab se bada hota hai, MAGIC_SEAT_CARD_MAX tak. Admin panel Settings se bina naye build ke badal sakte ho:
//   magic_dp_size  = DP ka size dp mein (30..52, default 46)
//   magic_card_max = card ka sab se bada size dp mein (60..130, default 92)
private const val MAGIC_SEAT_DP_DEFAULT = 46
private const val MAGIC_SEAT_CARD_MAX_DEFAULT = 92

private fun magicSeatSetting(key: String, def: Int, min: Int, max: Int): Dp =
    (AppConfigStore.config.settings[key]?.filter { it.isDigit() }?.toIntOrNull() ?: def).coerceIn(min, max).dp

// Mic seat ka naam saaf: chhupe akshar (zero-width, direction badalne wale bidi controls, BOM) hatao, khali jagah ek,
// shuru / aakhir ki khali jagah hatao. Naam mein emoji / sajawat wahi rehti hai.
private val SEAT_NAME_INVISIBLE = Regex("[\\u0000-\\u001F\\u007F\\u00AD\\u200B\\u200E\\u200F\\u202A-\\u202E\\u2060-\\u206F\\uFEFF]")
private fun seatDisplayName(name: String): String =
    name.replace(SEAT_NAME_INVISIBLE, "").replace(Regex("\\s+"), " ").trim()

@Composable
private fun MicSeat(
    index: Int, name: String, avatar: String, taken: Boolean, mine: Boolean,
    speaking: Boolean, muted: Boolean, locked: Boolean = false, music: Boolean = false,
    royal: Int = 0, vip: String = "", official: Boolean = false, frame: String = "", emoji: PartyEmojiEvent? = null,
    gameId: Long = 0L,
    takeMic: PartyTakeMicEvent? = null, onClick: () -> Unit
) {
    // Mic seat par koi profile frame nahi dikhta (sirf DP)
    // Magic Card DP ke UPAR (saamne) lagta hai; DP card ke andar wale gol hisse mein fit hoti hai (neeche photoSize).
    // Seat ka box MIC_SEAT_SIZE hi rehta hai, is liye naam / doosri seats apni jagah se nahi hilte.
    val magicCard = if (taken && gameId != 0L) com.voiceludo.app.net.MagicStore.cardOf(gameId) else ""
    // Card ab DP ke UPAR lagta hai, is liye card laga ho to DP card ke beech wale gol (transparent) hisse jitni
    // (+6% taake kinara frame ke neeche chhupe, beech mein khali jagah na dikhe). Warna 52dp DP frame ke bahar nikalti thi.
    // Seat ka box phir bhi MIC_SEAT_SIZE hi rehta hai — naam / doosri seats nahi hilte. Card na ho to DP pehle jaisi 52dp.
    // Ab: DP har card par ek jitni (magic_dp_size, default 46dp), card us ke gird bada (magic_card_max tak).
    // NAYA: Magic Card ka poora size = mic seat jitna (MIC_SEAT_SIZE, 52dp) — na mic se bada (bahar), na chhota (andar).
    // Pehle card 92dp tak ban jata tha aur baaki mics se bada dikhta tha. DP card ke andar wale gol hisse mein (thodi badi,
    // MAGIC_CARD_DP_FIT, taake kinara card ke neeche chhupe). Admin Settings "magic_card_size" (40..80 dp) se badal sakte ho.
    // FINAL: DP hamesha poori mic jitni (MIC_SEAT_SIZE) — card laga ho tab bhi chhoti nahi hoti.
    // Card DP ke UPAR (saamne) lagta hai aur uska gol (transparent) hissa bilkul mic/DP ke kinare par baithta hai:
    // card = mic / (gol hissa x fit). Isse frame ki ring DP ke kinare par aati hai (frame chhota nahi hota), sajawat bahar.
    // Card ki hadd: admin Settings "magic_card_max" (60..130 dp, default 92) — bahut chhote gol wale cards us hadd par ruk jate hain
    // (tab DP phir bhi poori mic jitni rehti hai).
    val photoSize = MIC_SEAT_SIZE
    val magicCardSize = if (magicCard.isNotBlank())
        minOf(MIC_SEAT_SIZE / (MagicCatalog.inner(magicCard) * MAGIC_CARD_DP_FIT),
            magicSeatSetting("magic_card_max", MAGIC_SEAT_CARD_MAX_DEFAULT, 60, 130))
    else MAGIC_CARD_MAX
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.cfgElement("rmSeat").width(MIC_SEAT_W)) {
        // Fixed MIC_SEAT_SIZE ka box — andar ka SVGA bada ho kar bhi seat ki jagah/height nahi badalta (mic upar-neeche nahi hota)
        Box(modifier = Modifier.size(MIC_SEAT_SIZE), contentAlignment = Alignment.Center) {
        // Jiski awaaz aa rahi ho uski DP ke around ripple chalti hai; mic off / chup ho to band.
        // Ab ripple SAB SE PEHLE draw hoti hai = sab se peeche. Magic Card laga ho to card ripple ke UPAR (saamne)
        // nazar aata hai — bolte waqt card ripple ke peeche nahi chhupta. Ripple (80dp) card (70dp) se badi hai,
        // is liye card ke bahar ripple ka kinara phir bhi dikhta hai.
        // Card bada ho to ripple bhi card ke hisaab se badi (ripple ka gol = card ka ~72%), taake card ke peeche chhup na jaye.
        // Card na ho to pehle jaisi (52dp DP, 80dp ka box).
        val rippleBase = MIC_SEAT_SIZE // awaaz ki ripple hamesha DP ke kinare se nikalti hai (card uske upar)
        if (taken && speaking && !muted) MicSpeakingRipple(rippleBase, royal, Modifier.requiredSize(maxOf(80.dp, rippleBase * 1.5f)))
        Box(
            Modifier.size(photoSize).clip(CircleShape)
                // Baithe hue user ki DP par koi gola/ring/frame nahi — sirf DP. Khali seat par pehle jaisa.
                .then(if (taken) Modifier else Modifier.background(Color(0x55B8B8D8)).border(BorderStroke(1.dp, Color(0x44FFFFFF)), CircleShape))
                .clickable { SoundManager.playClick(); onClick() },
            contentAlignment = Alignment.Center
        ) {
            if (!taken) AppConfigStore.element("rmSeat").image.takeIf { it.isNotBlank() }?.let {
                RemoteArt(it, Modifier.fillMaxSize().clip(CircleShape), ContentScale.Crop)
            }
            if (taken) {
                // DP hamesha rehti hai — emoji/sticker chalte waqt bhi gayab nahi hoti. Sticker DP se bada (SEAT_EMOJI_SIZE)
                // aur DP ke UPAR draw hota hai, is liye DP bas uske peeche chhup jati hai; sticker khatam to DP wahin nazar aati hai.
                AvatarImage(avatar, photoSize, gameId)
                if (muted) {
                    // Mic band: naya kala outline "mic off" (slash wala) icon DP ke BEECH mein (poori DP par), badge/crown ke peeche chhupta nahi.
                    // Peela _fame icon hata diya — user ke bheje hue icon se badla (room_ic_input_mic_off.webp).
                    // Admin se apni image (rmSeatMicOff) lagi ho to wohi.
                    val seatOffImg = AppConfigStore.element("rmSeatMicOff").image
                    // Overlay thoda transparent (SEAT_MUTED_OVERLAY_ALPHA) taake mute hone par DP peeche se halki halki nazar aati rahe.
                    if (seatOffImg.isNotBlank()) {
                        RemoteArt(seatOffImg, Modifier.fillMaxSize().clip(CircleShape).alpha(SEAT_MUTED_OVERLAY_ALPHA), ContentScale.Fit)
                    } else Image(
                        painter = painterResource(R.drawable.room_ic_input_mic_off), contentDescription = "Mic off",
                        modifier = Modifier.fillMaxSize().clip(CircleShape).alpha(SEAT_MUTED_OVERLAY_ALPHA)
                    )
                }
            } else if (locked) {
                // Band (locked) seat: naya grey lock icon (user ke bheje hue icon se badla, room_ic_room_mic_lock_interview.webp) — peela seat_lock_yellow hata diya.
                // Admin se apni image (rmSeatLock) lagi ho to wohi (28dp), warna yeh naya grey lock poori seat par.
                val lockImg = AppConfigStore.element("rmSeatLock").image
                if (lockImg.isNotBlank()) RemoteArt(lockImg, Modifier.size(28.dp), ContentScale.Fit)
                else Image(
                    painter = painterResource(R.drawable.room_ic_room_mic_lock_interview), contentDescription = "Locked",
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit
                )
            } else if (AppConfigStore.element("rmSeatMic").image.isNotBlank()) {
                // Khuli seat: admin ki apni mic image
                RemoteArt(AppConfigStore.element("rmSeatMic").image, Modifier.fillMaxSize().clip(CircleShape), ContentScale.Fit)
            } else {
                // Khuli (unlock) seat: naya kala outline mic icon (peela _fame icon hata diya — user ke bheje hue icon se badla, room_ic_input_mic.webp)
                Image(
                    painter = painterResource(R.drawable.room_ic_input_mic), contentDescription = "Mic ${index + 1}",
                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                )
            }
        }
            // Magic Card: is seat wale par laga card (server party_state -> seat.magic -> MagicStore).
            // Ab DP ke BAAD draw hota hai = DP ke UPAR (saamne), jaise asli frame lagta hai. Card ki image ka
            // beech wala hissa transparent hai, is liye DP uske andar se nazar aati hai aur poora frame
            // (ring + Love / Brother wali sajawat) DP ke aage rehta hai. Bolne wali ripple sab se peeche hai.
            // Crown/VIP aur emoji card se bhi upar rehte hain. Card par click nahi lagta, DP ka click pehle jaisa chalta hai.
            if (magicCard.isNotBlank()) MagicCardOverlay(
                magicCard, photoSize = MIC_SEAT_SIZE, maxTotal = MAGIC_CARD_MAX,
                modifier = Modifier.offset(y = MAGIC_CARD_LIFT), size = magicCardSize
            )
            // Royal / VIP DP ke NEECHE chhote (VIP left, Royal saath); jo hai wahi dikhe.
            // Mic seat par Official logo NAHI dikhta (sirf crown/VIP, crown thoda right side par pehle jaisa).
            // Emoji GIF ke PEECHE rakha hai (emoji overlay se pehle draw hota hai), isliye emoji chalne par crown uske neeche rehta hai.
            // Mic par Royal crown: royalSize 22 -> 24dp (crown ab 26 ki jagah 28dp; VIP tag wahi 20dp)
            // Mic seat par sirf Royal crown (pehle jaisi jagah, offset 8dp). VIP tag mic par NAHI dikhta (beech mein aa jata tha).
            if (taken) DpBadgeRow(royal, "", 20.dp, royalSize = 24.dp, roomMode = true, modifier = Modifier.align(Alignment.BottomCenter).offset(y = 8.dp))
            // Mic emoji: seat ki DP ke bilkul upar GIF (2 baar), phir apne aap hat jati hai
            if (taken && emoji != null && System.nanoTime() - emoji.nonce < 20_000_000_000L) key(emoji.nonce) { // 20s se purana = stale, nahi chalta
                SeatEmojiOverlay(emoji) { if (PartyStore.emoji[index]?.nonce == emoji.nonce) PartyStore.emoji.remove(index) }
            }
            // Royal 3/4/5 mic par baitha: uska take-mic SVGA seat ke center par ek baar chalta hai (sab ko nazar aata hai)
            if (taken && takeMic != null && takeMic.royal in 3..5) key(takeMic.nonce) {
                LaunchedEffect(Unit) {
                    delay(3500) // safety: SVGA kisi wajah se khatam na ho to bhi hat jaye
                    if (PartyStore.takeMic[index]?.nonce == takeMic.nonce) PartyStore.takeMic.remove(index)
                }
                SvgaFx(
                    "takemic", takeMic.royal,
                    Modifier.requiredSize(TAKE_MIC_ANIM_SIZE), once = true
                ) { if (PartyStore.takeMic[index]?.nonce == takeMic.nonce) PartyStore.takeMic.remove(index) }
            }
            // Music chal raha ho to profile se music-notes upar uthte hue (clip ke bahar, taake poore nazar aayein)
            if (music && taken) MusicNotes(Modifier.align(Alignment.TopCenter))
        }
        Spacer(Modifier.height(5.dp))
        // Naam: hamesha beech mein aur poora nazar aaye. Pehle (1) naam ke shuru / aakhir mein khali jagah ya chhupe
        // (zero-width / direction badalne wale) akshar naam ko ek taraf dhakel dete the, (2) lamba naam 54dp mein kat kar
        // ek taraf chala jata tha, (3) crown naam ke upar aa jata tha. Ab: naam saaf (seatDisplayName), thodi zyada chaurai
        // (seat ki jagah nahi hilti — requiredWidth), beech mein, lamba ho to aakhir mein "...".
        // Royal "Shining Nickname" wala banda mic par: naam yahan bhi chamakta (chat jaisa) — pehle seat par saada safed tha
        if (taken && RoyalStore.levelHas(royal, "shining")) {
            SeatShiningName(seatDisplayName(name), royal, Modifier.requiredWidth(MIC_SEAT_W + 14.dp))
        } else Text(
            if (taken) seatDisplayName(name) else if (locked) "Locked" else "${index + 1}",
            color = if (mine) Color(0xFFFFD84A) else Color.White,
            fontSize = if (taken) 11.sp else if (locked) 12.sp else 15.sp, fontWeight = FontWeight.Black,
            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            style = androidx.compose.ui.text.TextStyle(
                textDirection = androidx.compose.ui.text.style.TextDirection.Ltr,
                shadow = androidx.compose.ui.graphics.Shadow(Color(0x99000000), Offset(0f, 1f), 3f)
            ),
            modifier = Modifier.requiredWidth(MIC_SEAT_W + 14.dp)
        )
    }
}

// Mic seat ka chamakta naam: sunehra (R5) / chandi-neela (R4 se kam) dhaat jaisa rang + guzarti safed chamak + halki roshni
@Composable
private fun SeatShiningName(text: String, royal: Int, modifier: Modifier) {
    val gold = royal >= 5
    val fill = if (gold) listOf(Color(0xFFFFFBE0), Color(0xFFFFDF6E), Color(0xFFF2A818)) else listOf(Color.White, Color(0xFFE2EBFF), Color(0xFF9FBAFF))
    val glow = if (gold) Color(0xFFFF9800) else Color(0xFF5C8DFF)
    val anim = rememberInfiniteTransition(label = "seatShine")
    val t by anim.animateFloat(-0.3f, 1.3f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "x")
    Text(
        text, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        style = androidx.compose.ui.text.TextStyle(
            fontSize = 11.sp, fontWeight = FontWeight.Black, brush = Brush.verticalGradient(fill),
            textDirection = androidx.compose.ui.text.style.TextDirection.Ltr,
            shadow = androidx.compose.ui.graphics.Shadow(glow, Offset(0f, 0f), 9f)
        ),
        modifier = modifier
            .graphicsLayer(compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                val x = size.width * t
                val band = size.height * 1.2f
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.9f), Color.Transparent),
                        start = Offset(x - band, 0f), end = Offset(x + band, size.height)
                    ),
                    blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop
                )
            }
    )
}

@Composable
private fun SideShortcut(key: String, navController: NavController, emoji: String, label: String, tag: String? = null, badge: Int = 0, iconRes: Int? = null, bareRes: Int? = null, svgaAsset: String? = null, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.cfgTap(key, navController, onTap = onClick)) {
        Box(contentAlignment = Alignment.Center) {
            val shortcutImg = AppConfigStore.element(key).image
            if (iconRes != null) {
                // Apna fixed logo (YouTube): safed gol-kone patti par, neeche koi likha hua label nahi
                Box(Modifier.width(58.dp).clip(RoundedCornerShape(10.dp)).background(Color.White).padding(horizontal = 5.dp, vertical = 6.dp)) {
                    Image(painterResource(iconRes), "YouTube", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                }
            } else if (svgaAsset != null) {
                // APK wali SVGA (Music) — panel ki purani image is jagah nahi lagti
                SvgaAssetBadge(svgaAsset, 42.dp)
            } else if (bareRes != null) {
                // APK wali image (Messages) — seedhi, bina patti ke; neeche label wahi rehta hai
                Image(painterResource(bareRes), label, Modifier.size(56.dp), contentScale = ContentScale.Fit)
            } else if (shortcutImg.isNotBlank()) RemoteArt(shortcutImg, Modifier.size(58.dp), ContentScale.Fit) else Text(emoji, fontSize = 32.sp)
            if (tag != null) {
                Text(
                    tag, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp).clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFFFF8A00)).padding(horizontal = 4.dp)
                )
            }
            // Naye (padhe nahi gaye) DM ka laal badge: 1 aaya to 1, 2 aaye to 2 (NavIconBox jaisa)
            if (badge > 0) {
                Box(
                    Modifier.align(Alignment.TopEnd).offset(x = 4.dp).zIndex(2f)
                        .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp).clip(CircleShape).background(Color(0xFFE53935))
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) { Text(if (badge > 99) "99+" else "$badge", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black) }
            }
        }
        if (iconRes == null) Text(AppConfigStore.element(key).label.ifBlank { label }, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// Raat ka aasman + neeche shehar (aap ki photo jaisa) — design baad mein badal sakti hain
@Composable
private fun NightSky() {
    val stars = remember {
        val r = Random(7)
        List(90) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) }
    }
    val buildings = remember {
        val r = Random(11)
        List(26) { Pair(r.nextFloat() * 0.9f + 0.05f, r.nextFloat() * 0.16f + 0.04f) }
    }
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        stars.forEach { (x, y, s) ->
            drawCircle(Color.White.copy(alpha = 0.25f + s * 0.6f), radius = 1.2f + s * 2f, center = Offset(x * w, y * h * 0.8f))
        }
        // shehar ki roshni
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, Color(0x663A2AA8), Color(0xAA7B3FD0)), startY = h * 0.55f, endY = h),
            topLeft = Offset(0f, h * 0.55f), size = Size(w, h * 0.45f)
        )
        buildings.forEach { (x, bh) ->
            val bw = w * 0.05f
            drawRect(Color(0xFF14123A), topLeft = Offset(x * w - bw / 2f, h * (1f - bh)), size = Size(bw, h * bh))
        }
        drawRect(Color(0xFF0C0B28), topLeft = Offset(0f, h * 0.965f), size = Size(w, h * 0.035f))
    }
}


// Music chalane wale ki profile (DP) se rang-birange music-notes upar uthte hain (mic ke upar koi badge / icon nahi).
// Music band ya pause hote hi (server ka seat.music = false) notes ruk jate hain.
@Composable
private fun MusicNotes(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "notes")
    val colors = listOf(Color(0xFFFF7AD9), Color(0xFF7AE7FF), Color(0xFFFFE27A), Color(0xFFB69CFF))
    Box(modifier.size(MIC_SEAT_SIZE)) {
        for (i in 0 until 4) {
            val prog by t.animateFloat(
                initialValue = 0f, targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(2200, delayMillis = i * 550, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "note$i"
            )
            val sway = when (i) { 0 -> -16f; 1 -> 4f; 2 -> 18f; else -> -4f }
            Canvas(
                Modifier.align(Alignment.TopCenter).size((15 + (i % 2) * 5).dp).graphicsLayer {
                    translationY = -prog * 40.dp.toPx() - 2.dp.toPx()
                    translationX = (sway + kotlin.math.sin(prog * 6.28f) * 6f) * density * (0.6f + prog * 0.6f)
                    alpha = (1f - prog).coerceIn(0f, 1f)
                    scaleX = 0.8f + prog * 0.5f
                    scaleY = 0.8f + prog * 0.5f
                    rotationZ = sway * prog
                }
            ) { drawMusicNote(colors[i]) }
        }
        // (Mic ke upar wala gol music badge hata diya — sirf DP se uthte music-notes)
    }
}

// Ek music note (gola sir + dandi + jhanda)
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMusicNote(color: Color) {
    val w = size.width
    val h = size.height
    val headR = w * 0.22f
    val hx = w * 0.36f
    val hy = h * 0.78f
    drawOval(color, topLeft = Offset(hx - headR * 1.25f, hy - headR * 0.9f), size = Size(headR * 2.5f, headR * 1.8f))
    val sx = hx + headR * 1.1f
    drawLine(color, Offset(sx, hy - headR * 0.2f), Offset(sx, h * 0.1f), strokeWidth = w * 0.11f, cap = StrokeCap.Round)
    val flag = androidx.compose.ui.graphics.Path().apply {
        moveTo(sx, h * 0.1f)
        cubicTo(sx + w * 0.38f, h * 0.2f, sx + w * 0.42f, h * 0.46f, sx + w * 0.2f, h * 0.56f)
        cubicTo(sx + w * 0.32f, h * 0.4f, sx + w * 0.16f, h * 0.3f, sx, h * 0.32f)
        close()
    }
    drawPath(flag, color)
}

// Do jude hue notes (♫): do sir, do dandiyan, upar mota beam
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMusicNotePair(color: Color) {
    val w = size.width
    val h = size.height
    val r = w * 0.17f
    val h1 = Offset(w * 0.26f, h * 0.8f)
    val h2 = Offset(w * 0.76f, h * 0.7f)
    drawOval(color, topLeft = Offset(h1.x - r * 1.25f, h1.y - r * 0.9f), size = Size(r * 2.5f, r * 1.8f))
    drawOval(color, topLeft = Offset(h2.x - r * 1.25f, h2.y - r * 0.9f), size = Size(r * 2.5f, r * 1.8f))
    val s1 = h1.x + r * 1.1f
    val s2 = h2.x + r * 1.1f
    val sw = w * 0.1f
    drawLine(color, Offset(s1, h1.y - r * 0.2f), Offset(s1, h * 0.22f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(s2, h2.y - r * 0.2f), Offset(s2, h * 0.12f), strokeWidth = sw, cap = StrokeCap.Round)
    val beam = androidx.compose.ui.graphics.Path().apply {
        moveTo(s1, h * 0.22f); lineTo(s2, h * 0.1f); lineTo(s2, h * 0.28f); lineTo(s1, h * 0.4f); close()
    }
    drawPath(beam, color)
}


// ---- Trophy: is room mein kis ne kitne diamonds gifts par kharch kiye (24 Hours / 7 Days) ----

// Game jaisa chhota number: 950, 1.2K, 21K, 200K, 1M, 2.5M, 1B (neeche ki taraf kata — kabhi zyada nahi dikhata)
private fun trophyShort(n: Long): String {
    val a = kotlin.math.abs(n.toDouble())
    fun f(v: Double, suf: String): String {
        val t = kotlin.math.floor(kotlin.math.abs(v) * 10.0) / 10.0
        val txt = if (t >= 100.0 || t == kotlin.math.floor(t)) t.toLong().toString() else String.format(java.util.Locale.US, "%.1f", t)
        return (if (n < 0) "-" else "") + txt + suf
    }
    return when {
        a >= 1e9 -> f(a / 1e9, "B")
        a >= 1e6 -> f(a / 1e6, "M")
        a >= 1e3 -> f(a / 1e3, "K")
        else -> n.toString()
    }
}

// Trophy list / total bhi ab chhote number mein (pehle 200,000 jaisa poora likha aata tha)
private fun trophyFull(n: Long): String = trophyShort(n)

@Composable
private fun TrophyDialog(onDismiss: () -> Unit) {
    var tab by remember { mutableStateOf(0) } // 0 = 24 Hours, 1 = 7 Days
    var rows24 by remember { mutableStateOf<List<ServerMessage.TrophyRow>?>(null) }
    var rows7 by remember { mutableStateOf<List<ServerMessage.TrophyRow>?>(null) }
    var total24 by remember { mutableStateOf(0L) }
    var total7 by remember { mutableStateOf(0L) }
    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        val l: (ServerMessage) -> Unit = { m ->
            if (m is ServerMessage.PartyTrophy) {
                main.post {
                    if (m.mode == "7d") { rows7 = m.rows; total7 = m.total } else { rows24 = m.rows; total24 = m.total }
                }
            }
        }
        BackendClient.addListener(l)
        BackendClient.partyTrophy("24h")
        BackendClient.partyTrophy("7d")
        onDispose { BackendClient.removeListener(l) }
    }
    val list = if (tab == 0) rows24 else rows7
    val total = if (tab == 0) total24 else total7
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.72f)
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF2B1B5A), Color(0xFF14103A))))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.voiceludo.app.R.drawable.yalla_room_trophy), null, Modifier.size(28.dp)) // game ki trophy
                Spacer(Modifier.width(8.dp))
                Text("Trophy", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.weight(1f))
                com.voiceludo.app.ui.voiceparty.GameCloseIcon(25.dp, Modifier.clickable { onDismiss() }.padding(6.dp))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("24 Hours", "7 Days").forEachIndexed { i, label ->
                    val sel = tab == i
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                            .background(if (sel) Color(0xFFFFB300) else Color(0x33FFFFFF))
                            .clickable { tab = i }.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (sel) Color(0xFF2A1A00) else Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Diamonds used on gifts in this room: " + trophyFull(total), color = Color(0xFF9FE8FF), fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            if (list == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Loading...", color = Color(0xFFB8B8D8), fontSize = 14.sp) }
            } else if (list.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No record yet", color = Color(0xFFB8B8D8), fontSize = 14.sp) }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(list.size) { i ->
                        val r = list[i]
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                (i + 1).toString(),
                                color = if (i < 3) Color(0xFFFFD54F) else Color(0xFFB8B8D8),
                                fontWeight = FontWeight.Black, fontSize = 16.sp, modifier = Modifier.width(30.dp)
                            )
                            AvatarImage(r.avatar, 42.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (r.name.isBlank()) "Player" else r.name,
                                    color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                GameIdLabel(r.gameId, 12.sp, Color(0xFFB8B8D8), FontWeight.Normal, prefix = "ID: ")
                            }
                            IconText("\uD83D\uDC8E " + trophyFull(r.amount), color = Color(0xFF3FD3FF), fontWeight = FontWeight.Black, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
    }
}


// ---- Fun Center (room games) ----
// Games: Gift Scoring, PK Battle, Lucky Draw, Clock (timer), YouTube. Baaki sab icons hata diye.
@Composable
private fun FunCenterDialog(canControl: Boolean, onPkBattle: () -> Unit, onGiftScoring: () -> Unit, onYouTube: () -> Unit, onActivity: () -> Unit = {}, onDismiss: () -> Unit) {
    var page by remember { mutableStateOf(0) } // 0 = games grid, 1 = Lucky Draw, 4 = Gift Scoring, 5 = Clock (PK Battle ab alag "Battle in Room" screen)
    var clockMode by remember { mutableStateOf(0) } // 0 = Stopwatch/Timer chunav, 1 = Stopwatch, 2 = Timer
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.72f)
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF2B1B5A), Color(0xFF14103A))))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (page != 0) {
                    Text("\u2039", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black,
                        modifier = Modifier.clickable { if (page == 5 && clockMode != 0) clockMode = 0 else page = 0 }.padding(end = 8.dp))
                }
                Text(
                    when (page) {
                        1 -> "Lucky Draw"
                        5 -> when (clockMode) { 1 -> "Stopwatch"; 2 -> "Timer"; else -> "Clock" }
                        else -> "Fun Center"
                    },
                    color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black
                )
                Spacer(Modifier.weight(1f))
                com.voiceludo.app.ui.voiceparty.GameCloseIcon(25.dp, Modifier.clickable { onDismiss() }.padding(6.dp))
            }
            Spacer(Modifier.height(12.dp))
            when (page) {
                0 -> {
                    val games = listOf(
                        Triple(R.drawable.yalla_game_gift_scoring, "Gift Scoring", 4),
                        Triple(R.drawable.yalla_game_pk, "PK Battle", 3),
                        Triple(R.drawable.yalla_game_lucky_draw, "Lucky Draw", 1),
                        Triple(R.drawable.yalla_game_clock, "Clock", 5),
                        Triple(R.drawable.yt_logo, "YouTube", 6),
                        Triple(0, "Activity", 7)   // Room Activity (RoomActivity.kt) — icon khud banta hai
                    )
                    // 6 tiles: 3-3 ki do lines (ek line mein 6 bahut chhote lagte)
                    games.chunked(3).forEach { rowGames ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowGames.forEach { (icon, name, target) ->
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                    .background(Color(0x22FFFFFF))
                                    .clickable { SoundManager.playClick(); if (target == 3) { onPkBattle() } else if (target == 4) { onGiftScoring() } else if (target == 6) { onYouTube() } else if (target == 7) { onActivity() } else { if (target == 5) clockMode = when (PartyStore.clock?.mode) { "stopwatch" -> 1; "timer" -> 2; else -> 0 }; page = target } }
                                    .padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (target == 7) {
                                    ActivityTileIcon(Modifier.size(52.dp))
                                } else if (target == 6) {
                                    // YouTube ka logo chauda hai: safed gol-kone tile par
                                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(Color.White).padding(5.dp), contentAlignment = Alignment.Center) {
                                        Image(painterResource(icon), name, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                                    }
                                } else Image(painterResource(icon), name, Modifier.size(52.dp), contentScale = ContentScale.Fit)
                                Spacer(Modifier.height(4.dp))
                                Text(name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        repeat(3 - rowGames.size) { Spacer(Modifier.weight(1f)) }
                    }
                    }
                }
                1 -> LuckyDrawGame(canControl) { onDismiss() }
                5 -> ClockTimerGame(canControl, clockMode) { clockMode = it }
            }
        }
    }
}

// ---- Room Clock (server-synced) ----
// Owner/admin Stopwatch ya Timer chalate hain; server room ke SAB ko bhejta hai, sab ke phone par upar patti mein dikhta hai.
// Baaki log Clock kholen to sirf dekh sakte hain (chala nahi sakte).

// Clock ki abhi ki ginti (sec): stopwatch aage badhta hai, timer peeche aata hai.
@Composable
private fun clockSeconds(c: PartyClockState): Int {
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(c) { while (c.running) { delay(250); tick += 1 } }
    @Suppress("UNUSED_VARIABLE") val t = tick // har 250ms par dobara hisaab
    val el = if (c.running) ((android.os.SystemClock.elapsedRealtime() - c.atMs) / 1000L).toInt() else 0
    return if (c.mode == "timer") maxOf(0, c.value - el) else minOf(359999, c.value + el)
}

private fun clockText(sec: Int): String =
    if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, (sec % 3600) / 60, sec % 60)
    else "%02d:%02d".format(sec / 60, sec % 60)

// Room ke upar sab ko dikhne wali chhoti patti
private var clockBannerOffsetY by mutableStateOf(0f) // patti ki apni jagah (px), kheenchne par yaad rehti hai
private var clockBannerOffsetX by mutableStateOf(0f) // beech se left (-) / right (+) ka farq (px)

// Time up par patti ki dhadkan (0..1)
@Composable
private fun clockPulse(on: Boolean): Float {
    if (!on) return 0f
    val tr = androidx.compose.animation.core.rememberInfiniteTransition(label = "clockPulse")
    val v by tr.animateFloat(
        0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(600), androidx.compose.animation.core.RepeatMode.Reverse),
        label = "p"
    )
    return v
}

@Composable
private fun RoomClockBanner(c: PartyClockState, modifier: Modifier = Modifier) {
    val sec = clockSeconds(c)
    val done = c.mode == "timer" && sec <= 0
    val canControl = PartyStore.state?.let { it.isOwner || it.isAdmin } == true
    // Patti ko ungli se upar-neeche AUR left-right kheench sakte hain (sirf apne phone par; room ke baaki logon ki patti nahi hilti)
    val dens = androidx.compose.ui.platform.LocalDensity.current
    val maxY = with(dens) { (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp - 160).dp.toPx() }
    val screenW = with(dens) { androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.toPx() }
    var bannerW by remember { mutableStateOf(0) }
    val maxX = ((screenW - bannerW) / 2f).coerceAtLeast(0f) // patti beech mein hai: dono taraf itna jaa sakti hai
    // BUG FIX: pehle pointerInput(maxX, maxY) tha — har second waqt ka text chhota/bara hone se maxX badalta, kheenchna
    // beech mein hi toot jata aur patti beech mein atki rehti. Ab gesture ek hi dafa lagta hai, had taaza value se.
    val maxXNow = androidx.compose.runtime.rememberUpdatedState(maxX)
    val maxYNow = androidx.compose.runtime.rememberUpdatedState(maxY)
    Row(
        modifier
            .offset { androidx.compose.ui.unit.IntOffset(clockBannerOffsetX.coerceIn(-maxX, maxX).toInt(), clockBannerOffsetY.coerceIn(0f, maxY).toInt()) }
            .onSizeChanged { bannerW = it.width }
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    clockBannerOffsetX = (clockBannerOffsetX + drag.x).coerceIn(-maxXNow.value, maxXNow.value)
                    clockBannerOffsetY = (clockBannerOffsetY + drag.y).coerceIn(0f, maxYNow.value)
                }
            }
            // Waqt khatam: patti laal (dhadakti) aur wahin khadi rehti hai. Owner/admin patti par kahin bhi tap kare =
            // jitna waqt set kiya tha (jaise 30 sec) wahin se dobara shuru. Jab tak tap na ho, ruki rehti hai.
            .pointerInput(done, canControl, c.total) {
                if (done && canControl) detectTapGestures { SoundManager.playClick(); BackendClient.partyClockSet("timer", c.total, c.total, true) }
            }
            .clip(RoundedCornerShape(20.dp))
            .background(if (done) Color(0xFFD32F2F).copy(alpha = 0.55f + 0.4f * clockPulse(done)) else Color(0xB3000000))
            .padding(start = 12.dp, end = if (done && canControl) 6.dp else 12.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(painterResource(if (c.mode == "timer") R.drawable.clock_timer else R.drawable.clock_stopwatch), null, Modifier.size(22.dp), contentScale = ContentScale.Fit)
        Spacer(Modifier.width(6.dp))
        Text(
            if (done) (if (canControl) "Time up! Tap to restart" else "Time up!") else clockText(sec),
            color = if (done) Color.White else if (c.mode == "timer" && sec <= 10) Color(0xFFFF5252) else Color(0xFFFFD93B),
            fontSize = if (done && canControl) 14.sp else 16.sp, fontWeight = FontWeight.Black
        )
        // Waqt khatam: patti wahin rehti hai. Owner/admin ▶ dabaye to jitna waqt set kiya tha wahin se phir shuru; ✕ = band.
        if (done && canControl) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(Color(0xFF2EC4A0))
                    .clickable { SoundManager.playClick(); BackendClient.partyClockSet("timer", c.total, c.total, true) },
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.foundation.Canvas(Modifier.size(13.dp)) {
                    val w = size.width
                    drawPath(androidx.compose.ui.graphics.Path().apply {
                        moveTo(w * 0.18f, 0f); lineTo(w, w / 2f); lineTo(w * 0.18f, w); close()
                    }, Color.White)
                }
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(Color(0x33FFFFFF))
                    .clickable { SoundManager.playClick(); BackendClient.partyClockClose() },
                contentAlignment = Alignment.Center
            ) { Text("\u2715", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black) }
        }
    }
}

@Composable
private fun ClockButton(label: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(24.dp)).background(color)
            .clickable { SoundManager.playClick(); onClick() }
            .padding(horizontal = 24.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black) }
}

@Composable
private fun ClockField(value: String, label: String, max: Int, onChange: (String) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BasicTextField(
            value = value,
            onValueChange = { v ->
                val d = v.filter { it.isDigit() }.take(3)
                onChange(if (d.isNotEmpty() && d.toInt() > max) max.toString() else d)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            textStyle = androidx.compose.ui.text.TextStyle(
                color = Color(0xFFFFD93B), fontSize = 40.sp, fontWeight = FontWeight.Black,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            ),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(Color(0xFFFFD93B)),
            modifier = Modifier.width(96.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x22FFFFFF)).padding(vertical = 10.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color(0xFFB8B8D8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

// Clock page: owner/admin ko pehle do option (Stopwatch / Timer); baaki sab ko sirf chalta hua clock (dekhne ke liye).
@Composable
private fun ClockTimerGame(canControl: Boolean, mode: Int, onMode: (Int) -> Unit) {
    if (!canControl) {
        val c = PartyStore.clock
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(top = 24.dp)) {
            if (c == null) {
                Text("Abhi koi clock nahi chal raha", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            } else {
                Text(if (c.mode == "timer") "Timer" else "Stopwatch", color = Color(0xFFD6E6F2), fontSize = 16.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(8.dp))
                val sec = clockSeconds(c)
                Text(clockText(sec), color = Color(0xFFFFD93B), fontSize = 54.sp, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.height(16.dp))
            Text("Clock sirf room owner aur admin chala sakte hain", color = Color(0xFFB8B8D8), fontSize = 12.sp)
        }
        return
    }
    when (mode) {
        1 -> StopwatchView()
        2 -> CountdownTimerView()
        else -> Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf(Triple(R.drawable.clock_stopwatch, "Stopwatch", 1), Triple(R.drawable.clock_timer, "Timer", 2)).forEach { (icon, name, m) ->
                Column(
                    Modifier.clip(RoundedCornerShape(16.dp)).clickable { SoundManager.playClick(); onMode(m) }.padding(horizontal = 22.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(painterResource(icon), name, Modifier.size(84.dp), contentScale = ContentScale.Fit)
                    Spacer(Modifier.height(8.dp))
                    Text(name, color = Color(0xFFD6E6F2), fontSize = 16.sp, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

// Stopwatch (owner/admin): 00:00 se aage badhta hai. Start/Pause/Reset server ko jate hain -> room ke sab ko dikhta hai.
@Composable
private fun StopwatchView() {
    val c = PartyStore.clock?.takeIf { it.mode == "stopwatch" }
    val sec = if (c != null) clockSeconds(c) else 0
    val running = c?.running == true
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(20.dp))
        Text(clockText(sec), color = Color(0xFFFFD93B), fontSize = 54.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ClockButton(if (running) "Pause" else "Start", if (running) Color(0xFFE53935) else Color(0xFF2EC4A0)) {
                BackendClient.partyClockSet("stopwatch", sec, 0, !running)
            }
            ClockButton("Reset", Color(0x33FFFFFF)) { BackendClient.partyClockSet("stopwatch", 0, 0, false) }
        }
        if (c != null) {
            Spacer(Modifier.height(14.dp))
            Text("Close (sab ke screen se hatao)", color = Color(0xFFB8B8D8), fontSize = 12.sp,
                modifier = Modifier.clickable { SoundManager.playClick(); BackendClient.partyClockClose() }.padding(8.dp))
        }
    }
}

// Timer (owner/admin): minutes + seconds khud likho (jaise 40 min ya 2 min), Start dabao -> wahan se 0 ki taraf peeche aata hai.
// Server room ke sab ko bhejta hai, sab ke upar patti mein timer chalta dikhta hai.
@Composable
private fun CountdownTimerView() {
    var minText by remember { mutableStateOf("2") }
    var secText by remember { mutableStateOf("0") }
    val context = LocalContext.current
    val c = PartyStore.clock?.takeIf { it.mode == "timer" }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(8.dp))
        if (c == null) {
            // Time chunne wali screen
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ClockField(minText, "Minutes", 999) { minText = it }
                Text(":", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(bottom = 18.dp))
                ClockField(secText, "Seconds", 59) { secText = it }
            }
            Spacer(Modifier.height(12.dp))
            // Jaldi chunav: seconds (10s, 20s, 30s ...) aur minutes (5m, 10m ...). Koi bhi aur waqt upar khud likho (jaise 0 : 34).
            val pick: (Int) -> Unit = { total -> minText = (total / 60).toString(); secText = (total % 60).toString() }
            val curTotal = (minText.toIntOrNull() ?: 0) * 60 + (secText.toIntOrNull() ?: 0)
            @Composable fun chip(label: String, total: Int) {
                val sel = curTotal == total
                Box(
                    Modifier.clip(RoundedCornerShape(20.dp)).background(if (sel) Color(0xFFFFB300) else Color(0x22FFFFFF))
                        .clickable { SoundManager.playClick(); pick(total) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) { Text(label, color = if (sel) Color(0xFF2A1A00) else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(10, 20, 30, 45, 60).forEach { chip("${it}s", it) }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(5, 10, 15, 20, 30).forEach { chip("${it}m", it * 60) }
            }
            Spacer(Modifier.height(6.dp))
            Text("Ya upar khud likho: jaise 0 : 34 = 34 seconds", color = Color(0xFFB8B8D8), fontSize = 12.sp)
            Spacer(Modifier.height(20.dp))
            ClockButton("Start", Color(0xFF2EC4A0)) {
                val t = (minText.toIntOrNull() ?: 0) * 60 + (secText.toIntOrNull() ?: 0)
                if (t <= 0) toast(context, "Pehle time chuno") else BackendClient.partyClockSet("timer", t, t, true)
            }
        } else {
            // Countdown screen — peeche aata hua time (sab ko yahi dikhta hai)
            val sec = clockSeconds(c)
            val running = c.running && sec > 0
            Spacer(Modifier.height(12.dp))
            Text(
                if (sec <= 0) "Time up!" else clockText(sec),
                color = if (sec in 0..10) Color(0xFFFF5252) else Color(0xFFFFD93B),
                fontSize = 54.sp, fontWeight = FontWeight.Black
            )
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ClockButton(if (running) "Pause" else if (sec <= 0) "Restart" else "Resume", if (running) Color(0xFFE53935) else Color(0xFF2EC4A0)) {
                    if (running) BackendClient.partyClockSet("timer", sec, c.total, false)
                    else BackendClient.partyClockSet("timer", if (sec <= 0) c.total else sec, c.total, true)
                }
                ClockButton("Reset", Color(0x33FFFFFF)) { BackendClient.partyClockClose() }
            }
        }
    }
}

// Lucky Draw (client): server draw ka result dikhata hai. Range/number chunne aur Start ka kaam owner/admin ka hai.
// Sirf setup ke liye counts: kitne users us range mein hain (asli chunav server karta hai).
private fun luckyModeCount(mode: String): Int {
    val s = PartyStore.state ?: return 0
    return when (mode) {
        "mic" -> s.seats.count { it.taken }
        "members" -> s.users.count { !it.banned && it.role != "guest" }
        else -> s.users.count { !it.banned }
    }
}

data class PartyLuckyState(
    val mode: String, val participants: Int, val count: Int, val by: String,
    val cands: List<ServerMessage.LuckyCand>, val rounds: List<ServerMessage.LuckyRound>, val startedMs: Long
)

@Composable
private fun LuckyOption(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color(0xFFFFC107) else Color(0x22FFFFFF))
            .border(1.dp, if (selected) Color(0xFFFFC107) else Color(0x55FFFFFF), RoundedCornerShape(12.dp))
            .clickable { SoundManager.playClick(); onClick() }
            .padding(vertical = 12.dp, horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) Color.Black else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// Fun Center > Lucky Draw: owner/admin range + number chunte hain, Start par server draw shuru karta hai.
// Start ke baad popup band ho jata hai aur result room mein mic ke neeche dikhta hai.
@Composable
private fun LuckyDrawGame(canControl: Boolean, onStarted: () -> Unit) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf<String?>(null) }
    var count by remember { mutableStateOf(1) }
    if (!canControl) {
        Text(
            "Lucky Draw sirf room ke owner ya admin chala sakte hain. Jab bhi chalega, result room mein mic ke neeche dikhega.",
            color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
        )
        return
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Range of Lucky Users", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        listOf("mic" to "Users on mic", "members" to "Members in room", "all" to "All users in room").forEach { (k, label) ->
            LuckyOption("$label (${luckyModeCount(k)})", selected = mode == k, modifier = Modifier.fillMaxWidth()) { mode = k }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text("Number of Lucky Users", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            (1..3).forEach { n ->
                LuckyOption("$n", selected = count == n, modifier = Modifier.weight(1f)) { count = n }
            }
        }
        Spacer(Modifier.height(20.dp))
        val m = mode
        val canStart = m != null
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(if (canStart) Color(0xFFFFC107) else Color(0x33FFFFFF))
                .clickable {
                    if (m == null) return@clickable
                    if (luckyModeCount(m) == 0) { toast(context, "Is range mein koi user nahi hai"); return@clickable }
                    SoundManager.playClick()
                    BackendClient.partyLuckyStart(m, count)
                    onStarted()
                }
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Start", color = if (canStart) Color.Black else Color(0x99FFFFFF), fontSize = 16.sp, fontWeight = FontWeight.Black)
        }
    }
}

// Room mein mic ke neeche ka Lucky Draw panel. Sab users ki DP ghoomti hai, dheere hoti hai, jis par ruke wahi winner.
// Late join par spin skip karke seedha result dikhta hai. Result ke 30 sec baad panel apne aap chhup jata hai.
@Composable
private fun LuckyInlinePanel(st: PartyLuckyState, canClose: Boolean) {
    val cands = remember(st) { st.cands.associateBy { it.gid } }
    var winnersDone by remember(st) { mutableStateOf(0) }
    var spot by remember(st) { mutableStateOf<Long?>(null) }
    var hidden by remember(st) { mutableStateOf(false) }

    LaunchedEffect(st) {
        val late = android.os.SystemClock.elapsedRealtime() - st.startedMs > 1500L
        if (late) {
            winnersDone = st.rounds.size
        } else {
            for (rd in st.rounds) {
                val seq = rd.seq
                for ((i, gid) in seq.withIndex()) {
                    spot = gid
                    val p = i.toFloat() / seq.size
                    delay((70 + p * p * 420).toLong())
                }
                delay(1000L) // winner par thodi der rukna
                winnersDone += 1
            }
        }
        spot = null
        delay(30_000L)
        hidden = true
    }

    if (hidden) return
    val finished = winnersDone >= st.rounds.size
    val remaining = st.rounds.getOrNull(winnersDone)?.seq?.distinct() ?: emptyList()
    val modeLabel = when (st.mode) { "mic" -> "Users on mic"; "members" -> "Members in room"; else -> "All users in room" }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xE614103A))
            .border(1.dp, Color(0x66FFC107), RoundedCornerShape(14.dp))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                "Lucky Draw · $modeLabel · Participants: ${st.participants}",
                color = Color(0xFFE0D6FF), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            com.voiceludo.app.ui.voiceparty.GameCloseIcon(20.dp, Modifier.clickable { if (canClose) BackendClient.partyLuckyClose() else hidden = true }.padding(start = 6.dp))
        }
        Spacer(Modifier.height(8.dp))
        if (!finished) {
            val cur = spot?.let { cands[it] }
            Box(Modifier.size(70.dp).clip(CircleShape).border(3.dp, Color(0xFFFFC107), CircleShape), contentAlignment = Alignment.Center) {
                if (cur != null) AvatarImage(cur.avatar, 62.dp)
            }
            Spacer(Modifier.height(4.dp))
            Text(cur?.name ?: "", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            remaining.mapNotNull { cands[it] }.chunked(8).forEach { chunk ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    chunk.forEach { c ->
                        val hi = spot == c.gid
                        Box(
                            Modifier.size(34.dp).graphicsLayer { alpha = if (hi) 1f else 0.45f }
                                .clip(CircleShape)
                                .border(2.dp, if (hi) Color(0xFFFFC107) else Color.Transparent, CircleShape),
                            contentAlignment = Alignment.Center
                        ) { AvatarImage(c.avatar, 30.dp) }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
        val wins = st.rounds.take(winnersDone).mapNotNull { cands[it.winner] }
        if (wins.isNotEmpty()) {
            if (!finished) Spacer(Modifier.height(6.dp))
            Text(if (finished) "Lucky users: ${wins.size}" else "Winner: ", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
                wins.forEach { w ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(70.dp)) {
                        Box(Modifier.size(46.dp).clip(CircleShape).border(2.dp, Color(0xFFFFC107), CircleShape), contentAlignment = Alignment.Center) {
                            AvatarImage(w.avatar, 42.dp)
                        }
                        Text(w.name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

// Bubble ki dragi hui jagah (default jagah se kitna hata)
private object KeptBubblePos {
    var dx by mutableStateOf(0f)
    var dy by mutableStateOf(0f)
}

// Room "Keep" kiya ho to baaki screens par chhota bubble: tap = wapas room, X = room chhodo
@Composable
fun KeptRoomBubble(navController: NavController, modifier: Modifier = Modifier) {
    val st = PartyStore.state
    val route = navController.currentBackStackEntryAsState().value?.destination?.route ?: ""
    LaunchedEffect(st == null) { if (st == null) PartyStore.kept = false }
    // Room Keep karke game (2 player / matching / game) mein jate hi room kept nahi rehta: user room se apne aap left ho jata hai.
    // (Voice engine band nahi karte — game apni awaz khud chalata hai.)
    val enteringGame = route.startsWith("ludo_matching") || route.startsWith("ludo_game") || route.startsWith("team_matching")
    LaunchedEffect(enteringGame, PartyStore.kept) {
        if (enteringGame && PartyStore.kept) {
            PartyStore.kept = false
            if (BackendClient.inParty) BackendClient.partyLeave()
            PartyStore.reset()
        }
    }
    val hide = route == "vp_party_room" || route.startsWith("ludo_") || route == "vp_splash" ||
        route == "vp_main" || route.contains("login") || route.contains("signup") || route.contains("password")
    if (!PartyStore.kept || st == null || hide) return
    // Bubble ko ungli se kahin bhi le ja sakte ho (jagah yaad rehti hai); tap = wapas room
    val dens = androidx.compose.ui.platform.LocalDensity.current
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    var bubbleSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val screenW = with(dens) { cfg.screenWidthDp.dp.toPx() }
    val screenH = with(dens) { cfg.screenHeightDp.dp.toPx() }
    val padEnd = with(dens) { 10.dp.toPx() }
    val padBottom = with(dens) { 110.dp.toPx() }
    Row(
        modifier
            .offset { androidx.compose.ui.unit.IntOffset(KeptBubblePos.dx.toInt(), KeptBubblePos.dy.toInt()) }
            .onSizeChanged { bubbleSize = it }
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    KeptBubblePos.dx = (KeptBubblePos.dx + drag.x).coerceIn(-(screenW - bubbleSize.width - padEnd), padEnd)
                    KeptBubblePos.dy = (KeptBubblePos.dy + drag.y).coerceIn(-(screenH - padBottom - bubbleSize.height), padBottom)
                }
            }
            .clip(RoundedCornerShape(26.dp)).background(Color(0xEE102A3A))
            .clickable { navController.safeNavigate("vp_party_room") { launchSingleTop = true } }
            .padding(start = 6.dp, top = 6.dp, bottom = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Official owner ka room: Keep wale bubble ki DP par bhi OFFICIAL tag (room se bahar nikal kar bhi dikhe)
        Box(Modifier.size(36.dp)) {
            RoomDpImage(st.roomAvatar.ifBlank { st.ownerAvatar }, 36.dp, 9.dp)
            if (st.ownerOfficial) {
                Image(
                    painter = painterResource(R.drawable.official_ribbon),
                    contentDescription = "Official",
                    modifier = Modifier.align(Alignment.TopStart).size(22.dp).offset(x = (-4).dp, y = (-4).dp),
                    contentScale = ContentScale.Fit
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            st.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 90.dp)
        )
        Spacer(Modifier.width(8.dp))
        com.voiceludo.app.ui.voiceparty.GameCloseIcon(20.dp, Modifier.clickable {
                PartyStore.kept = false
                VoiceEngine.stop()
                if (BackendClient.inParty) BackendClient.partyLeave()
                PartyStore.reset()
            }.padding(4.dp))
    }
}

// Chat list ko sach-much aakhri item ke neeche tak le jao (header items ya bahut lambe aakhri message ke bawajood). Room + DM dono.
internal suspend fun androidx.compose.foundation.lazy.LazyListState.scrollToChatBottom() {
    val last = layoutInfo.totalItemsCount - 1
    if (last < 0) return
    scrollToItem(last)
    scrollBy(100_000f) // aakhri item viewport se bada ho to uska neeche wala hissa bhi dikhe
}

// Room chat ki ek line ka text (naam: message). Normal aur VIP/Royal dono lines mein yahi use hota hai.
@Composable
private fun PartyChatLineText(
    line: PartyChatLine,
    users: List<ServerMessage.PartyUser>,
    onMentionTap: (ServerMessage.PartyUser) -> Unit,
    modifier: Modifier = Modifier,
    multi: Boolean = false,
    onMultiLine: (Boolean) -> Unit = {},
    onReply: (PartyChatLine) -> Unit = {}
) {
    // multi = message ek se zyada line ka hai -> patti poori chaudai leti hai (lambi patti), text uske andar barabar wrap hota hai
    ChatBodyText(
        line, users, onMentionTap,
        (if (multi) modifier.fillMaxWidth() else modifier)
            .clip(RoundedCornerShape(12.dp)).background(Color(0x66000000)) // har message ki apni patti; lamba ho to poori chaudai ki lambi patti
            .padding(horizontal = 10.dp, vertical = 6.dp),
        onMultiLine = onMultiLine, onReply = onReply
    )
}

// Keyboard band (back / dialog) hone ke baad bhi chat box ka focus bacha rehta tha. Focus bacha ho to
// window ka focus wapas aate hi (message par tap -> menu dialog band hone par, gift / emoji sheet band hone par waghera)
// keyboard apne aap dobara khul jata hai. Isliye keyboard band hote hi focus hata do.
@Composable
private fun ChatKeyboardGuard(imeUp: Boolean) {
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    var wasUp by remember { mutableStateOf(false) }
    LaunchedEffect(imeUp) {
        if (wasUp && !imeUp) focusManager.clearFocus()
        wasUp = imeUp
    }
}

// Message menu (Reply / Copy / Report) ki ek line
@Composable
private fun MsgMenuRow(label: String, color: Color, onClick: () -> Unit) {
    Text(
        label, color = color, fontSize = 17.sp, fontWeight = FontWeight.Black,
        modifier = Modifier.fillMaxWidth().clickable { SoundManager.playClick(); onClick() }.padding(horizontal = 18.dp, vertical = 13.dp)
    )
}

// Chat ka asal text:
//   - message par long-press  -> message copy (clipboard)
//   - "@naam" (room ke kisi user ka naam) peela dikhta hai; us par tap -> us user ka card/profile khulta hai
//     (wahi card jo room mein DP par tap karne se khulta hai)
@Composable
private fun ChatBodyText(
    line: PartyChatLine,
    users: List<ServerMessage.PartyUser>,
    onMentionTap: (ServerMessage.PartyUser) -> Unit,
    modifier: Modifier = Modifier,
    onMultiLine: (Boolean) -> Unit = {},
    onReply: (PartyChatLine) -> Unit = {},
    showName: Boolean = true,                                   // false = naam alag upar dikhaya ja chuka hai, yahan sirf message
    fontSize: androidx.compose.ui.unit.TextUnit = 13.sp,
    fontWeight: FontWeight? = null
) {
    val context = LocalContext.current
    val myGid = BackendClient.gameId
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val prefix = if (showName) line.name + ": " else ""
    // GIF sticker message: naam + tasveer. (Faces ab text ke andar inline aati hain, neeche — gift jaisi alag tasveer nahi.)
    val stk = DmSticker.parse(line.text)?.takeIf { it.kind == "gif" }
    if (stk != null) {
        Row(
            modifier.clickable(enabled = !line.mine) { onReply(line) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                prefix, color = if (line.mine) Color(0xFFFFD84A) else Color(0xFF8FD8FF), fontSize = 13.sp, fontWeight = FontWeight.Black,
                style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), androidx.compose.ui.geometry.Offset(1f, 1f), 4f))
            )
            coil.compose.AsyncImage(
                model = stk.url, contentDescription = "Sticker", contentScale = ContentScale.Fit,
                modifier = Modifier.size(if (stk.kind == "gif") 84.dp else 52.dp)
            )
        }
        return
    }
    val mentions = remember(line.text, users) {
        val found = ArrayList<Triple<Int, Int, ServerMessage.PartyUser>>()
        // lamba naam pehle, taa-ke "@Ali Khan" aur "@Ali" mein sahi wala mile
        users.filter { it.name.isNotBlank() }.sortedByDescending { it.name.length }.forEach { u ->
            // Emoji wale naam (💗GUDIYA💗): keyboard kabhi "\uFE0F" (emoji ka chhupa nishan) jod / hata deta hai — is liye
            // har harf ke baad wo nishan optional maan kar dhoondte hain (pehle aise naam pakde nahi jate the, saada safed rehte)
            val pat = buildString {
                append(java.util.regex.Pattern.quote("@"))
                u.name.codePoints().forEach { cp ->
                    if (cp != 0xFE0F) { append(java.util.regex.Pattern.quote(String(Character.toChars(cp)))); append("\uFE0F?") }
                }
            }
            val rx = try { Regex(pat) } catch (_: Throwable) { null }
            rx?.findAll(line.text)?.forEach { m ->
                val i = m.range.first
                val end = m.range.last + 1
                if (found.none { it.first < end && i < it.second }) found.add(Triple(i, end, u))
            }
        }
        found.sortedBy { it.first }
    }
    val mentionsMe = !line.mine && myGid != 0L && mentions.any { it.third.gameId == myGid }
    // annotated = naam + message (faces inline PNG); mentionSpans = har @naam ki jagah DIKHNE wale text mein (tap ke liye)
    // Sirf faces wala message: faces bari (28sp); text ke beech: text se thodi bari
    val faceSize = if (onlyFaces(line.text)) 28.sp else (fontSize.value * 1.5f).sp
    // Line ki unchai face se kam na ho (warna PNG upar-neeche ki line par chadh jati)
    val chatLineHeight = if (onlyFaces(line.text)) 32.sp else if (hasFaces(line.text)) 22.sp else 19.sp
    val built = remember(line.text, line.name, line.mine, mentions, myGid, faceSize) {
        val inline = HashMap<String, androidx.compose.foundation.text.InlineTextContent>()
        val spans = ArrayList<Triple<Int, Int, ServerMessage.PartyUser>>()
        val ann = androidx.compose.ui.text.buildAnnotatedString {
            pushStyle(androidx.compose.ui.text.SpanStyle(color = if (line.mine) Color(0xFFFFD84A) else Color(0xFF8FD8FF), fontWeight = FontWeight.Black))
            append(prefix)
            pop()
            var cur = 0
            for ((a, b, u) in mentions) {
                appendWithFaces(line.text.substring(cur, a), inline, faceSize)
                // Jise mention kiya gaya uske phone par uska naam peeli patti (background) mein alag dikhta hai
                val me = myGid != 0L && mentions.firstOrNull { it.first == a }?.third?.gameId == myGid
                // Royal "Shining Nickname" wale ka @naam message ke andar bhi WAISA hi chamakta (sunehra + narangi roshni),
                // jaisa upar uska naam likha hota hai
                val mu = mentions.firstOrNull { it.first == a }?.third
                val shiningMention = mu != null && RoyalStore.levelHas(mu.royal, "shining")
                pushStyle(
                    if (me) androidx.compose.ui.text.SpanStyle(color = Color(0xFF3A2A00), background = Color(0xFFFFD84A), fontWeight = FontWeight.Black)
                    else if (shiningMention) androidx.compose.ui.text.SpanStyle(
                        color = Color(0xFFFFE066), fontWeight = FontWeight.Black,
                        shadow = androidx.compose.ui.graphics.Shadow(Color(0xFFFF9800), androidx.compose.ui.geometry.Offset(0f, 0f), 10f)
                    )
                    else androidx.compose.ui.text.SpanStyle(color = Color(0xFFFFD84A), fontWeight = FontWeight.Black)
                )
                val spanStart = length
                append(line.text.substring(a, b))
                spans.add(Triple(spanStart, length, u))
                pop()
                cur = b
            }
            appendWithFaces(line.text.substring(cur), inline, faceSize)
        }
        Triple(ann, inline, spans)
    }
    val annotated = built.first
    val faceInline = built.second
    val mentionSpans = built.third
    var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    val hasReply = line.replyText.isNotBlank()
    // Kisi ne MUJHE reply kiya: meri screen par ye line peeli patti mein aur "replied to you" likha aata hai
    val replyToMe = hasReply && !line.mine && myGid != 0L && line.replyGid == myGid
    val bodyMod = Modifier.pointerInput(mentions, line.text) {
        detectTapGestures(
            onLongPress = {
                clipboard.setText(androidx.compose.ui.text.AnnotatedString(line.text))
                Toast.makeText(context, "Message copied", Toast.LENGTH_SHORT).show()
            },
            onTap = { pos ->
                val l = layout ?: return@detectTapGestures
                val off = l.getOffsetForPosition(pos)
                val hit = mentionSpans.firstOrNull { off >= it.first && off < it.second }
                if (hit != null) onMentionTap(hit.third)
                else if (!line.mine && line.text.isNotBlank()) onReply(line) // message par tap -> Reply
            }
        )
    }
    // Jo mention hua uske liye poori line halki peeli patti mein
    val outer = if (mentionsMe || replyToMe) modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x66FFD84A)) else modifier
    val textStyle = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), androidx.compose.ui.geometry.Offset(1f, 1f), 4f))
    if (!hasReply) {
        Text(
            annotated, color = Color.White, fontSize = fontSize, fontWeight = fontWeight, style = textStyle, lineHeight = chatLineHeight,
            inlineContent = faceInline,
            onTextLayout = { layout = it; onMultiLine(it.lineCount > 1) },
            modifier = outer.then(bodyMod)
        )
    } else {
        Column(outer) {
            // Quote: kis message ka jawab hai
            Row(
                Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0x55000000)).padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.width(3.dp).height(30.dp).background(Color(0xFFFFD84A)))
                Spacer(Modifier.width(6.dp))
                Column(Modifier.padding(vertical = 3.dp)) {
                    Text("\u21A9 " + (if (replyToMe) "replied to you" else line.replyName), color = Color(0xFFFFD84A), fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    FaceInlineText(line.replyText, Color(0xFFD6E6F2), 11.sp, maxLines = 1)
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                annotated, color = Color.White, fontSize = fontSize, fontWeight = fontWeight, style = textStyle, lineHeight = chatLineHeight,
                inlineContent = faceInline,
                onTextLayout = { layout = it; onMultiLine(it.lineCount > 1) },
                modifier = bodyMod
            )
        }
    }
}


// Chat ki photo: bari photo ko chhota karke (max 1280px) JPEG banata hai, taake upload tez ho aur 3MB se bahar na jaye.
private fun compressChatPhoto(context: Context, uri: android.net.Uri): ByteArray? {
    val cr = context.contentResolver
    val mime = cr.getType(uri) ?: ""
    if (mime.isNotEmpty() && !mime.startsWith("image/")) return null
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1280) sample *= 2
    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
    var bmp = cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) } ?: return null
    // Lambi taraf zyada se zyada 1280px (pehle 2500px tak reh jati thi — file bari, upload dheemi / fail)
    val side = maxOf(bmp.width, bmp.height)
    if (side > 1280) {
        val k = 1280f / side
        val scaled = android.graphics.Bitmap.createScaledBitmap(bmp, maxOf(1, (bmp.width * k).toInt()), maxOf(1, (bmp.height * k).toInt()), true)
        if (scaled !== bmp) { bmp.recycle(); bmp = scaled }
    }
    val out = java.io.ByteArrayOutputStream()
    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, out)
    bmp.recycle()
    return out.toByteArray()
}

// Room bottom bar ka gol "glass" button (screenshot jaisa): halka safed shaffaf circle + safed glyph
@Composable
private fun RoomGlassIcon(res: Int, desc: String, modifier: Modifier = Modifier, size: Dp = 40.dp, glass: Boolean = true) {
    // glass = false: icon ka apna gol background hai (naye room_ic_* icons), to upar se safed glass circle/border nahi
    Box(
        modifier.size(size).clip(CircleShape)
            .then(if (glass) Modifier.background(Color(0x40FFFFFF)).border(1.dp, Color(0x66FFFFFF), CircleShape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Image(painterResource(res), desc, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}
