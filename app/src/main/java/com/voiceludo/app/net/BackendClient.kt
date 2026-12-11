package com.voiceludo.app.net

import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

// ============================================================================
// Asal bekend (README.md ke mutabiq): "signup, login, aur game sab kuch ek hi
// WebSocket connection ke andar hota hai". Yeh client bhi bilkul waisa hi hai —
// ek hi persistent /ws connection app ke poore session mein (login se le kar
// game khatam hone tak) khula rehta hai. Koi bhi fake/local player/bot ab
// istemal nahi hota — matchmaking, dice, moves sab is server se aate hain.
// ============================================================================

// Server ka address ab native (.so) library "appguard" ke andar XOR-obfuscated hai (app/src/main/cpp/appguard.c),
// taake jadx / apktool se APK decompile karne par plaintext na mile. Library load na ho / native khali ho to
// yahi neeche wala fallback chalta hai (purane build / cmake se pehle wale bhi na tooten).
private val WS_URL: String = com.voiceludo.app.net.AppGuardNative.wsUrlOr("wss://voice-party-bekend-sarver-production-a0c849ad.up.railway.app/ws")
// Avatar upload REST endpoint isi bekend host par hai, sirf wss:// ki jagah
// https:// aur path /avatar (WS_URL se hi derive kar lete hain taake host
// do jagah maintain na karna pare).
internal val HTTP_BASE = WS_URL.removeSuffix("/ws").replaceFirst("wss://", "https://").replaceFirst("ws://", "http://")

// Bekend ke "profiles" map / "opponentProfile" event / "auth" response mein aane
// wala har player ka naam + avatar (avatar hamesha ek hosted URL hoti hai, kabhi
// base64 nahi — README ke mutabiq).
data class Profile(val name: String, val avatar: String, val frame: String = "", val royal: Int = 0, val vip: String = "", val dice: String = "")

// Game mein kisi player ki DP par tap karne par server se aane wala card (profile + win/lose stats).
// loaded=false = abhi server se aaya nahi (card khulte hi naam/DP local se dikhate hain, baaki "-").
data class PlayerCardData(
    val name: String = "",
    val avatar: String = "",
    val bio: String = "",
    val gender: String = "male",   // male | female
    val flagIcon: String = "",
    val gameId: Long = 0,
    val wins: Long = 0,
    val losses: Long = 0,
    val games: Long = 0,
    val winRate: Int = 0,
    val frame: String = "",        // laga hua profile frame ID ("" = koi nahi)
    val loaded: Boolean = true
)

data class GameEvent(
    val type: String,
    val color: String? = null,
    val value: Int = 0,
    val tokenIndex: Int = 0,
    val from: Int = 0,
    val to: Int = 0,
    val captured: List<String> = emptyList(),
    val arrowJumped: Boolean = false,
    // arrowAt — jis cell par arrow lagi thi (jump se theek pehle) — client
    // isay use kar ke pehle wahan tak normal step-step chalta hai, phir sirf
    // wahan se aage (jumped-to `to` tak) hi disappear/reappear ka "magic"
    // effect dikhata hai. Poora move ek hi lambi glide nahi hoti.
    val arrowAt: Int = 0,
    val magicBonus: Boolean = false,
    // rocketBonus — true jab is move par Magic Rocket cell trigger hui ho
    // (magicBonus sirf Golden Dice ke liye hai).
    val rocketBonus: Boolean = false,
    // golden — dice event par: yeh roll Golden Dice ka pakka 6 hai (player ne Golden Dice uthaya tha)
    val golden: Boolean = false,
    val reachedHome: Boolean = false,
    val movable: List<Int> = emptyList(),
    val winner: String? = null,
    val finishOrder: List<String> = emptyList(),
    val message: String? = null,
    // Master mode: agar yeh move ek "joint pair" ka hai to backend partner
    // token ka index bhi bhejta hai — dono tokens sath move hote hain.
    val jointTokenIndex: Int? = null,
    // Team mode: roll karne wale ke apne token ghar pohanch chuke hon to number teammate ke token par
    // lagta hai — us surat mein teammate ka color yahan aata hai (null = roll karne wale ke apne token).
    val onColor: String? = null,
    // dice event par: backend ne bataya ke diamond ring kitni der (ms) ghoomegi / reroll ka mauqa rahega
    val rerollMs: Int = 0
)

data class GameSnapshot(
    val mode: String,
    val players: List<String>,
    val tokens: Map<String, List<Int>>,
    val currentColor: String,
    val diceByColor: Map<String, Int>,
    val savedRolls: List<Int>,
    val movable: List<Int>,
    val gameOver: Boolean,
    val winner: String?,
    val finishOrder: List<String>,
    val rankBadge: Map<String, Int>,
    val magicOn: Boolean,
    val magicDiceCells: List<Int>,
    val magicRocketCells: List<Int>,
    // Har color ke liye agli extra-roll ki diamond-cost (2,4,8,10,16,24, phir har
    // baar double) — 0 ka matlab hai us player ke liye is game mein 1000-diamond
    // cap tak pahunch kar lock ho chuka.
    val extraRollNextCost: Map<String, Long>,
    // Koi token chal nahi sakta aur server diamond-reroll ki window (3 sec) ke liye turn rok kar rakhta hai —
    // is dauran dice dobara tap nahi hota, window poori hote hi turn agay chali jati hai.
    val heldPass: Boolean = false,
    // Team mode (2v2): moveColor = is roll ke number jis color ke token chalayenge, team = 2v2 game hai,
    // teams = color -> "A"/"B".
    val moveColor: String? = null,
    val team: Boolean = false,
    val teams: Map<String, String> = emptyMap(),
    // Quick/Master: jin colors ne kill kar liya (BLOCK ka nishan hat jata hai)
    val hasKilled: List<String> = emptyList()
)

// ---- Events screen (Daily Reward / Tasks / Level Reward / Gold Chest / VIP) ----
data class EvDay(val day: Int, val c: Long, val d: Long)
data class EvTask(val id: String, val title: String, val target: Long, val prog: Long, val c: Long, val d: Long, val claimed: Boolean,
    val box: String = "medium", val kind: String = "") // box = dabba: small | medium | gift
data class EvLevelRow(val level: Long, val c: Long, val d: Long, val ready: Boolean, val need: Long = 0L) // need = is level ke liye kul XP
// Knight / Baron ki alag alag halat (har ka apna waqt aur roz ka bonus)
data class VipTierInfo(
    val active: Boolean = false, val daysLeft: Long = 0L, val leftSec: Long = 0L,
    val dailyC: Long = 0L, val dailyD: Long = 0L, val bonusReady: Boolean = false
)

internal fun parseVipTier(o: JSONObject?): VipTierInfo =
    if (o == null) VipTierInfo() else VipTierInfo(
        o.optBoolean("active"), o.optLong("days_left"), o.optLong("left_sec"),
        o.optLong("daily_c"), o.optLong("daily_d"), o.optBoolean("bonus_ready")
    )

data class EvState(
    val level: Long, val xp: Long, val xpCur: Long, val xpNeed: Long,
    val dailyDone: Int, val dailyClaimedToday: Boolean, val dailyDays: List<EvDay>,
    val chestReady: Boolean, val chestWaitSec: Long, val chestCoins: Long, val chestHours: Long,
    val lvPending: Int, val lvRows: List<EvLevelRow>,
    val tasks: List<EvTask>,
    val vipActive: Boolean, val vipTier: String, val vipDaysLeft: Long, val vipDailyC: Long, val vipDailyD: Long, val vipBonusReady: Boolean,
    val claimKind: String = "", val claimC: Long = 0L, val claimD: Long = 0L,
    val vipKnight: VipTierInfo = VipTierInfo(), val vipBaron: VipTierInfo = VipTierInfo(),
    // Aaj ki XP (server level_xp.go): game (goti kaatna / ghar) aur gift, dono ki roz ki hadd
    val xpGame: Long = 0L, val xpGameCap: Long = 6000L, val xpGift: Long = 0L, val xpGiftCap: Long = 5000L,
    val xpKill: Long = 10L, val xpHome: Long = 16L, val xpPerDiamond: Long = 1L, val lvMax: Long = 100L,
    // Kul XP ka pemana (pichli XP saath): xpBase = is level ki shuruat, xpNext = agla level. xpGiftDia = itne diamond = 1 XP
    val xpBase: Long = 0L, val xpNext: Long = 0L, val xpGiftDia: Long = 3L
)

// ---- Shop (Golds / Diamonds / Subscriptions) ----
data class ShopItem(
    val id: String, val kind: String, val amount: Long, val price: Double, val tag: String,
    val tier: String, val days: Long, val dailyC: Long, val dailyD: Long,
    val playId: String = "" // Google Play product ID (server billing.go), jaise "vl_c1"
)
data class ShopOrderRow(val id: String, val label: String, val price: Double, val currency: String, val status: String, val note: String)
// ---- Royal Level (server: royal.go) — points sirf diamonds kharidne se; fayde server se aate hain ----
data class RoyalBenefit(val id: String, val name: String, val desc: String = "", val from: Int = 0, val ready: Boolean = true) // desc = kya fayda; from = kis Royal se; ready = false: abhi "Soon"
data class RoyalLevelInfo(val level: Int, val need: Long, val benefits: List<RoyalBenefit>, val congrats: String = "", val crown: String = "", val entry: String = "")
data class RoyalState(
    val points: Long = 0L,
    val level: Int = 0,
    val next: Long = 7500L, // agla level kholne ke total points; 0 = sab se bara level ho chuka
    val levels: List<RoyalLevelInfo> = emptyList(),
    val bioMax: Int = 70, // bio ke max characters (server royal.go: 70, "Longer Bio" wale level par 150)
    val untilMs: Long = 0L, // waqt wala Royal (admin / Official ne 12h / 24h ... ke liye lagaya): kab khatam (ms). 0 = hamesha
    val keepUntilMs: Long = 0L, // 3 mahine wali maintenance: is waqt tak keepNeed points na kharide to crown hat jayega (ms). 0 = koi had nahi
    val keepDays: Int = 90,
    val keepNeed: Long = 0L, val keepHave: Long = 0L,     // maintenance ke points: chahiye / is chakkar mein kharide
    val keepNeedD: Long = 0L, val keepHaveD: Long = 0L    // wahi diamonds mein (samjhane ke liye)
)

internal fun parseRoyal(o: JSONObject?): RoyalState {
    if (o == null) return RoyalState()
    val levels = ArrayList<RoyalLevelInfo>()
    o.optJSONArray("levels")?.let { a ->
        for (i in 0 until a.length()) {
            val x = a.optJSONObject(i) ?: continue
            val bs = ArrayList<RoyalBenefit>()
            x.optJSONArray("benefits")?.let { b ->
                for (j in 0 until b.length()) {
                    val y = b.optJSONObject(j) ?: continue
                    bs.add(RoyalBenefit(y.optString("id"), y.optString("name"), y.optString("desc"), y.optInt("from"), y.optBoolean("ready", true)))
                }
            }
            levels.add(RoyalLevelInfo(x.optInt("level"), x.optLong("need"), bs, x.optString("congrats").trim(), x.optString("crown").trim(), x.optString("entry").trim()))
        }
    }
    return RoyalState(o.optLong("points"), o.optInt("level"), o.optLong("next"), levels, o.optInt("bio_max", 70), o.optLong("until", 0L),
        o.optLong("keep_until", 0L), o.optInt("keep_days", 90),
        o.optLong("keep_need", 0L), o.optLong("keep_have", 0L), o.optLong("keep_need_d", 0L), o.optLong("keep_have_d", 0L))
}

data class ShopState(
    val currency: String, val payInfo: String, val whatsapp: String, val items: List<ShopItem>,
    val vipActive: Boolean, val vipTier: String, val vipDaysLeft: Long, val vipLeftSec: Long = 0L,
    val vipKnight: VipTierInfo = VipTierInfo(), val vipBaron: VipTierInfo = VipTierInfo(),
    val royal: RoyalState = RoyalState()
)

internal fun parseShopState(o: JSONObject): ShopState {
    val items = ArrayList<ShopItem>()
    o.optJSONArray("items")?.let { a ->
        for (i in 0 until a.length()) {
            val x = a.optJSONObject(i) ?: continue
            items.add(
                ShopItem(
                    x.optString("id"), x.optString("kind"), x.optLong("amount"), x.optDouble("price"), x.optString("tag"),
                    x.optString("tier"), x.optLong("days"), x.optLong("daily_c"), x.optLong("daily_d"),
                    x.optString("play_id")
                )
            )
        }
    }
    val vip = o.optJSONObject("vip") ?: JSONObject()
    return ShopState(
        o.optString("currency", "USD"), o.optString("pay_info"), o.optString("whatsapp"), items,
        vip.optBoolean("active"), vip.optString("tier"), vip.optLong("days_left"), vip.optLong("left_sec"),
        parseVipTier(vip.optJSONObject("tiers")?.optJSONObject("knight")), parseVipTier(vip.optJSONObject("tiers")?.optJSONObject("baron")),
        royal = parseRoyal(o.optJSONObject("royal"))
    )
}

internal fun parseEvState(o: JSONObject): EvState {
    val daily = o.optJSONObject("daily") ?: JSONObject()
    val days = ArrayList<EvDay>()
    daily.optJSONArray("days")?.let { a ->
        for (i in 0 until a.length()) {
            val x = a.optJSONObject(i) ?: continue
            days.add(EvDay(x.optInt("day"), x.optLong("c"), x.optLong("d")))
        }
    }
    val chest = o.optJSONObject("chest") ?: JSONObject()
    val lv = o.optJSONObject("level_reward") ?: JSONObject()
    val lvRows = ArrayList<EvLevelRow>()
    lv.optJSONArray("rows")?.let { a ->
        for (i in 0 until a.length()) {
            val x = a.optJSONObject(i) ?: continue
            lvRows.add(EvLevelRow(x.optLong("level"), x.optLong("c"), x.optLong("d"), x.optString("state") == "ready", x.optLong("need")))
        }
    }
    val tasks = ArrayList<EvTask>()
    o.optJSONArray("tasks")?.let { a ->
        for (i in 0 until a.length()) {
            val x = a.optJSONObject(i) ?: continue
            tasks.add(EvTask(x.optString("id"), x.optString("title"), x.optLong("target"), x.optLong("prog"), x.optLong("c"), x.optLong("d"), x.optBoolean("claimed"),
                x.optString("box", "medium"), x.optString("kind")))
        }
    }
    val vip = o.optJSONObject("vip") ?: JSONObject()
    val xt = o.optJSONObject("xp_today") ?: JSONObject()
    val claim = o.optJSONObject("claim")
    return EvState(
        level = o.optLong("level", 1), xp = o.optLong("xp"), xpCur = o.optLong("xp_cur"), xpNeed = o.optLong("xp_need", 100),
        dailyDone = daily.optInt("done"), dailyClaimedToday = daily.optBoolean("claimed_today"), dailyDays = days,
        chestReady = chest.optBoolean("ready"), chestWaitSec = chest.optLong("wait_sec"), chestCoins = chest.optLong("coins"), chestHours = chest.optLong("hours", 4),
        lvPending = lv.optInt("pending"), lvRows = lvRows,
        tasks = tasks,
        vipActive = vip.optBoolean("active"), vipTier = vip.optString("tier", "knight"), vipDaysLeft = vip.optLong("days_left"),
        vipDailyC = vip.optLong("daily_c"), vipDailyD = vip.optLong("daily_d"), vipBonusReady = vip.optBoolean("bonus_ready"),
        claimKind = claim?.optString("kind") ?: "", claimC = claim?.optLong("c") ?: 0L, claimD = claim?.optLong("d") ?: 0L,
        vipKnight = parseVipTier(vip.optJSONObject("tiers")?.optJSONObject("knight")),
        vipBaron = parseVipTier(vip.optJSONObject("tiers")?.optJSONObject("baron")),
        xpGame = xt.optLong("game"), xpGameCap = xt.optLong("game_cap", 6000L),
        xpGift = xt.optLong("gift"), xpGiftCap = xt.optLong("gift_cap", 5000L),
        xpKill = xt.optLong("kill", 10L), xpHome = xt.optLong("home", 16L), xpPerDiamond = xt.optLong("per_diamond", 1L),
        lvMax = lv.optLong("max", 100L),
        xpBase = o.optLong("xp_base", o.optLong("xp") - o.optLong("xp_cur")),
        xpNext = o.optLong("xp_next", o.optLong("xp") - o.optLong("xp_cur") + o.optLong("xp_need", 100)),
        xpGiftDia = xt.optLong("gift_diamonds", 3L)
    )
}

sealed class ServerMessage {
    data class Auth(
        val playerId: String,
        // gameId — user-facing unique numeric ID (jaise "738294156"), bekend
        // se milta hai. Profile screen ke neeche yeh dikhaya jata hai (copy
        // button ke saath) taake dost isay add kar sakein.
        val gameId: Long,
        val authToken: String,
        val coins: Long,
        val diamonds: Long,
        val name: String,
        val avatar: String
    ) : ServerMessage()
    data class Err(val message: String) : ServerMessage()
    data class OtpSent(val message: String) : ServerMessage()
    data class Waiting(val message: String, val waiters: List<Profile> = emptyList()) : ServerMessage()
    data class Matched(
        val roomId: String,
        val color: String,
        val players: List<String>,
        val mode: String,
        val bet: Int,
        val coins: Long,
        val state: GameSnapshot,
        // color -> {name, avatar} har player ka, is se opponent ki profile
        // (naam + DP) game screen par dikhai ja sakti hai.
        val profiles: Map<String, Profile>,
        val betText: String = "",
        val poolText: String = "",
        // true = dost ki game sirf dekh raha hai (Social > Watch): color = dost ka rang, roll/move/chat/mic nahi
        val spectator: Boolean = false
    ) : ServerMessage()
    // Dekhi ja rahi game khatam ho gayi / sab player chale gaye (server "watch_end")
    data class WatchEnd(val message: String) : ServerMessage()
    data class Events(val events: List<GameEvent>, val state: GameSnapshot) : ServerMessage()
    // Net drop ke baad wapis connect hone par (BackendClient khud "resume" bhej
    // deta hai agar hum kisi active game mein thay) — poora room/game state
    // Matched jaisa hi wapis milta hai, koi navigation/re-match nahi hota.
    data class Resumed(
        val roomId: String, val color: String, val players: List<String>, val mode: String,
        val bet: Int, val coins: Long, val diamonds: Long, val state: GameSnapshot,
        val profiles: Map<String, Profile>,
        val betText: String = "",
        val poolText: String = ""
    ) : ServerMessage()
    // Opponent ka connection toot gaya — bekend seconds batata hai (reconnect
    // grace window) jitni der tak wo wapis aa sakta hai bina haarne ke.
    data class OpponentDisconnected(val color: String, val seconds: Int) : ServerMessage()
    data class OpponentReconnected(val color: String) : ServerMessage()
    data class Wallet(val color: String?, val coins: Long?, val diamonds: Long?, val message: String?) : ServerMessage()
    data class EvStateMsg(val s: EvState) : ServerMessage()
    data class EvError(val message: String) : ServerMessage()
    data class ShopStateMsg(val s: ShopState) : ServerMessage()
    // Diamonds order approve hote hi server naya Royal hal bhejta hai (points / level badal gaya)
    data class RoyalStateMsg(val r: RoyalState) : ServerMessage()
    // VIP approve hote hi server bhejta hai: kaun sa tier, kitne din, aur foran mila hua bonus
    data class VipActivated(val tier: String, val days: Long, val c: Long, val d: Long) : ServerMessage()
    data class ShopOrderOk(val label: String, val price: Double, val currency: String, val gameId: Long) : ServerMessage()
    data class ShopOrders(val orders: List<ShopOrderRow>) : ServerMessage()
    data class ShopError(val message: String) : ServerMessage()
    data class MagicCardItem(val id: String, val price: Long)
    data class MagicList(val cards: List<MagicCardItem>) : ServerMessage()
    data class BillingResult(val ok: Boolean, val message: String, val productId: String, val label: String) : ServerMessage()
    data class BillingReceipt(val orderId: String, val productId: String, val label: String, val price: Double, val currency: String, val status: String, val time: String)
    data class BillingReceiptsMsg(val receipts: List<BillingReceipt>) : ServerMessage()
    data class OpponentLeft(val color: String) : ServerMessage()
    // Kisi opponent ne mid-game apna naam/avatar badla (updateProfile bheja) —
    // isay real-time update karne ke liye.
    data class OpponentProfile(val color: String, val name: String, val avatar: String, val frame: String = "", val royal: Int = 0, val vip: String = "") : ServerMessage()
    // DP par tap ka jawab: us player ka card (bio, gender, wins/losses, win rate).
    data class PlayerCardMsg(val color: String, val card: PlayerCardData) : ServerMessage()
    // In-game chat — doosre player ne message likha, foran screen par dikhane ke liye.
    data class Chat(val color: String, val name: String, val text: String) : ServerMessage()
    // Kisi player ne apna mic on/off kiya — us ki profile par icon badalne ke liye.
    data class Mic(val color: String, val on: Boolean) : ServerMessage()
    // Kisi seat par server auto-play chala raha hai (player ka net gaya / app background gayi) ya band hua.
    data class AutoMode(val color: String, val on: Boolean) : ServerMessage()
    // Har turn (roll ya pending-move) shuru hote hi bekend yeh bhejta hai — us
    // player ki profile par 12-second countdown ring dikhane ke liye.
    data class TurnTimer(val color: String, val seconds: Int) : ServerMessage()
    // Yeh account kisi doosre phone/device par login/signup hua — bekend ne is
    // (purane) connection ko turant band kar diya hai, 1 ID = 1 device rule ke tehat.
    data class ForceLogout(val message: String) : ServerMessage()
    // YouTube co-watch sync (yt_load / yt_play / yt_pause / yt_seek / yt_sync / yt_stop) — net/YtEvent.kt
    data class YouTube(val ev: YtEvent) : ServerMessage()
    // ---- Party voice room (5 mic seats) — backend party.go ----
    data class PartySeatInfo(val seat: Int, val taken: Boolean, val name: String, val avatar: String, val gameId: Long, val locked: Boolean = false, val muted: Boolean = false, val music: Boolean = false, val ownerLocked: Boolean = false, val royal: Int = 0, val vip: String = "", val officialUser: Boolean = false)
    // Room mein maujood banda (upar ki DP list + DP tap card). role: owner | admin | member | guest
    data class PartyUser(val gameId: Long, val name: String, val avatar: String, val role: String, val banned: Boolean, val royal: Int = 0, val vip: String = "", val officialUser: Boolean = false, val deputy: Boolean = false)
    data class PartyState(
        val roomId: String, val name: String, val ownerGameId: Long, val members: Int,
        val mySeat: Int, val seats: List<PartySeatInfo>, val ownerAvatar: String = "",
        val announcement: String = "", val micPerm: String = "all", val msgPerm: String = "all",
        val isOwner: Boolean = false, val isAdmin: Boolean = false, val isMember: Boolean = false,
        val users: List<PartyUser> = emptyList(), val seatsUnlockLevel: Int = 10, val roomLevel: Long = 0L,
        // Is room ke liye 10 mic available hain (level kaafi)? Mic Settings button isi par dikhta hai.
        val seats10Available: Boolean = false, val seatsOpen: Int = 5,
        // 15 mic: Official room ya room level 30 par allowed (backend seats15_available / seats15_level)
        val seats15Available: Boolean = false, val seats15Level: Int = 30,
        // Screen par kitni seats dikhani hain: 5 (owner ne neeche wale chhupa diye), 10 ya 15
        val seatsShown: Int = 10,
        // Team Mode: 10 mic 2-2 ki jodi mein dikhte hain (backend team_mode)
        val teamMode: Boolean = false,
        // ROOM ki apni DP (owner ki profile DP se alag); khali = owner ki DP
        val roomAvatar: String = "",
        // Mera account Official hai (backend is_official): room mein admin/guest/member sab ki profile par owner-jaise tools
        val isOfficial: Boolean = false,
        // Room ka OWNER Official hai (backend owner_official) — room ki DP par OFFICIAL tag, owner room mein ho ya na ho
        val ownerOfficial: Boolean = false,
        // Room ki lagi hui theme ki photo ka link (backend room_theme); khali = default background
        val roomTheme: String = "",
        // YouTube chala sakta hoon? (owner / deputy owner / Official — backend can_yt; aam admin nahi)
        val canYt: Boolean = false
    ) : ServerMessage()
    // Owner/admin ne mujhe mic par bulaya (backend party_invite)
    data class PartyInvite(val seat: Int, val name: String) : ServerMessage()
    // Owner/admin ne mujhe room ka member (club) banne ki invitation bheji (backend party_member_invite)
    data class PartyMemberInvite(val name: String) : ServerMessage()
    // ---- Team mode (backend: team.go) ----
    data class TeamMember(val name: String, val avatar: String, val host: Boolean, val me: Boolean, val gameId: Long = 0)
    // Lobby/queue ki taaza halat. queued = matchmaking chal rahi hai, single = akela (Single) queue mein hai.
    data class TeamState(
        val code: String, val mode: String, val bet: Int, val betText: String, val magic: Boolean,
        val queued: Boolean, val single: Boolean, val youHost: Boolean, val members: List<TeamMember>
    ) : ServerMessage()
    // Dost ne team mein bulaya (mode + coins ke sath)
    data class TeamInviteIn(
        val code: String, val name: String, val avatar: String, val mode: String,
        val bet: Int, val betText: String, val magic: Boolean, val seconds: Int
    ) : ServerMessage()
    data class TeamResult(val ok: Boolean, val message: String) : ServerMessage()
    data class TeamClosed(val message: String) : ServerMessage()
    // Koi room mein aaya — neeche 2-3 sec ki patti ke liye
    data class PartyJoin(val name: String, val gameId: Long, val avatar: String, val role: String = "guest", val royal: Int = 0, val vip: String = "", val officialUser: Boolean = false) : ServerMessage()
    // Room panel (Profile / Members / Moments) + Settings — backend party.go "party_info"
    data class PartyMember(val gameId: Long, val name: String, val avatar: String, val role: String, val joinedDays: Int, val inactiveDays: Int, val online: Boolean, val deputy: Boolean = false)
    // kind: "kick" | "ban"; until = kick ki miyaad ka end (ms), 0 = hamesha
    data class PartyBlockedUser(val gameId: Long, val name: String, val avatar: String, val kind: String = "kick", val until: Long = 0L)
    data class PartyOp(val at: Long, val text: String)
    data class PartyMoment(val id: String, val gameId: Long, val name: String, val avatar: String, val text: String, val at: Long, val canDelete: Boolean)
    data class PartyInfo(
        val roomId: String, val name: String, val avatar: String, val ownerGameId: Long, val announcement: String,
        val level: Long, val exp: Long, val expMax: Long, val micPerm: String, val msgPerm: String,
        val keywords: List<String>, val fee: Long, val autoRemove: Boolean, val memberCount: Int, val memberMax: Int,
        val isOwner: Boolean, val isAdmin: Boolean, val isMember: Boolean,
        val members: List<PartyMember>, val blocked: List<PartyBlockedUser>, val ops: List<PartyOp>,
        val moments: List<PartyMoment>, val notice: String,
        val seatsOpen: Int = 5, val seats10Available: Boolean = false, val seatsShown: Int = 10,
        val seats15Available: Boolean = false, val seats15Level: Int = 30,
        // Room type (0 Standard ... 5 Villa) aur Upgrade screen ke liye saari tiers
        val tier: Int = 0, val tiers: List<RoomTierInfo> = emptyList()
    ) : ServerMessage()
    data class RoomTierInfo(
        val name: String, val liveMax: Int, val adminMax: Int, val deputyMax: Int, val memberMax: Int,
        val pop: Double, val price: Long, val welcome: Boolean = false, val autoClean: Boolean = false
    )
    data class PartySticker(val name: String, val gameId: Long, val stickerId: String, val count: Int = 1) : ServerMessage()
    // Mic emoji (GIF): kis seat par, kis emoji id ka
    data class PartyEmoji(val seat: Int, val gameId: Long, val emojiId: String) : ServerMessage()
    // Royal 3/4/5 ki entry-patti / take-mic SVGA ka chhote waqt ka signed link (server sirf tab deta hai jab room mein us level ka Royal user ho)
    data class RoyalFx(val kind: String, val level: Int, val url: String, val ok: Boolean = false) : ServerMessage()
    // PAID gift: server ne paisa kaat liya, room ke sab ko aata hai (bhejne wala -> lene wala)
    data class PartyGift(val name: String, val gameId: Long, val toName: String, val toGameId: Long, val giftId: String, val giftName: String, val count: Int = 1, val coins: Boolean = false, val payout: Long = 0L, val royal: Int = 0, val vip: String = "", val anim: String = "", val animMax: Int = 0, val snd: String = "", val vol: Int = 100) : ServerMessage()
    // Bade gift par SAB rooms mein upar chalne wali patti
    data class PartyGiftBanner(val name: String, val gameId: Long, val toName: String, val toGameId: Long, val giftId: String, val giftName: String, val count: Int = 1, val coins: Boolean = false, val room: String = "", val roomId: String = "", val officialUser: Boolean = false) : ServerMessage()
    // Server ki asli gift list + prices (app inhi ko dikhati hai)
    data class PartyGiftInfo(val id: String, val name: String, val price: Long, val coins: Boolean, val anim: String = "", val snd: String = "")
    data class PartyGifts(val gifts: List<PartyGiftInfo>, val tabSmallMax: Int = 999, val tabBigMin: Int = 6000) : ServerMessage()
    // CDK (redeem code) ka jawab — server cdk.go. gifts = jo Backpack mein gaye.
    data class CdkGiftLine(val id: String, val name: String, val count: Int)
    data class CdkResult(val ok: Boolean, val message: String, val diamonds: Long, val gifts: List<CdkGiftLine>) : ServerMessage()
    // ---- Settings: Mailbox / Privacy (server mailbox.go, privacy.go) ----
    // Room Activity (server room_activity.go): none = koi activity nahi; show = abhi card dikhao
    data class RoomAct(val roomId: String, val title: String, val text: String, val image: String, val by: String,
                       val byGid: Long, val at: Long, val exp: Long, val show: Boolean, val none: Boolean) : ServerMessage()
    data class MailGift(val id: String, val name: String, val count: Int, val price: Long)
    data class MailItem(
        val id: String, val kind: String, val royal: Int, val title: String, val body: String,
        val diamonds: Long, val gifts: List<MailGift>, val code: String, val claimed: Boolean, val read: Boolean,
        val at: Long, val exp: Long
    )
    data class MailList(val items: List<MailItem>, val unread: Int) : ServerMessage()
    data class MailClaimed(val ok: Boolean, val message: String, val id: String, val diamonds: Long, val gifts: List<MailGift>) : ServerMessage()
    data class MailBadge(val unread: Int) : ServerMessage()
    data class Privacy(val noSpectate: Boolean, val noFollow: Boolean) : ServerMessage()
    data class SettingsInfo(val noSpectate: Boolean, val noFollow: Boolean, val mailUnread: Int, val shareLink: String) : ServerMessage()
    // Backpack: CDK se mile gifts (exp = sab se pehle khatam hone ka waqt, ms). days = kitne din rehte hain.
    data class BagItem(val gift: String, val name: String, val price: Long, val count: Long, val exp: Long)
    data class Bag(val items: List<BagItem>, val days: Int) : ServerMessage()
    // Royal Gallery (server royal_gallery.go): kisi ki photos + kitni lag sakti hain (Royal 2 = 2 ... Royal 5 = 5)
    data class Gallery(val gameId: Long, val items: List<String>, val max: Int) : ServerMessage()
    // Royal dikhao / chhupao (server royal_show.go): value -1 = asli, 0 = chhupa, 1..level = itna dikhta hai
    data class RoyalShow(val value: Int, val level: Int) : ServerMessage()
    // Room Themes (backend party_theme.go): price server se, owned = unlock ho chuki, canManage = owner (kharid / laga sakta hai)
    data class PartyThemeInfo(val id: String, val name: String, val price: Long, val image: String, val owned: Boolean)
    data class PartyThemes(val themes: List<PartyThemeInfo>, val current: String, val canManage: Boolean, val canSet: Boolean = canManage) : ServerMessage()
    // Room Lock (backend party_lock.go). active = kharida hua mahina chal raha hai, enabled = password abhi lag raha hai
    data class PartyLock(
        val canManage: Boolean, val price: Long, val days: Int, val active: Boolean,
        val enabled: Boolean, val hasPassword: Boolean, val daysLeft: Int
    ) : ServerMessage()
    // Locked room mein jaate waqt server ne password manga / galat password bataya
    data class PartyPasswordRequired(val roomId: String, val roomName: String) : ServerMessage()
    data class PartyPasswordWrong(val roomId: String, val attemptsLeft: Int, val waitSeconds: Int, val message: String) : ServerMessage()
    // Kisi user ko ab tak mile gifts (profile card ke "Gifts" section ke liye)
    data class ReceivedGift(val id: String, val name: String, val count: Long)
    data class PartyUserGifts(val gameId: Long, val total: Long, val gifts: List<ReceivedGift>) : ServerMessage()
    // Room card ke liye: kisi user ka gender (male|female) aur ID level (Events wala player level)
    data class PartyUserCard(val gameId: Long, val gender: String, val level: Long, val royal: Int = 0, val vip: String = "", val officialUser: Boolean = false) : ServerMessage()
    // Kisi bhi user ki poori profile (room / member list / Social list mein DP par tap). relation: self | friend | pending_out | pending_in | none
    data class UserProfileMsg(
        val gameId: Long, val found: Boolean, val name: String, val avatar: String, val frame: String,
        val royal: Int, val vip: String, val flagName: String, val flagIcon: String, val gender: String,
        val bio: String, val level: Long, val wins: Long, val games: Long, val winRateX10: Long, val relation: String,
        val league: Int = 0, val bestLeague: Int = 0,
        val officialUser: Boolean = false,
        val card: String = "",              // laga hua Profile Card (banner)
        val room: PartyRoomItem? = null      // is user ka apna room (Chat room + Enter Room)
    ) : ServerMessage()
    // Room ki Trophy: kis ne kitne diamonds gifts par kharch kiye (mode "24h" ya "7d")
    data class TrophyRow(val gameId: Long, val name: String, val avatar: String, val amount: Long)
    data class PartyTrophy(val mode: String, val total: Long, val rows: List<TrophyRow>) : ServerMessage()
    data class PartyChatMsg(val name: String, val gameId: Long, val text: String, val official: Boolean = false, val avatar: String = "", val royal: Int = 0, val vip: String = "", val image: String = "", val officialUser: Boolean = false, val replyName: String = "", val replyText: String = "", val replyGid: Long = 0L) : ServerMessage()
    data class PartyRoomItem(val roomId: String, val name: String, val members: Int, val ownerGameId: Long, val avatar: String = "", val joined: Boolean = false, val announcement: String = "", val locked: Boolean = false, val official: Boolean = false) {
        // Room Lock wale room mein password se pehle ginti nahi dikhti (server 0 bhejta hai): ginti ki jagah lock ka nishan.
        // Isse bahar se andar ke logon ka koi ishara nahi milta.
        fun membersLabel(): String = if (locked && members <= 0) "\uD83D\uDD12" else members.toString()
    }
    data class PartyRooms(val rooms: List<PartyRoomItem>, val myRoomId: String = "", val myRoom: PartyRoomItem? = null, val joinedRooms: List<PartyRoomItem> = emptyList()) : ServerMessage()
    object PartyClosed : ServerMessage()
    // Server: naye join par room ki chat saaf (room left karke dobara aane par purani chat nahi dikhti)
    object PartyChatClear : ServerMessage()
    // Room Clock (Stopwatch/Timer): mode "" = band. value = server ke hisaab se abhi ki ginti (sec); app khud har second badhata/ghatata hai.
    data class PartyClock(val mode: String, val running: Boolean, val value: Int, val total: Int, val by: String) : ServerMessage()
    data class LuckyCand(val gid: Long, val name: String, val avatar: String)
    data class LuckyRound(val seq: List<Long>, val winner: Long)
    data class PartyLucky(val status: String, val mode: String, val participants: Int, val count: Int, val by: String, val elapsed: Long, val candidates: List<LuckyCand>, val rounds: List<LuckyRound>) : ServerMessage()
    // Gift Scoring: active=false -> band. phase "run" | "done". scores = game id -> points (1 diamond = 10, 1000 coins = 20).
    data class PartyGs(val active: Boolean, val phase: String, val dur: Int, val remaining: Int, val scores: Map<Long, Long>, val by: String, val gsId: Long = 0L, val ranking: List<PkRank> = emptyList()) : ServerMessage()
    // PK Battle (4 vs 4): active=false -> battle band. remaining = server ke hisaab se abhi baki sec; scores = game id -> mile hue diamonds.
    data class PartyPk(val active: Boolean, val phase: String, val host: Boolean, val dur: Int, val remaining: Int, val red: Long, val blue: Long, val scores: Map<Long, Long>, val winner: String, val by: String, val battleId: Long = 0L, val ranking: List<PkRank> = emptyList()) : ServerMessage()
    // PK result ki ek line: rank 1 = sab se ooper (jeetne wali team ka sab se zyada score wala)
    data class PkRank(val rank: Int, val gameId: Long, val name: String, val avatar: String, val score: Long, val team: String)
    // Search screen: numeric Game ID dhoondne ka jawab (backend usersearch.go).
    // found=false -> is ID ka koi user nahi. room=null -> user hai lekin usne room nahi banaya.
    data class UserSearch(
        val query: String,
        val found: Boolean,
        val card: PlayerCardData? = null,
        val room: PartyRoomItem? = null,
        // self | friend | pending_out | pending_in | none ("" = purana server, friends.go nahi)
        val relation: String = ""
    ) : ServerMessage()

    // ---- Friends + DM (backend friends.go) ----
    data class FriendItem(val gameId: Long, val name: String, val avatar: String, val online: Boolean = false, val at: Long = 0L, val unread: Int = 0, val royal: Int = 0, val vip: String = "", val officialUser: Boolean = false,
        // Dost abhi kis party room mein hai (khali = kisi room mein nahi) — Social mein "In Room" button
        val roomId: String = "",
        // Dost abhi Ludo game khel raha hai (watchId = us game ka room/match id) — Social mein "Watch" button
        val inGame: Boolean = false, val watchId: String = "")
    data class DmLine(val fromMe: Boolean, val text: String, val at: Long)
    // action = "request" (Add Friend) | "respond" (Accept/Reject); relation = friend | pending_out | none ...
    data class FriendResult(val action: String, val ok: Boolean, val message: String, val gameId: Long, val relation: String) : ServerMessage()
    // Unfriend ho gaya (maine kiya ya samne wale ne): is ID ki chat phone se bhi mitao
    data class FriendRemoved(val gameId: Long) : ServerMessage()
    data class FriendList(val friends: List<FriendItem>, val requests: List<FriendItem>) : ServerMessage()
    data class FriendRequestIn(val gameId: Long, val name: String, val avatar: String, val at: Long) : ServerMessage()
    data class FriendAccepted(val gameId: Long, val name: String, val avatar: String) : ServerMessage()
    data class DmIn(val gameId: Long, val name: String, val avatar: String, val text: String, val at: Long) : ServerMessage()
    data class DmHistory(val gameId: Long, val messages: List<DmLine>) : ServerMessage()
    data class DmResult(val gameId: Long, val message: String) : ServerMessage()
    // DM gift server ne mana/kaat liya: ab meri chat mein gift ki line dikhao
    data class DmGiftOk(val gameId: Long, val text: String, val at: Long) : ServerMessage()
    object ConnectionOpened : ServerMessage()
    data class ConnectionClosed(val reason: String) : ServerMessage()
}

typealias ServerListener = (ServerMessage) -> Unit

// ConnState — poori app (ConnectionStatusOverlay, SplashAutoLoginScreen) isay
// dekh kar decide karti hai ke "internet nahi hai" vs "internet hai lekin
// hamare game-server tak nahi pohanch rahe" mein farak dikhana hai.
enum class ConnState { CONNECTING, CONNECTED, DISCONNECTED }

object BackendClient {

    // pingInterval: server ko har 6 sec mein ping; pong na aaye to socket ~6-12 sec mein dead -> onFailure ->
    // foran auto-reconnect. connectTimeout: bekar attempt 5 sec se zyada nahi atakta.
    private val client = OkHttpClient.Builder()
        .proxy(java.net.Proxy.NO_PROXY) // phone par proxy (Charles / Fiddler capture) laga ho to bhi seedha server — traffic us se nahi guzarti
        .pingInterval(6, TimeUnit.SECONDS)
        .connectTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    @Volatile private var socket: WebSocket? = null
    private val listeners = CopyOnWriteArrayList<ServerListener>()

    private val _state = kotlinx.coroutines.flow.MutableStateFlow(ConnState.DISCONNECTED)
    val state: kotlinx.coroutines.flow.StateFlow<ConnState> = _state
    // Signup/login ke baad connect hone se pehle bheji gayi cheezein isi queue
    // mein rehti hain, socket open hote hi flush ho jati hain.
    private val pending = mutableListOf<JSONObject>()

    // Session — jab tak app khuli hai / socket connected hai, yehi asal account hai.
    var playerId: String? = null; private set
    // gameId — user-facing numeric ID (Game ID), profile screen par copy ke
    // liye dikhaya jata hai. 0 matlab abhi tak nahi mila (auth response ka
    // intezar hai).
    var gameId: Long = 0; private set
    var authToken: String? = null; private set
    var coins: Long = 0; private set
    var diamonds: Long = 0; private set
    // Backend ka banaya hua short text (10.2k, 1M) — khali ho to app khud format karti hai.
    var coinsText: String = ""; private set
    var diamondsText: String = ""; private set
    // Server-truth apna naam/avatar (auth response se, aur updateProfile bheje
    // jaane ke baad hum khud optimistically yahan update kar dete hain).
    var myName: String = ""; private set
    var myAvatar: String = ""; private set

    // Official ki report se mere account ki DP band hai (server auth / profile message mein batata hai).
    // Tab phone ki local DP saaf hoti hai aur purani DP server ko wapas nahi bheji jati.
    var dpDisabled: Boolean = false; private set

    // DP hatne / wapas aane par badhta hai — Home / profile jaisi screens ise padh kar foran dobara draw hoti hain.
    var dpVersion by mutableStateOf(0)
        private set

    // Admin ne meri DP hata di (avatar khali) ya nayi laga di: phone ki saari local copies wahi kar do. (DP "disabled" nahi hoti.)
    private fun applyOwnDpFromAdmin(avatar: String) {
        myAvatar = avatar
        val ctx = ClientCache.appContext()
        if (ctx != null) {
            com.voiceludo.app.ui.voiceparty.ProfileStore.saveAvatar(ctx, avatar)
            if (avatar.isBlank()) com.voiceludo.app.ui.voiceparty.ProfileStore.savePreset(ctx, 0)
            SessionStore.saveAvatar(ctx, avatar)
        }
        ClientCache.onProfileEdited()
        mainHandler.post { dpVersion++ }
    }

    // Admin ne mera naam badla (New Users > All): saari local copies + screens foran naye naam par
    private fun applyOwnNameFromAdmin(name: String) {
        val n = name.trim()
        if (n.isEmpty()) return
        myName = n
        val ctx = ClientCache.appContext()
        if (ctx != null) {
            com.voiceludo.app.ui.voiceparty.ProfileStore.saveName(ctx, n)
            SessionStore.saveName(ctx, n)
        }
        ClientCache.onProfileEdited()
        mainHandler.post { dpVersion++ }
    }

    // Server ne meri DP hata di (disabled = true) ya wapas lauta di (disabled = false): phone ki saari local copies theek karo.
    private fun applyOwnDpFromServer(avatar: String, disabled: Boolean) {
        dpDisabled = disabled
        if (disabled) myAvatar = "" else if (avatar.isNotBlank()) myAvatar = avatar
        val ctx = ClientCache.appContext()
        if (ctx != null) {
            if (disabled) {
                com.voiceludo.app.ui.voiceparty.ProfileStore.saveAvatar(ctx, "")
                com.voiceludo.app.ui.voiceparty.ProfileStore.savePreset(ctx, 0)
                SessionStore.saveAvatar(ctx, "")
            } else if (avatar.isNotBlank()) {
                com.voiceludo.app.ui.voiceparty.ProfileStore.saveAvatar(ctx, avatar)
                SessionStore.saveAvatar(ctx, avatar)
            }
        }
        ClientCache.onProfileEdited()
        mainHandler.post { dpVersion++ }
    }

    // Matching screen match milte hi yahan store kar deti hai, Game screen isay
    // consume kar leti hai — is se navigation route args mein room/color/state
    // jaisi cheezein ghusane ki zaroorat nahi parti.
    private var lastMatch: ServerMessage.Matched? = null
    fun consumeLastMatch(): ServerMessage.Matched? {
        val m = lastMatch
        lastMatch = null
        return m
    }

    // Opponent ka naam/DP "opponentProfile" event se seedha yahan bhi cache ho
    // jata hai (color -> latest OpponentProfile), chahe Game screen abhi tak
    // apna listener attach kar hi na paya ho. Isse woh "kabhi load hi nahi
    // hoti" wali race khatam ho jati hai — jab bhi Game screen mount ho, yeh
    // pehle se aaya hua data foran consume kar leti hai (dekho
    // consumeCachedOpponentProfiles neeche).
    private val opponentProfileCache = mutableMapOf<String, ServerMessage.OpponentProfile>()
    fun consumeCachedOpponentProfiles(): List<ServerMessage.OpponentProfile> =
        opponentProfileCache.values.toList()
    fun clearOpponentProfileCache() { opponentProfileCache.clear() }

    // Chalti game ka match — consumeLastMatch() ke baad bhi bacha rehta hai, taake activity dobara bane
    // ya app khulte hi server "resumed" bheje to game screen isi se dobara ban jaye.
    @Volatile var currentMatch: ServerMessage.Matched? = null; private set
    // Aakhri baar server se koi message kab aaya (mara hua socket pehchanne ke liye).
    @Volatile private var lastRxAt = 0L

    // inGame — jab tak yeh true hai, agar socket kabhi bhi (net jaane se) toot
    // kar wapis khule to onOpen khud "resume" bhej deta hai (naya login/signup
    // nahi maangta). "matched"/"resumed" par true hota hai, leaveRoom() ya
    // forceLogout par false.
    @Volatile private var inGame = false

    // ======================================================================
    // AUTO-RECONNECT ("hard level" network)
    // Pehle socket toot'ne par sirf tab dobara jodta tha jab net "wapis aata" ya user Connect dabata.
    // Ab har failure/close par khud: 0 ms, 200, 400, 800, 1500, 3000 ms (jitter ke sath) — jab tak jud na jaye.
    // Background mein (aur game ke bahar) battery ke liye retry nahi; foreground par onAppForeground() jodta hai.
    // ======================================================================
    @Volatile private var appForeground = true
    // App background se kab wapas aayi (ConnectionStatusOverlay is ke baad kuch der toast nahi dikhata, reconnect ko waqt milta hai)
    @Volatile var lastForegroundAt = 0L; private set
    @Volatile private var backgroundedAt = 0L
    @Volatile private var retryAttempt = 0
    @Volatile private var downSince = 0L
    private val retryTask = Runnable { ensureConnected() }
    private const val PARTY_REJOIN_MAX_MS = 180_000L // net chala jaye to 3 minute tak wapas judne ki koshish (pehle 90 second)

    // Party room: connection toot'ne par room se bahar nahi phenkte — wapis jud kar usi room (aur seat) mein khud lautte hain.
    @Volatile private var partyRoomId: String? = null
    @Volatile private var partyWantedSeat = -1
    // Auto-rejoin (net/background ke baad) par UI ko batata hai — PartyStore mic foran MUTE karta hai.
    // Rejoin ke baad UI ko batao: true = chhota sa net ka jhatka tha (mic jaisa tha waisa rakho),
    // false = der tak bahar raha / app dobara khuli (privacy ke liye mic band).
    @Volatile var onPartyRejoin: ((Boolean) -> Unit)? = null
    // Pichhli baar connection kitni der toota raha (onOpen par naapte hain)
    @Volatile private var lastDownMs = 0L
    private const val MIC_KEEP_MAX_DOWN_MS = 90_000L
    val partyRejoin: Boolean get() = partyRoomId != null
    private val partyGiveUpTask = Runnable {
        if (partyRoomId != null && !inParty) abandonParty("Could not rejoin the room")
    }

    private fun noteDown() {
        if (downSince == 0L) downSince = System.currentTimeMillis()
    }

    private fun scheduleReconnect() {
        // Background mein bhi (party room mein ho to) connection wapas jodte rehte hain — sirf net na ho tab toota rehta hai
        if (!appForeground && !inGame && partyRoomId == null) return
        if (partyRoomId != null && downSince > 0L && System.currentTimeMillis() - downSince > PARTY_REJOIN_MAX_MS) {
            abandonParty("Connection lost. Please try again.")
        }
        mainHandler.removeCallbacks(retryTask)
        mainHandler.postDelayed(retryTask, reconnectDelayMs(retryAttempt++))
    }

    // Room wapis na mil sake (band/kick/bahut der) — local party state saaf; PartyStore ConnectionClosed se lobby bhejta hai.
    private fun abandonParty(reason: String) {
        partyRoomId = null
        partyWantedSeat = -1
        VoiceSockets.leaveRoom()
        notify(ServerMessage.ConnectionClosed(reason))
    }

    // Naya connection authenticate ho gaya — agar hum party room mein thay to wapis join (aur seat) karo.
    private fun rejoinPartyIfNeeded() {
        val rid = partyRoomId ?: return
        if (inGame) return
        // rejoin=true: net/background ki wajah se wapas judna hai — server baaki sab ko dobara "entered the room" nahi dikhata
        send(JSONObject().put("type", "party_join").put("room_id", rid).put("rejoin", true))
        // Chhota jhatka (background / net 90 sec se kam toota): mic jaisa tha WAISA hi — pehle yahan HAMESHA mute hota tha,
        // is liye bolte bolte (app background gayi, net hila) awaaz "apne aap" band ho jati thi.
        // Der tak bahar raha ho tab hi mute (privacy: user ko pata na ho aur mic khula reh jaye).
        val shortBlip = lastDownMs in 0 until MIC_KEEP_MAX_DOWN_MS
        if (partyWantedSeat >= 0) {
            send(JSONObject().put("type", "party_seat").put("seat", partyWantedSeat))
            if (!shortBlip) send(JSONObject().put("type", "party_mic").put("flag", false))
        }
        mainHandler.post { onPartyRejoin?.invoke(shortBlip) }
        mainHandler.removeCallbacks(partyGiveUpTask)
        mainHandler.postDelayed(partyGiveUpTask, 6000)
    }

    fun addListener(l: ServerListener) { listeners.add(l) }
    fun removeListener(l: ServerListener) { listeners.remove(l) }

    // OkHttp ke WebSocketListener callbacks (onOpen/onMessage/onClosed/onFailure)
    // hamesha OkHttp ke apne background thread par chalte hain, UI/main thread
    // par nahi. Agar listeners (jaise GmailLoginScreen) yahan se seedha Compose
    // state badalne ya navController.navigate() call karne ki koshish karte, to
    // "must be called on main thread" exception aata — jo OkHttp turant
    // connection failure samajh kar socket band kar deta ("ConnectionClosed"
    // dikhta, chahe server ne bilkul sahi jawab diya ho). Ab yahan hi ek dafa
    // main thread par switch kar dete hain, taake sab listeners hamesha safe
    // rahen aur unhe khud is baat ka khayal na rakhna pade.
    private val mainHandler = Handler(Looper.getMainLooper())

    // ---- Heartbeat (data keep-alive) ----
    // Kuch ISP / mobile network (khaaskar door ke mulk) chup connection ~2 minute mein kaat dete hain, aur kuch beech wale
    // proxy sirf WebSocket "ping" control frame ko asal traffic nahi maante. Is liye har HEARTBEAT_MS par ek chhota
    // {"type":"ping"} DATA message (server foran {"type":"pong"} lautata hai; server khud bhi chup ho to {"type":"hb"} bhejta hai).
    // Itni der (HEARTBEAT_DEAD_MS) server se kuch bhi na aaye = raasta mar chuka magar socket "zinda" dikhta hai -> naya connection.
    private const val HEARTBEAT_MS = 12_000L
    private const val HEARTBEAT_DEAD_MS = 40_000L
    private val heartbeatTask = object : Runnable {
        override fun run() {
            val ws = synchronized(socketLock) { socket }
            if (ws == null || _state.value != ConnState.CONNECTED) return
            val now = System.currentTimeMillis()
            if (lastRxAt > 0L && now - lastRxAt > HEARTBEAT_DEAD_MS) {
                Log.w("BackendClient", "heartbeat: ${now - lastRxAt} ms se server chup — naya connection")
                try { reconnect() } catch (e: Throwable) { Log.e("BackendClient", "heartbeat reconnect", e) }
                return
            }
            try { ws.send("{\"type\":\"ping\"}") } catch (_: Throwable) {}
            mainHandler.postDelayed(this, HEARTBEAT_MS)
        }
    }

    private fun notify(msg: ServerMessage) {
        if (msg is ServerMessage.OpponentProfile) {
            opponentProfileCache[msg.color] = msg
        }
        mainHandler.post {
            // Ek screen ke listener mein galti ho to bhi app band na ho (room background mein ho tab bhi messages aate rehte hain)
            listeners.forEach { l ->
                try { l(msg) } catch (e: Throwable) { Log.e("BackendClient", "listener error on ${msg.javaClass.simpleName}", e); com.voiceludo.app.CrashCatcher.note(e) }
            }
        }
    }

    // Har naye socket ko ek "generation" number milta hai. reconnect() purane socket
    // ko cancel karta hai, to uska onFailure/onClosed baad mein aa kar NAYE socket ki
    // reference (socket = null) aur connection state bigaad deta tha — phir doosra
    // connection khul jata. Ab purane socket ke callbacks (generation mismatch) ignore hote hain.
    private val socketLock = Any()
    private var socketGen = 0

    fun ensureConnected() {
        if (AppGate.block?.kind == "tampered") return // badli hui (modded) APK: server se judna hi nahi (AppGate.kt)
        synchronized(socketLock) {
        if (socket != null) return
        val gen = ++socketGen
        _state.value = ConnState.CONNECTING
        // ZAROORI FIX: pehle "authed" sirf onOpen() (async, connection asal
        // mein khulne ke baad) ke andar reset hota tha. Lekin naya socket
        // reference isi function mein SYNCHRONOUSLY (neeche) set ho jata hai
        // — matlab agar isi turant baad koi doosri jagah (jaise "join") send()
        // ko call kare, socket != null ho chuka hota lekin authed abhi bhi
        // PURANI (mar chuki) connection ki "true" value par atka hota, jab tak
        // onOpen async chal kar ise reset na kare. Is dauran send()'s gate
        // (`!authed && ...`) galat tarah pass ho jata aur "join" seedha bhej
        // dia jata — asal loginWithToken/resume se bhi pehle — server isay
        // unauthenticated samajh kar "pehle signup/login karein" bhej deta
        // (chahe user asal mein login ho). Ab authed yahin, turant, naya
        // connection banate hi false kar dete hain — taake beech ka yeh
        // race-window kabhi na khule.
        authed = false
        // App ki pehchaan (version + APK signature) — server purani / modded app ko yahin rok deta hai (AppGate.kt)
        val request = Request.Builder().url(WS_URL).apply { AppGate.headers("/ws").forEach { (k, v) -> header(k, v) } }.build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (gen != socketGen) { webSocket.cancel(); return }
                AppGate.noteServerDate(response.header("Date")) // signed token ke liye server ka waqt
                if (AppGate.block?.kind != "tampered") AppGate.block = null // jud gaye = koi rok nahi (badli hui app ki rok nahi hat-ti)
                retryAttempt = 0
                lastDownMs = if (downSince > 0L) System.currentTimeMillis() - downSince else 0L
                downSince = 0L
                mainHandler.removeCallbacks(retryTask)
                _state.value = ConnState.CONNECTED
                lastRxAt = System.currentTimeMillis()
                mainHandler.removeCallbacks(heartbeatTask)
                mainHandler.postDelayed(heartbeatTask, HEARTBEAT_MS)
                authed = false
                // Har (re)connection par bekend ek NAYA connection object samajhta hai —
                // is par khud-b-khud authenticated nahi hota, chahe hamare paas pehle se
                // valid auth_token kyun na ho. Pehle sirf mid-game "resume" hota tha, is
                // liye agar connection kisi aur waqt (game ke bahar, jaise matching screen
                // par jaane se pehle) reconnect hoti to naya connection UN-authenticated
                // reh jata aur agli request (jaise "join") par "pehle signup ya login
                // karein" error aata — chahe user asal mein login hi kyun na ho. Ab agar
                // active game hai to "resume", warna (per session token maujood ho to)
                // "loginWithToken" — dono cases mein naya connection turant re-authenticate
                // ho jata hai. Baaki koi bhi queued message (jaise "join") send()'s
                // authed-gate ki wajah se yahan turant nahi jata — "auth" mil te hi
                // flushPending() khud bhej degi.
                val token = authToken
                if (token != null) {
                    val type = if (inGame) "resume" else "loginWithToken"
                    webSocket.send(JSONObject().put("type", type).put("auth_token", token).toString())
                } else {
                    // Koi saved token hi nahi — matlab login/signup screen khud
                    // "login"/"signup" bhejegi (dono bootstrap types hain, seedha
                    // ja sakti hain), baaki kuch bhejne ki zaroorat nahi.
                }
                notify(ServerMessage.ConnectionOpened)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (gen != socketGen) return
                lastRxAt = System.currentTimeMillis()
                if (text.length < 40 && text.contains("\"pong\"")) onPong()
                parse(text)?.let { notify(it) }
            }

            // Server ne close frame bheja — jawab dena zaroori hai, warna onClosed kabhi nahi aata aur socket "zinda" dikhta rehta.
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e("BackendClient", "ws failure: ${t.message}")
                // Phone ka waqt ghalat tha (token purana / aage ka): server ka waqt le lo — agli koshish theek token ke saath
                response?.header("X-Server-Time")?.toLongOrNull()?.let { AppGate.noteServerTimeMs(it) }
                    ?: AppGate.noteServerDate(response?.header("Date"))
                // Server ne app hi rok di (purani app / modded APK): dialog dikhao, baar baar jodne ki koshish mat karo
                if (response != null && AppGate.onHandshakeFail(
                        response.code, response.header("X-App-Block"), response.header("X-App-Block-Msg"), response.header("X-App-Block-Url")
                    )
                ) {
                    synchronized(socketLock) {
                        if (gen != socketGen) return
                        socket = null
                    }
                    _state.value = ConnState.DISCONNECTED
                    ClientCache.clearInFlight()
                    mainHandler.removeCallbacks(retryTask)
                    mainHandler.postDelayed(retryTask, 60_000L) // admin ne rok hata di ho to minute baad khud jud jaye
                    return
                }
                synchronized(socketLock) {
                    if (gen != socketGen) return
                    socket = null
                }
                _state.value = ConnState.DISCONNECTED
                ClientCache.clearInFlight() // raste mein padi requests mar gayin
                inParty = false; partySeated = false // server connection ke sath party room bhi chhoot jata hai
                notify(ServerMessage.ConnectionClosed(t.message ?: "connection failed"))
                noteDown()
                scheduleReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                synchronized(socketLock) {
                    if (gen != socketGen) return
                    socket = null
                }
                _state.value = ConnState.DISCONNECTED
                ClientCache.clearInFlight() // raste mein padi requests mar gayin
                inParty = false; partySeated = false // server connection ke sath party room bhi chhoot jata hai
                notify(ServerMessage.ConnectionClosed(reason))
                noteDown()
                scheduleReconnect()
            }
        })
        }
    }

    // authed — true sirf jab is (current) connection par "auth" mil chuka ho.
    // Naya connection open hote hi false ho jata hai jab tak resume/loginWithToken
    // ka jawab na aa jaye — is dauran koi bhi doosra message (jaise "join")
    // bheja gaya to seedha nahi jata, balke isi tarah queue ho jata hai jaise
    // socket band ho — taake kabhi bhi "pehle signup ya login karein" na aaye
    // jab user asal mein login hi ho.
    @Volatile private var authed = false

    // Login se pehle bhi seedha bhejo (Google Play Integrity ka token — server isi ke baad login chalata hai)
    fun sendNow(json: JSONObject) {
        synchronized(socketLock) { socket }?.send(json.toString())
    }
    val isAuthed: Boolean get() = authed
    private val authBootstrapTypes = setOf("login", "signup", "resume", "loginWithToken", "resetPassword", "requestPasswordReset", "requestSignupOtp", "socialLogin")

    private fun send(obj: JSONObject) {
        ensureConnected()
        val ws = socket
        val type = obj.optString("type")
        if (ws == null || (!authed && type !in authBootstrapTypes)) {
            synchronized(pending) { pending.add(obj) }
        } else {
            ws.send(obj.toString())
        }
    }

    // Auth confirm hote hi (parse() ke "auth" case se) jo bhi is dauran queue
    // hui thi (jaise "join"), ab bhej dete hain.
    private fun flushPending() {
        val ws = socket ?: return
        synchronized(pending) {
            pending.forEach { ws.send(it.toString()) }
            pending.clear()
        }
    }

    // Signup se pehle server khud email par 6-digit code bhejta hai (verify bhi server karta hai).
    fun requestSignupOtp(email: String) {
        send(JSONObject().put("type", "requestSignupOtp").put("email", email))
    }

    fun signup(email: String, password: String, otp: String) {
        send(JSONObject().put("type", "signup").put("email", email).put("password", password).put("otp", otp))
    }

    // Forgot Password — server account check karta hai, code email karta hai aur baad mein khud verify karta hai.
    fun requestPasswordReset(email: String) {
        send(JSONObject().put("type", "requestPasswordReset").put("email", email))
    }

    fun login(email: String, password: String) {
        send(JSONObject().put("type", "login").put("email", email).put("password", password))
    }

    // Google (aur baad mein Facebook) login — app ko Firebase se jo ID token mila hai wahi
    // yahan bhejte hain. Server usay khud verify karta hai, jawab mein wahi "auth" aata hai
    // jo email/password login mein aata hai.
    fun socialLogin(firebaseIdToken: String) {
        send(JSONObject().put("type", "socialLogin").put("id_token", firebaseIdToken))
    }

    // Forgot Password — email par pehle app khud (EmailService) OTP bhej kar
    // verify kar chuki hoti hai, phir yeh call bekend par us email ke account
    // ka naya password set kar deta hai. Jawab "auth" hi aata hai (naya
    // session token + coins/diamonds ke sath) — matlab reset hote hi user
    // turant logged-in bhi ho jata hai, dobara login karne ki zaroorat nahi.
    fun resetPassword(email: String, newPassword: String, otp: String) {
        send(JSONObject().put("type", "resetPassword").put("email", email).put("password", newPassword).put("otp", otp))
    }

    fun join(mode: String, bet: Int, players: Int, magic: Boolean) {
        clearOpponentProfileCache()
        send(
            JSONObject()
                .put("type", "join")
                // BUG FIX: LudoMode enum.name UPPERCASE deta hai ("ARROW", "QUICK",
                // "MASTER") lekin backend sirf lowercase ("arrow","quick","master")
                // pehchanta hai — match na hone par backend chup chaap Classic mode
                // laga deta tha, isliye Arrow/Quick/Master ke special rules (jaise
                // arrow-tail par extra roll) kabhi apply hi nahi ho rahe thay.
                .put("mode", mode.lowercase())
                .put("bet", bet)
                .put("players", players)
                .put("magic", magic)
        )
    }

    // ---- Team mode (backend: team.go) ----
    private fun teamBody(type: String, mode: String, bet: Int, magic: Boolean) =
        JSONObject().put("type", type).put("mode", mode.lowercase()).put("bet", bet).put("magic", magic)

    fun teamCreate(mode: String, bet: Int, magic: Boolean) = send(teamBody("team_create", mode, bet, magic))
    fun teamSingle(mode: String, bet: Int, magic: Boolean) {
        clearOpponentProfileCache()
        send(teamBody("team_single", mode, bet, magic))
    }
    fun teamJoin(code: String) = send(JSONObject().put("type", "team_join").put("str", code))
    fun teamInvite(gameId: Long) = send(JSONObject().put("type", "team_invite").put("game_id", gameId))
    fun teamInviteRespond(code: String, accept: Boolean) =
        send(JSONObject().put("type", "team_invite_respond").put("str", code).put("accept", accept))
    fun teamStart() {
        clearOpponentProfileCache()
        send(JSONObject().put("type", "team_start"))
    }
    fun teamLeave() = send(JSONObject().put("type", "team_leave"))
    // Matchmaking search band (premade team ho to lobby bana rehta hai)
    fun teamUnqueue() = send(JSONObject().put("type", "team_unqueue"))

    fun roll() {
        send(JSONObject().put("type", "roll"))
    }

    fun move(token: Int, value: Int = 0) {
        send(JSONObject().put("type", "move").put("token", token).put("value", value))
    }

    fun buyExtraRoll() {
        send(JSONObject().put("type", "buyExtraRoll"))
    }

    // Live voice: mic ka ek frame (binary). Sirf tab bhejta hai jab connection login ho chuka ho
    // aur game room mein hon; warna chupchap drop (server bhi room ke bahar ki awaz drop karta hai).
    fun sendVoiceFrame(data: ByteArray) {
        // Party aur game dono: awaz sirf voice server ke SPEAK socket se jati hai (room / seat / mic ki ijazat woh khud check karta hai).
        // Socket juda na ho to frame chupchap drop — main /ws par ab awaz nahi bheji jati.
        VoiceSockets.sendFrame(data)
    }

    // In-game chat: text server ko jata hai, wahan se foran room ke doosre players ko.
    // YouTube co-watch: seq aur serverTs server khud set karta hai; permission server par check hoti hai.
    fun sendYt(
        type: String,
        roomId: String,
        videoId: String,
        position: Double,
        autoplay: Boolean,
        title: String = ""
    ) {
        val o = JSONObject()
            .put("type", type)
            .put("room_id", roomId)
            .put("position", position)
            .put("autoplay", autoplay)
        if (videoId.isNotEmpty()) o.put("video_id", videoId)
        if (title.isNotEmpty()) o.put("title", title)
        send(o)
    }

    fun sendChat(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        send(JSONObject().put("type", "chat").put("text", t))
    }

    // Apna mic on/off status doosre players ko batata hai (taake un ki screen par icon sahi dikhe).
    // ---- Party voice room ----
    @Volatile var inParty = false; private set
    @Volatile var partySeated = false; private set

    // ======================================================================
    // CLIENT CACHE GATE (ClientCache.kt) — sirf NON-real-time jawab.
    // TTL ke andar wahi request dobara aaye to server (aur uske peeche Firestore) ko nahi bheji jati: pichla jawab
    // cache se "replay" hota hai (listeners ko wahi ServerMessage milta hai, jaise server ne bheja ho).
    // force = true => cache chhod kar seedha server se (user ke edit / event ke baad).
    // ======================================================================
    private fun cachedRequest(key: String, force: Boolean = false, shared: Boolean = false, build: () -> JSONObject) {
        if (!force) {
            val raw = ClientCache.get(key, shared)
            if (raw != null) { replayCached(raw); return }
            if (ClientCache.inFlight(key)) return // ek jaisi request pehle se raste mein hai — uska jawab sab sunenge
        }
        ClientCache.markSent(key)
        send(build())
    }

    private fun replayCached(raw: String) {
        mainHandler.post { parse(raw, replay = true)?.let { notify(it) } }
    }

    fun partyCreate(name: String = "") {
        send(JSONObject().put("type", "party_create").put("name", name))
    }
    // pin = locked room ka 4-digit password (khali = pehli koshish; server password manga to dialog aata hai)
    fun partyJoin(roomId: String, pin: String = "") {
        val o = JSONObject().put("type", "party_join").put("room_id", roomId)
        if (pin.isNotEmpty()) o.put("str", pin)
        send(o)
    }
    // ---- Room Lock (owner): sab kuch server check karta hai ----
    fun partyLockInfo() { send(JSONObject().put("type", "party_lock").put("field", "info")) }
    fun partyLockBuy() { send(JSONObject().put("type", "party_lock").put("field", "buy")) }
    fun partyLockSet(pin: String) { send(JSONObject().put("type", "party_lock").put("field", "set").put("str", pin)) }
    fun partyLockToggle(on: Boolean) { send(JSONObject().put("type", "party_lock").put("field", "toggle").put("flag", on)) }
    fun partyList() {
        send(JSONObject().put("type", "party_list"))
    }
    // seat 0..4 = us seat par baitho, -1 = seat chhodo
    fun partySeat(seat: Int) {
        send(JSONObject().put("type", "party_seat").put("seat", seat))
    }
    // Owner/admin: khali mic seat lock (true) / unlock (false)
    fun partySeatLock(seat: Int, lock: Boolean) {
        send(JSONObject().put("type", "party_seat_lock").put("seat", seat).put("flag", lock))
    }
    // Owner/admin: room ke kisi user ko mic par bulao
    fun partyInvite(seat: Int, gameId: Long) {
        send(JSONObject().put("type", "party_invite").put("seat", seat).put("game_id", gameId))
    }
    // Owner/admin: "Set Role" — room ke kisi user ko member (club) banne ki invitation bhejo (bhejna free)
    fun partyMemberInvite(gameId: Long) {
        send(JSONObject().put("type", "party_member_invite").put("game_id", gameId))
    }
    // ---- Room panel / settings (party.go) ----
    fun partyInfo() {
        send(JSONObject().put("type", "party_info"))
    }
    fun partyAdminStr(field: String, value: String) {
        send(JSONObject().put("type", "party_admin").put("field", field).put("str", value))
    }
    fun partyAdminAmount(field: String, amount: Long) {
        send(JSONObject().put("type", "party_admin").put("field", field).put("amount", amount))
    }
    fun partyAdminFlag(field: String, on: Boolean) {
        send(JSONObject().put("type", "party_admin").put("field", field).put("flag", on))
    }
    fun partyAdminWords(words: List<String>) {
        send(JSONObject().put("type", "party_admin").put("field", "keywords").put("words", org.json.JSONArray(words)))
    }
    fun partyAdminGame(field: String, gameId: Long) {
        send(JSONObject().put("type", "party_admin").put("field", field).put("game_id", gameId))
    }
    // Kick: duration "2h" (2 ghante) ya "1y" (1 saal) — server room se nikal deta hai aur itni der entry band.
    // Mic Settings: 5 ya 10 mic (10 sirf tab jab room ke liye available ho — server bhi check karta hai)
    fun partySetSeatMode(seats: Int) = partyAdminAmount("seat_mode", seats.toLong())
    fun partySetTeamMode(on: Boolean) = partyAdminAmount("team_mode", if (on) 1L else 0L)

    // Room ki apni DP: pehle uploadAvatar() se hosted URL lo, phir yeh (sirf owner). Khali = owner ki DP par wapas.
    fun partyRoomAvatar(url: String) = partyAdminStr("room_avatar", url)

    // Seat par baithe ho to apna mic on/off sab ko batao (seat ka icon badalta hai)
    fun partyMic(on: Boolean) {
        send(JSONObject().put("type", "party_mic").put("flag", on))
    }

    // Seat par baithe ho aur phone ka music room ko sunwa rahe ho / band kiya — baqi sab ki screen par
    // meri profile se music-notes nikalne ke liye.
    fun partyMusic(on: Boolean) {
        send(JSONObject().put("type", "party_music").put("flag", on))
    }

    fun partyKick(gameId: Long, duration: String) {
        send(JSONObject().put("type", "party_admin").put("field", "kick").put("game_id", gameId).put("str", duration))
    }
    // Ban / Unban: banned banda mic par nahi aa sakta aur friend add nahi kar/ho sakta (server rule).
    fun partyBan(gameId: Long, ban: Boolean) {
        send(JSONObject().put("type", "party_admin").put("field", if (ban) "ban" else "unban").put("game_id", gameId))
    }
    // field = "join" | "leave" (club membership)
    fun partyMember(field: String) {
        send(JSONObject().put("type", "party_member").put("field", field))
    }
    // field = "post" (str = text) | "delete" (str = moment id)
    fun partyMoment(field: String, str: String) {
        send(JSONObject().put("type", "party_moment").put("field", field).put("str", str))
    }
    // Sticker bhejo: id "s001".."s144" (assets/stickers/). Server room ke sab ko "party_sticker" bhejta hai.
    // Room Clock: sirf owner/admin (server check karta hai). Sab ko "party_clock" jata hai.
    fun partyClockSet(mode: String, value: Int, total: Int, on: Boolean) {
        send(JSONObject().put("type", "party_clock").put("text", "set").put("mode", mode).put("value", value).put("count", total).put("on", on))
    }
    fun partyClockClose() {
        send(JSONObject().put("type", "party_clock").put("text", "close"))
    }
    // Lucky Draw: sirf owner/admin chalate hain (server check). Result server chunta hai; sab ko "party_lucky" jata hai.
    fun partyLuckyStart(mode: String, count: Int) {
        send(JSONObject().put("type", "party_lucky").put("text", "start").put("mode", mode).put("value", count))
    }
    fun partyLuckyClose() {
        send(JSONObject().put("type", "party_lucky").put("text", "close"))
    }
    // Owner/admin ne chat saaf ki -> server room ke sab phones se chat saaf karwata hai.
    fun partyChatClear() {
        send(JSONObject().put("type", "party_chat_clear"))
    }
    // Mic emoji bhejo (assets/emoji/<id>.gif). Sirf mic seat par baithe user ke liye; server room ke sab ko "party_emoji" bhejta hai.
    fun partyEmoji(id: String) {
        send(JSONObject().put("type", "party_emoji").put("text", id))
    }
    // Royal animation (kind = "entry" | "takemic", level 3..5) ki ijazat maango (check server karta hai) — jawab ServerMessage.RoyalFx (ok = true)
    fun royalFx(kind: String, level: Int) {
        send(JSONObject().put("type", "royal_fx").put("text", kind).put("seat", level))
    }
    fun partySticker(id: String, count: Int = 1) {
        send(JSONObject().put("type", "party_sticker").put("text", id).put("count", count))
    }
    // PAID gift: toGameId = jis ko dena hai (apne aap ko bhi bhej sakte hain). Price/balance sab server dekhta hai.
    // all = true: "Everyone" gift ka hissa (PK Battle ke points mein nahi ginta)
    fun partyGift(id: String, count: Int, toGameId: Long, all: Boolean = false) {
        val o = JSONObject().put("type", "party_gift").put("text", id).put("count", count).put("game_id", toGameId)
        if (all) o.put("all", true)
        send(o)
    }
    // PK Battle: sirf owner/admin (server check karta hai). durSec = 300 (5 min) ya 600 (10 min); withHost = seat 8 Host ki.
    fun partyPkStart(durSec: Int, withHost: Boolean) {
        send(JSONObject().put("type", "party_pk").put("text", "start").put("value", durSec).put("on", withHost))
    }
    // Gift Scoring: sirf owner/admin. durSec = 300..3600 (5 min ke hisaab se, 1 ghanta tak). End = band + natija saaf.
    fun partyGsStart(durSec: Int) {
        send(JSONObject().put("type", "party_gs").put("text", "start").put("value", durSec))
    }
    fun partyGsEnd() {
        send(JSONObject().put("type", "party_gs").put("text", "end"))
    }
    fun partyPkEnd() {
        send(JSONObject().put("type", "party_pk").put("text", "end"))
    }
    // Server se gift list + asli prices mangao
    fun partyGifts(force: Boolean = false) {
        cachedRequest("party_gifts", force, shared = true) { JSONObject().put("type", "party_gifts") }
    }
    // CDK / Redeem code lagao -> ServerMessage.CdkResult (server cdk.go)
    fun cdkRedeem(code: String) {
        send(JSONObject().put("type", "cdk_redeem").put("text", code.trim()))
    }
    // Royal doosron ko kitna dikhe: -1 asli, 0 chhupao, 1..asli -> ServerMessage.RoyalShow
    fun royalShow(value: Int) {
        send(JSONObject().put("type", "royal_show").put("value", value))
    }
    fun royalShowGet() {
        send(JSONObject().put("type", "royal_show_get"))
    }
    // Royal Gallery: kisi ki photos mango (0 = apni) -> ServerMessage.Gallery
    fun galleryGet(gameId: Long) {
        send(JSONObject().put("type", "gallery_get").put("game_id", gameId))
    }
    // Apni gallery save (tarteeb bhi yahi); photos pehle uploadAvatar(kind = "gallery") se
    fun gallerySet(items: List<String>) {
        val arr = org.json.JSONArray()
        items.forEach { arr.put(it) }
        send(JSONObject().put("type", "gallery_set").put("words", arr))
    }
    // ---- Room Activity ----
    fun roomActSet(title: String, text: String, image: String, hours: Int) =
        send(JSONObject().put("type", "room_act_set").put("name", title).put("text", text).put("avatar", image).put("value", hours))
    fun roomActDel() = send(JSONObject().put("type", "room_act_del"))
    fun roomActGet() = send(JSONObject().put("type", "room_act_get"))

    // ---- Settings popup ----
    fun settingsInfo() = send(JSONObject().put("type", "settings_info"))
    fun privacySet(key: String, on: Boolean) = send(JSONObject().put("type", "privacy_set").put("text", key).put("flag", on))
    fun mailList() = send(JSONObject().put("type", "mail_list"))
    fun mailClaim(id: String) = send(JSONObject().put("type", "mail_claim").put("text", id))
    fun mailRead(id: String) = send(JSONObject().put("type", "mail_read").put("text", id))
    // Mail ki unread ginti (Settings ke Mail par laal nishan) — server mail_badge / settings_info se
    var mailUnread by androidx.compose.runtime.mutableStateOf(0)

    // Network Test: server tak ka asal waqt (ms) — {"type":"ping"} bhej kar {"type":"pong"} ka intezaar. -1 = jawab nahi aaya.
    private val pongWaiters = java.util.concurrent.CopyOnWriteArrayList<(Long) -> Unit>()
    @Volatile private var pingSentAt = 0L
    fun measurePing(cb: (Long) -> Unit) {
        val ws = synchronized(socketLock) { socket }
        if (ws == null || _state.value != ConnState.CONNECTED) { cb(-1L); return }
        pongWaiters.add(cb)
        pingSentAt = android.os.SystemClock.elapsedRealtime()
        ws.send("{\"type\":\"ping\"}")
        mainHandler.postDelayed({ if (pongWaiters.remove(cb)) cb(-1L) }, 5000L)
    }
    private fun onPong() {
        if (pongWaiters.isEmpty()) return
        val ms = android.os.SystemClock.elapsedRealtime() - pingSentAt
        val list = ArrayList(pongWaiters); pongWaiters.clear()
        mainHandler.post { list.forEach { runCatching { it(ms) } } }
    }

    // Backpack (CDK se mile gifts) ki list -> ServerMessage.Bag
    fun bagList() {
        send(JSONObject().put("type", "bag_list"))
    }
    // Backpack se gift bhejo (diamonds nahi katte, bag se nikalta hai)
    fun partyGiftBag(id: String, count: Int, toGameId: Long, all: Boolean = false) {
        val o = JSONObject().put("type", "party_gift_bag").put("text", id).put("count", count).put("game_id", toGameId)
        if (all) o.put("all", true)
        send(o)
    }
    // Kisi user (Game ID) ko ab tak mile gifts mangao -> ServerMessage.PartyUserGifts
    // Room ko ooncha type (0..5) par le jao — us type ke diamonds katte hain (sirf room owner)
    fun partyUpgrade(tier: Int) {
        send(JSONObject().put("type", "party_upgrade").put("count", tier))
    }
    // Room Themes: list mangao / kharido (diamonds server katta hai) / lagao ("" = default background)
    fun partyThemes() { send(JSONObject().put("type", "party_themes")) }
    fun partyThemeBuy(id: String) { send(JSONObject().put("type", "party_theme_buy").put("text", id)) }
    fun partyThemeSet(id: String) { send(JSONObject().put("type", "party_theme_set").put("text", id)) }
    // Events screen: state mangao / reward lo (daily | chest | level | vip_buy | vip_bonus | task:<id>)
    // Shop: packs / VIP ki list, order dena, apne orders
    fun shopGet() {
        send(JSONObject().put("type", "shop_get"))
    }

    // Apni Profile page: level / XP / Ludo wins (server: profile_stats.go)
    // League (server: league.go)
    fun leagueInfo(force: Boolean = false) {
        cachedRequest("league_info", force) { JSONObject().put("type", "league_info") }
    }
    fun leagueList(league: Int, force: Boolean = false) {
        cachedRequest("league_list:$league", force) { JSONObject().put("type", "league_list").put("amount", league) }
    }

    fun myProfileStats(force: Boolean = false) {
        cachedRequest("my_profile_stats", force) { JSONObject().put("type", "my_profile_stats") }
    }

    // ---- Profile frames (server: frames.go) ----
    fun framesGet(force: Boolean = false) {
        cachedRequest("frames_get", force) { JSONObject().put("type", "frames_get") }
    }

    // id = frame ID; "" ya "1" = Classic (koi frame nahi)
    fun frameUse(id: String) {
        ClientCache.onFrameChanged() // purana frames / profile / card cache foran hatao (server frames_state wapis bhejta hai)
        send(JSONObject().put("type", "frame_use").put("text", id))
    }

    // ---- Entry Effects (server: entryfx.go) ----
    fun entryFxGet() {
        send(JSONObject().put("type", "entryfx_get"))
    }

    // id = effect id; "" = default (apne Royal level ki patti)
    fun entryFxUse(id: String) {
        send(JSONObject().put("type", "entryfx_use").put("text", id))
    }

    // ---- Coming soon items: diamonds se khareed kar lagao (server: soon_items.go) ----
    fun soonGet() {
        send(JSONObject().put("type", "soon_get"))
    }

    // Ludo Skin: tukde / khule skins (skins.go) aur 20 tukde par unlock
    fun skinsGet() {
        send(JSONObject().put("type", "skins_get"))
    }

    fun skinsUnlock(id: String) {
        send(JSONObject().put("type", "skins_unlock").put("text", id))
    }

    // Dice skin game mein lagao ("" = Classic). Server sirf OWNED skin lagne deta hai.
    fun skinsEquip(id: String) {
        send(JSONObject().put("type", "skins_equip").put("text", id))
    }

    fun soonBuy(id: String) {
        ClientCache.onFrameChanged()
        SoonStore.busy = id
        send(JSONObject().put("type", "soon_buy").put("text", id))
    }

    // text = item id (lagao) ya "off:fx" / "off:card" / "off:vehicle" (utaar do)
    fun soonUse(text: String) {
        ClientCache.onFrameChanged()
        send(JSONObject().put("type", "soon_use").put("text", text))
    }

    fun frameBuy(id: String) {
        ClientCache.onFrameChanged()
        send(JSONObject().put("type", "frame_buy").put("text", id))
    }

    fun shopOrder(itemId: String, note: String) {
        send(JSONObject().put("type", "shop_order").put("text", itemId).put("query", note))
    }

    fun shopOrders() {
        send(JSONObject().put("type", "shop_orders"))
    }

    // ---- Google Play Billing (server: billing.go) ----
    // Play se mili purchase ka token server ko bhejo; server Google se verify karke coins / diamonds deta hai.
    // Server ok bole tabhi app purchase consume karti hai (warna Google 3 din mein refund kar deta hai).
    fun billingVerify(productId: String, purchaseToken: String, orderId: String) {
        send(JSONObject().put("type", "billing_verify").put("product_id", productId)
            .put("purchase_token", purchaseToken).put("order_id", orderId))
    }
    fun billingReceipts() {
        send(JSONObject().put("type", "billing_receipts"))
    }

    // ---- Magic Card (server: party_magic.go) ----
    fun magicList() {
        send(JSONObject().put("type", "magic_list"))
    }
    // cardId = jaise "m001"; toGameId = jis user ki mic seat par lagana hai
    fun magicUse(cardId: String, toGameId: Long) {
        send(JSONObject().put("type", "magic_use").put("text", cardId).put("game_id", toGameId))
    }

    fun eventsGet() {
        send(JSONObject().put("type", "events_get"))
    }

    fun eventsClaim(action: String) {
        ClientCache.invalidate("my_profile_stats") // XP / level badal sakta hai
        send(JSONObject().put("type", "events_claim").put("text", action))
    }

    // Trophy record mangao ("24h" ya "7d") -> ServerMessage.PartyTrophy
    fun partyTrophy(mode: String, force: Boolean = false) {
        cachedRequest("party_trophy:$mode", force) { JSONObject().put("type", "party_trophy").put("text", mode) }
    }
    fun partyUserGifts(gameId: Long, force: Boolean = false) {
        if (gameId != 0L) cachedRequest("party_user_gifts:$gameId", force) { JSONObject().put("type", "party_user_gifts").put("game_id", gameId) }
    }
    fun partyUserCard(gameId: Long, force: Boolean = false) {
        if (gameId != 0L) cachedRequest("party_user_card:$gameId", force) { JSONObject().put("type", "party_user_card").put("game_id", gameId) }
    }
    fun userProfile(gameId: Long, force: Boolean = false) {
        if (gameId != 0L) cachedRequest("user_profile:$gameId", force) { JSONObject().put("type", "user_profile").put("game_id", gameId) }
    }
    fun partyChat(text: String, replyName: String = "", replyText: String = "", replyGid: Long = 0L) {
        val t = text.trim()
        if (t.isEmpty()) return
        val o = JSONObject().put("type", "party_chat").put("text", t)
        if (replyText.isNotBlank()) o.put("reply_name", replyName).put("reply_text", replyText).put("reply_gid", replyGid)
        send(o)
    }
    // Room chat mein photo (sirf Baron VIP — server bhi check karta hai). url = uploadAvatar() se mila https link.
    fun partyPhoto(url: String) {
        if (url.isBlank()) return
        send(JSONObject().put("type", "party_photo").put("text", url))
    }
    // Search screen / user profile: numeric Game ID se user (+ uska room) dhoondo -> ServerMessage.UserSearch
    // Mila hua (60 sec) aur "nahi mila" (5 min) dono cache hote hain.
    fun searchUser(query: String, force: Boolean = false) {
        val q = query.trim()
        cachedRequest("search_user:${q.lowercase()}", force) { JSONObject().put("type", "search_user").put("query", q) }
    }

    // ---- Friends + DM (backend friends.go) ----
    // Add Friend: samne wale ko request jati hai -> ServerMessage.FriendResult (action="request")
    fun sendFriendRequest(gameId: Long) {
        send(JSONObject().put("type", "friend_request").put("game_id", gameId))
    }

    // Aayi hui request par Accept (true) / Reject (false) -> FriendResult (action="respond")
    fun respondFriend(gameId: Long, accept: Boolean) {
        send(JSONObject().put("type", "friend_respond").put("game_id", gameId).put("accept", accept))
    }

    // Friend list ka jawab replay NAHI hota (unread / online server-truth hain, FriendsStore push events se live rehta hai).
    // Sirf gate: pichle 2 min mein list aa chuki ho (aur koi friend event / naya connection na aaya ho) ya ek request
    // raste mein ho to dobara nahi maangte. Friend event / delete / accept par force = true.
    // Dost ka chalta hua Ludo game dekhna (Social > Watch). Backend: game_watch (spectator) — jawab nahi ya error aaye to Err toast.
    fun watchFriendGame(friendGameId: Long, watchId: String) {
        send(JSONObject().put("type", "game_watch").put("game_id", friendGameId).put("watch_id", watchId))
    }
    fun requestFriendList(force: Boolean = false) {
        if (!force && (ClientCache.friendListFresh() || ClientCache.inFlight("friend_list"))) return
        ClientCache.markSent("friend_list")
        send(JSONObject().put("type", "friend_list"))
    }

    // Dost ko delete (unfriend) -> FriendResult (action="delete")
    fun friendDelete(gameId: Long) {
        send(JSONObject().put("type", "friend_delete").put("game_id", gameId))
    }

    // User ko report -> FriendResult (action="report")
    // message = room chat ke jis message ki report ho rahi hai (khali = sirf user ki report)
    fun reportUser(gameId: Long, reason: String, message: String = "") {
        val o = JSONObject().put("type", "user_report").put("game_id", gameId).put("str", reason)
        if (message.isNotBlank()) o.put("text", message.take(300))
        send(o)
    }

    // Dost ko chhota gift (diamond): paisa server katta hai, jawab "dm_gift_ok" (ya error "dm_result") aata hai.
    fun sendDmGift(gameId: Long, giftId: String) {
        if (gameId == 0L || giftId.isBlank()) return
        send(JSONObject().put("type", "dm_gift").put("game_id", gameId).put("text", giftId))
    }

    fun sendDm(gameId: Long, text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        send(JSONObject().put("type", "dm_send").put("game_id", gameId).put("text", t))
    }

    // App ne jo config keys (icons / items) istemal ki — admin panel ke "Naye items" ke liye.
    fun reportSeenKeys(keys: List<String>) {
        send(JSONObject().put("type", "cfg_seen").put("keys", JSONArray(keys)))
    }

    // Chat khul gayi / padh li — server is dost ka unread 0 kar deta hai (red badge hat jata hai).
    fun dmRead(gameId: Long) {
        send(JSONObject().put("type", "dm_read").put("game_id", gameId))
    }

    fun requestDmHistory(gameId: Long) {
        send(JSONObject().put("type", "dm_history").put("game_id", gameId))
    }
    fun partyLeave() {
        inParty = false
        partySeated = false
        partyRoomId = null
        partyWantedSeat = -1
        mainHandler.removeCallbacks(partyGiveUpTask)
        VoiceSockets.leaveRoom()
        send(JSONObject().put("type", "party_leave"))
    }

    fun sendMicState(on: Boolean) {
        send(JSONObject().put("type", "mic").put("on", on))
    }

    // Dost ki game dekhna band (spectator screen se nikalte waqt) — game/coins par koi asar nahi.
    fun watchLeave() {
        currentMatch = null
        send(JSONObject().put("type", "game_watch_leave"))
    }

    fun leaveRoom() {
        inGame = false
        currentMatch = null
        VoiceSockets.leaveRoom()
        ClientCache.onGameFinished() // wins / XP / league coins badal chuke
        send(JSONObject().put("type", "leave"))
    }

    // App background gayi — game chal rahi ho to server ko batao (woh is seat par auto-play chala deta hai).
    fun sendAway() {
        if (!inGame || !authed) return
        socket?.send(JSONObject().put("type", "away").toString())
    }

    // Player ne screen tap kar ke auto hata diya — ab khud khelega.
    fun sendAutoOff() {
        if (!inGame) return
        send(JSONObject().put("type", "autoOff"))
    }

    fun onAppBackground() {
        appForeground = false
        backgroundedAt = System.currentTimeMillis()
        sendAway()
    }

    // Android ne background mein app ko (process) band kar diya ho to wapas kholne par navigation seedha pichli screen (Home) par
    // aata hai, lekin memory ka login (authToken, coins...) khali hota hai — isi se coins 0 par atke rehte the aur reconnect ke baad
    // bhi login nahi hota tha. Yahan phone mein saved session wapas memory mein rakh dete hain (MainActivity, restore hone par):
    // phir connection khulte hi loginWithToken khud chalta hai aur server se asli coins / diamonds aa jate hain.
    fun restoreSession(context: android.content.Context) {
        if (authToken != null) return
        val ctx = context.applicationContext
        val token = SessionStore.getToken(ctx) ?: return
        authToken = token
        playerId = SessionStore.getPlayerId(ctx)
        gameId = SessionStore.getGameId(ctx)
        coins = SessionStore.getCoins(ctx)
        diamonds = SessionStore.getDiamonds(ctx)
        myName = SessionStore.getName(ctx)
        myAvatar = SessionStore.getAvatar(ctx)
        ClientCache.init(ctx)
        ClientCache.bind(gameId) // is ID ka disk cache (auth se pehle bhi pehla paint foran)
    }

    // App wapis aayi: connection mara hua ho to turant naya kholo (server seat wapis de deta hai).
    fun onAppForeground() {
        // Background se wapas aate hi crash na ho: reconnect / voice-kick / shopGet mein
        // kuch bhi phanse to app band na ho — sirf log karo, connection retry khud sambhal lega.
        // (User ne bola: background se wapas aane par "Close app" crash aata hai.)
        try {
            appForeground = true
            lastForegroundAt = System.currentTimeMillis()
            retryAttempt = 0
            val now = System.currentTimeMillis()
            val stale = now - lastRxAt > 20_000
            // Der (10 sec+) background rehne ke baad socket andar se mara hua (zombie) ho sakta hai jabke state "CONNECTED" dikhti hai —
            // aisa ho aur kuch sunai na diya ho to bhi naya connection + re-login karo.
            val longAway = backgroundedAt > 0L && now - backgroundedAt > 10_000
            if (_state.value != ConnState.CONNECTED || ((inGame || longAway) && stale)) reconnect() else ensureConnected()
            // Der background rehne ke baad voice sockets bhi mare hue ho sakte hain — foran naye.
            if (backgroundedAt > 0L && now - backgroundedAt > 5_000) VoiceSockets.kick()
            backgroundedAt = 0L
            // App wapas aate hi Royal level dobara mangwao — band / background ke dauran khula level foran Congratulations dikhaye
            if (authed && _state.value == ConnState.CONNECTED) shopGet()
        } catch (e: Exception) {
            android.util.Log.w("BackendClient", "onAppForeground failed (no crash): ${e.message}")
            backgroundedAt = 0L
            // Connection retry loop khud dobara koshish karega
            try { ensureConnected() } catch (_: Exception) { }
        }
    }

    // Phone ka net wapis aaya.
    fun onNetworkBack() {
        retryAttempt = 0
        if (_state.value != ConnState.CONNECTED) reconnect()
        VoiceSockets.kickIfDown()
    }

    // Default network badal gaya (WiFi <-> mobile data): purane network par bana socket pakka mara hua hai.
    fun onNetworkSwitched() {
        reconnect()
        VoiceSockets.kick()
    }

    // Net chala gaya: ping ka intezaar kiye bagair socket foran gira do (state DISCONNECTED, retry backoff se).
    fun onNetworkLost() {
        var hadSocket = false
        synchronized(socketLock) {
            if (socket != null) {
                hadSocket = true
                socketGen++
                socket?.cancel()
                socket = null
            }
        }
        if (!hadSocket) return
        _state.value = ConnState.DISCONNECTED
        inParty = false; partySeated = false
        notify(ServerMessage.ConnectionClosed("network lost"))
        noteDown()
        scheduleReconnect()
    }

    // reconnect() — user "Connect" button tap kare (network wapis check karne
    // ke liye) ya app khud dobara koshish karna chahe. Purana dead socket hata
    // kar naya connection kholta hai — onOpen() khud "resume" bhej dega
    // (inGame abhi tak true hai to).
    fun reconnect() {
        retryAttempt = 0
        mainHandler.removeCallbacks(retryTask)
        synchronized(socketLock) {
            socketGen++
            socket?.cancel()
            socket = null
        }
        ensureConnected()
    }

    // autoLogin() — app khulte hi (koi active game nahi, sirf pehle se saved
    // session token) khud-b-khud login karta hai. "resume" se alag hai (wo
    // sirf mid-game disconnect ke liye kaam karta hai) — bekend par isi ke
    // liye naya "loginWithToken" message type hai. Callback ek hi dafa,
    // Auth ya Err milte hi, chalta hai.
    fun autoLogin(authToken: String, onResult: (success: Boolean, message: String?) -> Unit) {
        var responded = false
        lateinit var listener: ServerListener
        listener = { msg ->
            if (!responded) {
                when (msg) {
                    is ServerMessage.Auth -> { responded = true; removeListener(listener); onResult(true, null) }
                    is ServerMessage.Err -> { responded = true; removeListener(listener); onResult(false, msg.message) }
                    is ServerMessage.ConnectionClosed -> {
                        // connect hi na ho saka — timeout se pehle hi bata dete hain
                        responded = true; removeListener(listener); onResult(false, msg.reason)
                    }
                    else -> {}
                }
            }
        }
        addListener(listener)
        send(JSONObject().put("type", "loginWithToken").put("auth_token", authToken))
        // Safety-net — server kabhi jawab hi na de to hamesha ke liye latka na rahe.
        mainHandler.postDelayed({
            if (!responded) { responded = true; removeListener(listener); onResult(false, "timeout") }
        }, 10000)
    }

    // Naam/avatar badalne ke liye — avatar hamesha pehle uploadAvatar() se mile
    // hosted URL ke sath bhejna hai, kabhi bhi local file path/base64 nahi.
    // Optimistically apni local copy (myName/myAvatar) bhi turant update kar
    // dete hain, taake apni hi screen par turant naya naam/photo dikhe.
    // bio / gender / flag optional hain (player card mein dusre players ko yehi dikhta hai) —
    // null ya khali = server par badla nahi jata.
    fun updateProfile(
        name: String, avatar: String,
        bio: String? = null, gender: String? = null,
        flagName: String? = null, flagIcon: String? = null
    ) {
        // Official ki restriction: DP band hai — local purani DP server ko mat bhejo (server mana kar deta hai)
        val avatarToSend = if (dpDisabled) "" else avatar
        myName = name
        myAvatar = avatarToSend
        ClientCache.onProfileEdited() // apni cached profile / card / league row purani — foran hatao
        val m = JSONObject().put("type", "updateProfile").put("name", name).put("avatar", avatarToSend)
        if (bio != null) m.put("bio", bio)
        if (!gender.isNullOrBlank()) m.put("gender", gender)
        if (!flagName.isNullOrBlank()) m.put("flag_name", flagName).put("flag_icon", flagIcon ?: "")
        send(m)
        // Update ke BAAD apna card dobara (server ek hi connection par order se chalata hai) — gender / badge foran taaza
        if (gameId != 0L) partyUserCard(gameId, force = true)
    }

    // Game ke andar kisi player (color = "red"/"green"/...) ki DP par tap — uska card maango.
    fun getProfile(color: String) {
        send(JSONObject().put("type", "getProfile").put("color", color))
    }

    // Profile photo upload — README ke mutabiq POST /avatar?token=<auth_token>,
    // body = raw image bytes, Content-Type: image/jpeg|png|webp, max 3MB.
    // Response: {"url": "https://.../avatars/xxx.jpg"} — yehi URL phir
    // updateProfile() mein bheja jata hai. Kabhi bhi base64/data-URI nahi bhejte.
    // Callback hamesha main thread par aata hai.
    // kind = "chat": room chat ki photo — server imgbb par 24 ghante baad khud mita deta hai (MongoDB mein kabhi nahi)
    fun uploadAvatar(bytes: ByteArray, mimeType: String, kind: String = "", onResult: (url: String?, error: String?) -> Unit) {
        val token = authToken
        if (token == null) {
            mainHandler.post { onResult(null, "Login required") }
            return
        }
        val url = "$HTTP_BASE/avatar?token=$token" + (if (kind.isNotEmpty()) "&kind=$kind" else "")
        val body = bytes.toRequestBody(mimeType.toMediaTypeOrNull())
        // har koshish par naya signed token (ek token sirf ek dafa chalta hai — app_token.go)
        fun request() = Request.Builder().url(url).post(body).header("Content-Type", mimeType)
            .apply { AppGate.headers("/avatar").forEach { (k, v) -> header(k, v) } }.build()
        // Photo: server 50 second ke andar jawab de deta hai (storage.go) — app 60s intezar karti hai.
        // Video DP mein server ko convert karne ka waqt chahiye — us ka timeout lamba.
        val isVideoUp = mimeType.startsWith("video/")
        val uploadClient = client.newBuilder()
            .writeTimeout(60, TimeUnit.SECONDS)
            .readTimeout(if (isVideoUp) 120L else 60L, TimeUnit.SECONDS)
            .callTimeout(if (isVideoUp) 180L else 75L, TimeUnit.SECONDS)
            .build()
        // Photo server thori der busy ho (network / 5xx) to app khud 2 dafa aur koshish karti hai (1.5s, 4s baad) —
        // user ko "server busy" tab hi dikhta hai jab teeno fail hon. 4xx (GIF Royal 3 se, photo bari) par dobara nahi.
        val waits = longArrayOf(1500L, 4000L)
        fun attempt(n: Int) {
            uploadClient.newCall(request()).enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: IOException) {
                    // Timeout (server ne waqt par jawab nahi diya): dobara bhejna bekar — pehle isi se DP minton tak "upload" par ruki rehti thi
                    val timedOut = e is java.io.InterruptedIOException
                    if (!timedOut && n < waits.size) { mainHandler.postDelayed({ attempt(n + 1) }, waits[n]); return }
                    mainHandler.post {
                        onResult(null, if (timedOut) "The photo server is slow right now. Please try again in a minute."
                        else "Couldn't upload the photo. Check your internet and try again.")
                    }
                }

                override fun onResponse(call: okhttp3.Call, response: Response) {
                    response.use { resp ->
                        AppGate.noteServerDate(resp.header("Date"))
                        val text = resp.body?.string()
                        if (!resp.isSuccessful || text == null) {
                            if (resp.code >= 500 && n < waits.size) { mainHandler.postDelayed({ attempt(n + 1) }, waits[n]); return }
                            val msg = text?.trim()?.takeIf { it.isNotEmpty() && it.length < 200 } ?: "Upload failed (${resp.code})"
                            mainHandler.post { onResult(null, msg) }
                            return
                        }
                        val resultUrl = try { JSONObject(text).optString("url").ifBlank { null } } catch (e: Exception) { null }
                        mainHandler.post {
                            if (resultUrl != null) onResult(resultUrl, null) else onResult(null, "invalid response")
                        }
                    }
                }
            })
        }
        attempt(0)
    }

    // DM voice message upload — POST /voice?token=<auth_token>, body = .m4a (AAC) bytes, max ~60 sec.
    // Jawab {"id":"<24 hex>"} — yehi id DM token "[[VPVOICE|<id>|<sec>]]" mein jati hai (backend dm_voice.go).
    // Callback hamesha main thread par.
    fun uploadVoice(bytes: ByteArray, onResult: (id: String?, error: String?) -> Unit) {
        val token = authToken
        if (token == null) {
            mainHandler.post { onResult(null, "Login required") }
            return
        }
        val request = Request.Builder().url("$HTTP_BASE/voice?token=" + android.net.Uri.encode(token))
            .post(bytes.toRequestBody("audio/mp4".toMediaTypeOrNull()))
            .header("Content-Type", "audio/mp4")
            .apply { AppGate.headers("/voice").forEach { (k, v) -> header(k, v) } }.build() // signed token (app_token.go)
        val uploadClient = client.newBuilder()
            .writeTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
        uploadClient.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) {
                mainHandler.post { onResult(null, "Couldn't send the voice message. Check your internet.") }
            }

            override fun onResponse(call: okhttp3.Call, response: Response) {
                response.use { resp ->
                    val text = resp.body?.string()
                    if (!resp.isSuccessful || text == null) {
                        val msg = text?.trim()?.takeIf { it.isNotEmpty() && it.length < 200 } ?: "Couldn't send the voice message (${resp.code})"
                        mainHandler.post { onResult(null, msg) }
                        return
                    }
                    val id = try { JSONObject(text).optString("id").ifBlank { null } } catch (e: Exception) { null }
                    mainHandler.post { if (id != null) onResult(id, null) else onResult(null, "Couldn't send the voice message") }
                }
            }
        })
    }

    private fun jsonArrayToIntList(a: JSONArray?): List<Int> {
        if (a == null) return emptyList()
        return (0 until a.length()).map { a.getInt(it) }
    }

    private fun jsonArrayToStringList(a: JSONArray?): List<String> {
        if (a == null) return emptyList()
        return (0 until a.length()).map { a.getString(it) }
    }

    private fun parseSnapshot(obj: JSONObject?): GameSnapshot? {
        obj ?: return null
        val tokensObj = obj.optJSONObject("tokens")
        val tokens = mutableMapOf<String, List<Int>>()
        tokensObj?.keys()?.forEach { k -> tokens[k] = jsonArrayToIntList(tokensObj.optJSONArray(k)) }
        val diceObj = obj.optJSONObject("diceByColor")
        val dice = mutableMapOf<String, Int>()
        diceObj?.keys()?.forEach { k -> dice[k] = diceObj.optInt(k, 1) }
        val rankObj = obj.optJSONObject("rankBadge")
        val rank = mutableMapOf<String, Int>()
        rankObj?.keys()?.forEach { k -> rank[k] = rankObj.optInt(k) }
        val extraCostObj = obj.optJSONObject("extraRollNextCost")
        val extraCost = mutableMapOf<String, Long>()
        extraCostObj?.keys()?.forEach { k -> extraCost[k] = extraCostObj.optLong(k) }
        val winner = obj.optString("winner")
        return GameSnapshot(
            mode = obj.optString("mode"),
            players = jsonArrayToStringList(obj.optJSONArray("players")),
            tokens = tokens,
            currentColor = obj.optString("currentColor"),
            diceByColor = dice,
            savedRolls = jsonArrayToIntList(obj.optJSONArray("savedRolls")),
            movable = jsonArrayToIntList(obj.optJSONArray("movable")),
            gameOver = obj.optBoolean("gameOver"),
            winner = winner.ifBlank { null },
            finishOrder = jsonArrayToStringList(obj.optJSONArray("finishOrder")),
            rankBadge = rank,
            magicOn = obj.optBoolean("magicOn"),
            magicDiceCells = jsonArrayToIntList(obj.optJSONArray("magicDiceCells")),
            magicRocketCells = jsonArrayToIntList(obj.optJSONArray("magicRocketCells")),
            extraRollNextCost = extraCost,
            heldPass = obj.optBoolean("heldPass", false),
            moveColor = obj.optString("moveColor").ifBlank { null },
            team = obj.optBoolean("team", false),
            teams = obj.optJSONObject("teams")?.let { t ->
                val m = mutableMapOf<String, String>()
                t.keys().forEach { k -> m[k] = t.optString(k) }
                m
            } ?: emptyMap(),
            hasKilled = obj.optJSONObject("hasKilled")?.let { hk ->
                hk.keys().asSequence().filter { hk.optBoolean(it, false) }.toList()
            } ?: emptyList()
        )
    }

    private fun parseProfiles(obj: JSONObject?): Map<String, Profile> {
        if (obj == null) return emptyMap()
        val out = mutableMapOf<String, Profile>()
        obj.keys().forEach { color ->
            val p = obj.optJSONObject(color) ?: return@forEach
            out[color] = Profile(name = p.optString("name"), avatar = p.optString("avatar"), frame = p.optString("frame"), royal = p.optInt("royal"), vip = p.optString("vip"), dice = p.optString("dice"))
        }
        return out
    }

    private fun parseEvents(arr: JSONArray?): List<GameEvent> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { i ->
            val e = arr.getJSONObject(i)
            val color = e.optString("color")
            val winner = e.optString("winner")
            val message = e.optString("message")
            GameEvent(
                type = e.optString("type"),
                color = color.ifBlank { null },
                value = e.optInt("value"),
                tokenIndex = e.optInt("tokenIndex"),
                // BUG FIX: purana server 0 (start khana) nahi bhejta tha (omitempty) — "move" mein from/to na ho = 0.
                // Pehle -1 (yard) maan lete the: start khane se chalne wala token animation ke bagair seedha jump karta tha.
                from = e.optInt("from", if (e.optString("type") == "move") 0 else -1),
                to = e.optInt("to", if (e.optString("type") == "move") 0 else -1),
                captured = jsonArrayToStringList(e.optJSONArray("captured")),
                arrowJumped = e.optBoolean("arrowJumped"),
                arrowAt = e.optInt("arrowAt"),
                magicBonus = e.optBoolean("magicBonus"),
                rocketBonus = e.optBoolean("rocketBonus"),
                golden = e.optBoolean("golden"),
                rerollMs = e.optInt("rerollMs", 0),
                reachedHome = e.optBoolean("reachedHome"),
                movable = jsonArrayToIntList(e.optJSONArray("movable")),
                winner = winner.ifBlank { null },
                finishOrder = jsonArrayToStringList(e.optJSONArray("finishOrder")),
                message = message.ifBlank { null },
                jointTokenIndex = if (e.has("jointTokenIndex") && !e.isNull("jointTokenIndex"))
                    e.optInt("jointTokenIndex") else null,
                onColor = e.optString("onColor").ifBlank { null }
            )
        }
    }

    // replay = true: yeh ClientCache ka purana jawab hai (server se naya nahi) — dobara cache / invalidate nahi hota.
    private fun parseMailGifts(arr: org.json.JSONArray?): List<ServerMessage.MailGift> {
        val out = ArrayList<ServerMessage.MailGift>()
        if (arr != null) for (i in 0 until arr.length()) {
            val g = arr.optJSONObject(i) ?: continue
            out.add(ServerMessage.MailGift(g.optString("id"), g.optString("name"), g.optInt("count", 1), g.optLong("price")))
        }
        return out
    }

    private fun parse(text: String, replay: Boolean = false): ServerMessage? {
        return try {
            val obj = JSONObject(text)
            // cache bharo / badalne wali cheezein invalidate (notify se pehle). Cache mein koi bhi masla ho to bhi message kabhi nahi rukta.
            if (!replay) runCatching { ClientCache.onServerMessage(obj, text) }
            // Profile frames: server ka frame se juda har message FrameStore mein (UI wahin se dekhta hai)
            mainHandler.post { runCatching { FrameStore.ingest(obj); EntryFxStore.ingest(obj); SoonStore.ingest(obj); SkinStore.ingest(obj); ProfileStatsStore.ingest(obj); LeagueStore.ingest(obj); UserCardCache.ingest(obj); MagicStore.ingest(obj); com.voiceludo.app.ui.voiceparty.RestrictStore.ingest(obj) } }
            // App ki pehchaan (Google Play Integrity / app band) — AppGate khud sambhalta hai (AppGate.kt)
            when (obj.optString("type")) {
                "integrity_challenge" -> { AppGate.onChallenge(obj.optString("nonce"), obj.optLong("project")); return null }
                "integrity_ok" -> { AppGate.savePass(obj.optString("pass")); return null }
                "app_block" -> {
                    mainHandler.post { AppGate.block = AppGate.Block(obj.optString("kind", "modded"), obj.optString("message"), obj.optString("url")) }
                    return null
                }
            }
            when (obj.optString("type")) {
                "auth" -> {
                    val prevPid = playerId
                    val prevGid = gameId
                    playerId = obj.optString("player_id")
                    gameId = obj.optLong("game_id")
                    // Admin ne offline rehte ID badla ho: usi account ki purani chat naye ID par le aao
                    if (prevGid > 0L && gameId > 0L && prevGid != gameId && prevPid == playerId) {
                        ClientCache.appContext()?.let { c -> mainHandler.post { runCatching { com.voiceludo.app.ui.voiceparty.FriendsStore.renameOwner(c, prevGid, gameId) } } }
                    }
                    authToken = obj.optString("auth_token")
                    coins = obj.optLong("coins")
                    diamonds = obj.optLong("diamonds")
                    coinsText = obj.optString("coinsText")
                    diamondsText = obj.optString("diamondsText")
                    myName = obj.optString("name")
                    myAvatar = obj.optString("avatar")
                    dpDisabled = obj.optBoolean("dp_disabled", false)
                    if (dpDisabled) applyOwnDpFromServer("", true) // login / reconnect par bhi phone ki purani DP saaf
                    authed = true
                    flushPending()
                    shopGet() // Royal level / fayde login hote hi mangwao (shop_state mein royal aata hai)
                    framesGet() // mere profile frames (kaun sa khula, kaun sa laga hua)
                    rejoinPartyIfNeeded()
                    VoiceSockets.kickIfDown()
                    ServerMessage.Auth(playerId!!, gameId, authToken!!, coins, diamonds, myName, myAvatar)
                }
                "otpSent" -> ServerMessage.OtpSent(obj.optString("message"))
                "error" -> {
                    val errText = obj.optString("message")
                    // resume nahi ho saka (game khatam / room nahi mila) — ab normal login se aage badho
                    if (errText.startsWith("no active game") || errText.startsWith("this game is no longer")) {
                        inGame = false
                        currentMatch = null
                        VoiceSockets.leaveRoom()
                        authToken?.let { t -> socket?.send(JSONObject().put("type", "loginWithToken").put("auth_token", t).toString()) }
                    }
                    ServerMessage.Err(errText)
                }
                "waiting" -> ServerMessage.Waiting(
                    obj.optString("message"),
                    obj.optJSONArray("waiters")?.let { arr ->
                        (0 until arr.length()).mapNotNull { i ->
                            arr.optJSONObject(i)?.let { Profile(it.optString("name"), it.optString("avatar")) }
                        }
                    } ?: emptyList()
                )
                "matched" -> {
                    if (obj.has("coins")) { coins = obj.optLong("coins"); coinsText = obj.optString("coinsText") }
                    val snap = parseSnapshot(obj.optJSONObject("state")) ?: return null
                    inGame = true
                    obj.optString("room_id").takeIf { it.isNotBlank() }?.let { VoiceSockets.onGameRoom(it) }
                    val m = ServerMessage.Matched(
                        roomId = obj.optString("room_id"),
                        color = obj.optString("color"),
                        players = jsonArrayToStringList(obj.optJSONArray("players")),
                        mode = obj.optString("mode"),
                        bet = obj.optInt("bet"),
                        coins = coins,
                        state = snap,
                        profiles = parseProfiles(obj.optJSONObject("profiles")),
                        betText = obj.optString("betText"),
                        poolText = obj.optString("poolText")
                    )
                    lastMatch = m
                    currentMatch = m
                    m
                }
                // Dost ki game dekhna (backend watch.go): "matched" jaisa hi data, lekin hum khilari nahi —
                // inGame / voice room / resume ka koi asar nahi.
                "watching" -> {
                    val snap = parseSnapshot(obj.optJSONObject("state")) ?: return null
                    val m = ServerMessage.Matched(
                        roomId = obj.optString("room_id"),
                        color = obj.optString("color"),
                        players = jsonArrayToStringList(obj.optJSONArray("players")),
                        mode = obj.optString("mode"),
                        bet = obj.optInt("bet"),
                        coins = coins,
                        state = snap,
                        profiles = parseProfiles(obj.optJSONObject("profiles")),
                        betText = obj.optString("betText"),
                        poolText = obj.optString("poolText"),
                        spectator = true
                    )
                    lastMatch = m
                    currentMatch = m
                    m
                }
                "watch_end" -> ServerMessage.WatchEnd(obj.optString("message"))
                "resumed" -> {
                    if (obj.has("coins")) { coins = obj.optLong("coins"); coinsText = obj.optString("coinsText") }
                    if (obj.has("diamonds")) { diamonds = obj.optLong("diamonds"); diamondsText = obj.optString("diamondsText") }
                    val snap = parseSnapshot(obj.optJSONObject("state")) ?: return null
                    inGame = true
                    authed = true
                    flushPending()
                    obj.optString("room_id").takeIf { it.isNotBlank() }?.let { VoiceSockets.onGameRoom(it) }
                    val rsm = ServerMessage.Resumed(
                        roomId = obj.optString("room_id"),
                        color = obj.optString("color"),
                        players = jsonArrayToStringList(obj.optJSONArray("players")),
                        mode = obj.optString("mode"),
                        bet = obj.optInt("bet"),
                        coins = coins,
                        diamonds = diamonds,
                        state = snap,
                        profiles = parseProfiles(obj.optJSONObject("profiles")),
                        betText = obj.optString("betText"),
                        poolText = obj.optString("poolText")
                    )
                    currentMatch = ServerMessage.Matched(rsm.roomId, rsm.color, rsm.players, rsm.mode, rsm.bet, rsm.coins, rsm.state, rsm.profiles, rsm.betText, rsm.poolText)
                    rsm
                }
                "opponentDisconnected" -> ServerMessage.OpponentDisconnected(obj.optString("color"), obj.optInt("seconds", 60))
                "opponentReconnected" -> ServerMessage.OpponentReconnected(obj.optString("color"))
                "events" -> {
                    val snap = parseSnapshot(obj.optJSONObject("state")) ?: return null
                    ServerMessage.Events(events = parseEvents(obj.optJSONArray("events")), state = snap)
                }
                "wallet" -> {
                    if (obj.has("coins")) { coins = obj.optLong("coins"); coinsText = obj.optString("coinsText") }
                    if (obj.has("diamonds")) { diamonds = obj.optLong("diamonds"); diamondsText = obj.optString("diamondsText") }
                    val color = obj.optString("color")
                    val message = obj.optString("message")
                    ServerMessage.Wallet(
                        color = color.ifBlank { null },
                        coins = if (obj.has("coins")) obj.optLong("coins") else null,
                        diamonds = if (obj.has("diamonds")) obj.optLong("diamonds") else null,
                        message = message.ifBlank { null }
                    )
                }
                "opponentLeft" -> ServerMessage.OpponentLeft(obj.optString("color"))
                "opponentProfile" -> ServerMessage.OpponentProfile(
                    color = obj.optString("color"),
                    name = obj.optString("name"),
                    avatar = obj.optString("avatar"),
                    frame = obj.optString("frame"),
                    royal = obj.optInt("royal"),
                    vip = obj.optString("vip")
                )
                "playerCard" -> {
                    val c = obj.optJSONObject("card")
                    if (c == null) null else ServerMessage.PlayerCardMsg(
                        color = obj.optString("color"),
                        card = PlayerCardData(
                            name = c.optString("name"),
                            avatar = c.optString("avatar"),
                            bio = c.optString("bio"),
                            gender = c.optString("gender", "male"),
                            flagIcon = c.optString("flagIcon"),
                            gameId = c.optLong("gameId"),
                            wins = c.optLong("wins"),
                            losses = c.optLong("losses"),
                            games = c.optLong("games"),
                            winRate = c.optInt("winRate"),
                            frame = c.optString("frame")
                        )
                    )
                }
                "chat" -> ServerMessage.Chat(
                    color = obj.optString("color"),
                    name = obj.optString("name"),
                    text = obj.optString("message")
                )
                "mic" -> ServerMessage.Mic(obj.optString("color"), obj.optBoolean("on", true))
                "party_state" -> {
                    val arr = obj.optJSONArray("seats")
                    val seats = (0 until (arr?.length() ?: 0)).map { i ->
                        val o = arr!!.getJSONObject(i)
                        ServerMessage.PartySeatInfo(
                            seat = o.optInt("seat", i), taken = o.optBoolean("taken"),
                            name = o.optString("name"), avatar = o.optString("avatar"), gameId = o.optLong("game_id"),
                            locked = o.optBoolean("locked"), muted = o.optBoolean("muted"), music = o.optBoolean("music"),
                            ownerLocked = o.optBoolean("owner_locked"),
                            royal = o.optInt("royal"), vip = o.optString("vip"), officialUser = o.optBoolean("official_user", false)
                        )
                    }
                    val usersArr = obj.optJSONArray("users")
                    val users = (0 until (usersArr?.length() ?: 0)).map { i ->
                        val o = usersArr!!.getJSONObject(i)
                        ServerMessage.PartyUser(
                            o.optLong("game_id"), o.optString("name"), o.optString("avatar"),
                            o.optString("role", "guest"), o.optBoolean("banned"), o.optInt("royal"), o.optString("vip"), o.optBoolean("official_user", false),
                            o.optBoolean("deputy", false)
                        )
                    }
                    val mySeat = obj.optInt("my_seat", -1)
                    inParty = true
                    partySeated = mySeat >= 0
                    val rid = obj.optString("room_id")
                    if (rid.isNotBlank()) {
                        partyRoomId = rid
                        partyWantedSeat = mySeat
                        mainHandler.removeCallbacks(partyGiveUpTask)
                        // Koi aur mic par khula hai? (LISTEN socket ka "awaz aani chahiye magar aa nahi rahi" watchdog)
                        val othersMicOn = seats.any { it.taken && !it.muted && it.seat != mySeat }
                        VoiceSockets.onPartyState(rid, mySeat, othersMicOn)
                    }
                    ServerMessage.PartyState(
                        roomId = obj.optString("room_id"), name = obj.optString("name"),
                        ownerGameId = obj.optLong("owner_game_id"), members = obj.optInt("members", 1),
                        mySeat = mySeat, seats = seats, ownerAvatar = obj.optString("owner_avatar"),
                        announcement = obj.optString("announcement"),
                        micPerm = obj.optString("mic_perm", "all").ifBlank { "all" },
                        msgPerm = obj.optString("msg_perm", "all").ifBlank { "all" },
                        isOwner = obj.optBoolean("is_owner"), isAdmin = obj.optBoolean("is_admin"),
                        isMember = obj.optBoolean("is_member"), users = users,
                        seatsUnlockLevel = obj.optInt("seats_unlock_level", 10), roomLevel = obj.optLong("room_level"),
                        seats10Available = obj.optBoolean("seats10_available"), seatsOpen = obj.optInt("seats_open", 5),
                        seats15Available = obj.optBoolean("seats15_available"), seats15Level = obj.optInt("seats15_level", 30),
                        seatsShown = obj.optInt("seats_shown", 10),
                        teamMode = obj.optBoolean("team_mode", false),
                        roomAvatar = obj.optString("room_avatar"),
                        roomTheme = obj.optString("room_theme"),
                        isOfficial = obj.optBoolean("is_official", false),
                        ownerOfficial = obj.optBoolean("owner_official", false),
                        canYt = obj.optBoolean("can_yt", false)
                    )
                }
                "party_invite" -> ServerMessage.PartyInvite(obj.optInt("seat", -1), obj.optString("name"))
                "party_member_invite" -> ServerMessage.PartyMemberInvite(obj.optString("name"))
                "team_state" -> {
                    val arr = obj.optJSONArray("members")
                    val members = ArrayList<ServerMessage.TeamMember>()
                    if (arr != null) for (i in 0 until arr.length()) {
                        val m = arr.optJSONObject(i) ?: continue
                        members.add(ServerMessage.TeamMember(m.optString("name"), m.optString("avatar"), m.optBoolean("host"), m.optBoolean("me"), m.optLong("game_id")))
                    }
                    ServerMessage.TeamState(
                        code = obj.optString("code"), mode = obj.optString("mode"), bet = obj.optInt("bet"),
                        betText = obj.optString("betText"), magic = obj.optBoolean("magic"),
                        queued = obj.optBoolean("queued"), single = obj.optBoolean("single"),
                        youHost = obj.optBoolean("you_host"), members = members
                    )
                }
                "team_invite" -> ServerMessage.TeamInviteIn(
                    code = obj.optString("code"), name = obj.optString("name"), avatar = obj.optString("avatar"),
                    mode = obj.optString("mode"), bet = obj.optInt("bet"), betText = obj.optString("betText"),
                    magic = obj.optBoolean("magic"), seconds = obj.optInt("seconds", 60)
                )
                "team_result" -> ServerMessage.TeamResult(obj.optBoolean("ok"), obj.optString("message"))
                "team_closed" -> ServerMessage.TeamClosed(obj.optString("message"))
                "party_join" -> ServerMessage.PartyJoin(obj.optString("name"), obj.optLong("game_id"), obj.optString("avatar"), obj.optString("role", "guest").ifBlank { "guest" }, obj.optInt("royal"), obj.optString("vip"), obj.optBoolean("official_user", false))
                "party_info" -> {
                    fun <T> arrOf(key: String, f: (JSONObject) -> T): List<T> {
                        val a = obj.optJSONArray(key) ?: return emptyList()
                        return (0 until a.length()).map { f(a.getJSONObject(it)) }
                    }
                    val kw = obj.optJSONArray("keywords")
                    ServerMessage.PartyInfo(
                        roomId = obj.optString("room_id"), name = obj.optString("name"), avatar = obj.optString("avatar"),
                        ownerGameId = obj.optLong("owner_game_id"), announcement = obj.optString("announcement"),
                        level = obj.optLong("level"), exp = obj.optLong("exp"), expMax = obj.optLong("exp_max", 10000L),
                        micPerm = obj.optString("mic_perm", "all").ifBlank { "all" },
                        msgPerm = obj.optString("msg_perm", "all").ifBlank { "all" },
                        keywords = if (kw == null) emptyList() else (0 until kw.length()).map { kw.optString(it) },
                        fee = obj.optLong("fee"), autoRemove = obj.optBoolean("auto_remove"),
                        seatsOpen = obj.optInt("seats_open", 5), seats10Available = obj.optBoolean("seats10_available"),
                        seats15Available = obj.optBoolean("seats15_available"), seats15Level = obj.optInt("seats15_level", 30),
                        seatsShown = obj.optInt("seats_shown", 10),
                        tier = obj.optInt("tier", 0),
                        tiers = arrOf("tiers") { o ->
                            ServerMessage.RoomTierInfo(
                                o.optString("name"), o.optInt("live_max"), o.optInt("admin_max"), o.optInt("deputy_max"),
                                o.optInt("member_max"), o.optDouble("pop", 1.0), o.optLong("price"),
                                o.optBoolean("welcome"), o.optBoolean("auto_clean")
                            )
                        },
                        memberCount = obj.optInt("member_count"), memberMax = obj.optInt("member_max", 1000),
                        isOwner = obj.optBoolean("is_owner"), isAdmin = obj.optBoolean("is_admin"), isMember = obj.optBoolean("is_member"),
                        members = arrOf("members") { o ->
                            ServerMessage.PartyMember(
                                o.optLong("game_id"), o.optString("name"), o.optString("avatar"), o.optString("role", "member"),
                                o.optInt("joined_days"), o.optInt("inactive_days"), o.optBoolean("online"), o.optBoolean("deputy", false)
                            )
                        },
                        blocked = arrOf("blocked") { o ->
                            ServerMessage.PartyBlockedUser(
                                o.optLong("game_id"), o.optString("name"), o.optString("avatar"),
                                o.optString("kind", "kick").ifBlank { "kick" }, o.optLong("until")
                            )
                        },
                        ops = arrOf("ops") { o -> ServerMessage.PartyOp(o.optLong("at"), o.optString("text")) },
                        moments = arrOf("moments") { o ->
                            ServerMessage.PartyMoment(
                                o.optString("id"), o.optLong("game_id"), o.optString("name"), o.optString("avatar"),
                                o.optString("text"), o.optLong("at"), o.optBoolean("can_delete")
                            )
                        },
                        notice = obj.optString("notice")
                    )
                }
                "party_gift" -> ServerMessage.PartyGift(
                    obj.optString("name"), obj.optLong("game_id"), obj.optString("to_name"), obj.optLong("to_game_id"),
                    obj.optString("gift"), obj.optString("gift_name"), obj.optInt("count", 1), obj.optBoolean("coins", false), obj.optLong("payout", 0L),
                    obj.optInt("royal", 0), obj.optString("vip"), obj.optString("anim"), obj.optInt("anim_max", 0), obj.optString("snd"), obj.optInt("vol", 100)
                )
                "party_gift_banner" -> ServerMessage.PartyGiftBanner(
                    obj.optString("name"), obj.optLong("game_id"), obj.optString("to_name"), obj.optLong("to_game_id"),
                    obj.optString("gift"), obj.optString("gift_name"), obj.optInt("count", 1), obj.optBoolean("coins", false), obj.optString("room"), obj.optString("room_id"), obj.optBoolean("official_user", false)
                )
                "party_gifts" -> {
                    val arr = obj.optJSONArray("gifts")
                    val list = ArrayList<ServerMessage.PartyGiftInfo>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val g = arr.optJSONObject(i) ?: continue
                            list.add(ServerMessage.PartyGiftInfo(g.optString("id"), g.optString("name"), g.optLong("price"), g.optBoolean("coins", false), g.optString("anim"), g.optString("snd")))
                        }
                    }
                    ServerMessage.PartyGifts(list, obj.optInt("tab_small_max", 999), obj.optInt("tab_big_min", 6000))
                }
                "mail" -> {
                    val arr = obj.optJSONArray("items")
                    val list = ArrayList<ServerMessage.MailItem>()
                    if (arr != null) for (i in 0 until arr.length()) {
                        val m = arr.optJSONObject(i) ?: continue
                        list.add(ServerMessage.MailItem(
                            m.optString("id"), m.optString("kind"), m.optInt("royal"), m.optString("title"), m.optString("body"),
                            m.optLong("diamonds"), parseMailGifts(m.optJSONArray("gifts")), m.optString("code"),
                            m.optBoolean("claimed"), m.optBoolean("read"), m.optLong("at"), m.optLong("exp")
                        ))
                    }
                    val un = obj.optInt("unread")
                    mainHandler.post { mailUnread = un }
                    ServerMessage.MailList(list, un)
                }
                "room_act" -> ServerMessage.RoomAct(obj.optString("room_id"), obj.optString("title"), obj.optString("text"),
                    obj.optString("image"), obj.optString("by"), obj.optLong("by_gid"), obj.optLong("at"), obj.optLong("exp"),
                    obj.optBoolean("show"), obj.optBoolean("none"))
                "mail_claimed" -> ServerMessage.MailClaimed(obj.optBoolean("ok"), obj.optString("message"), obj.optString("text"),
                    obj.optLong("diamonds"), parseMailGifts(obj.optJSONArray("gifts")))
                "mail_badge" -> {
                    val un = obj.optInt("value")
                    mainHandler.post { mailUnread = un }
                    ServerMessage.MailBadge(un)
                }
                "privacy" -> ServerMessage.Privacy(obj.optBoolean("no_spectate"), obj.optBoolean("no_follow"))
                "settings_info" -> {
                    val un = obj.optInt("mail_unread")
                    mainHandler.post { mailUnread = un }
                    ServerMessage.SettingsInfo(obj.optBoolean("no_spectate"), obj.optBoolean("no_follow"), un, obj.optString("share_link"))
                }
                "cdk_result" -> {
                    val arr = obj.optJSONArray("gifts")
                    val list = ArrayList<ServerMessage.CdkGiftLine>()
                    if (arr != null) for (i in 0 until arr.length()) {
                        val g = arr.optJSONObject(i) ?: continue
                        list.add(ServerMessage.CdkGiftLine(g.optString("id"), g.optString("name"), g.optInt("count", 1)))
                    }
                    ServerMessage.CdkResult(obj.optBoolean("ok"), obj.optString("message"), obj.optLong("diamonds", 0L), list)
                }
                "royal_show" -> ServerMessage.RoyalShow(obj.optInt("value", -1), obj.optInt("level", 0))
                "gallery" -> {
                    val arr = obj.optJSONArray("words")
                    val list = ArrayList<String>()
                    if (arr != null) for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let { list.add(it) }
                    ServerMessage.Gallery(obj.optLong("game_id"), list, obj.optInt("amount", 0))
                }
                "bag" -> {
                    val arr = obj.optJSONArray("items")
                    val list = ArrayList<ServerMessage.BagItem>()
                    if (arr != null) for (i in 0 until arr.length()) {
                        val g = arr.optJSONObject(i) ?: continue
                        list.add(ServerMessage.BagItem(g.optString("gift"), g.optString("name"), g.optLong("price"), g.optLong("count"), g.optLong("exp")))
                    }
                    ServerMessage.Bag(list, obj.optInt("days", 15))
                }
                "party_lock" -> ServerMessage.PartyLock(
                    obj.optBoolean("can_manage"), obj.optLong("price"), obj.optInt("days", 30), obj.optBoolean("active"),
                    obj.optBoolean("enabled"), obj.optBoolean("has_password"), obj.optInt("days_left")
                )
                "party_password_required" -> ServerMessage.PartyPasswordRequired(obj.optString("room_id"), obj.optString("room_name"))
                "party_password_wrong" -> ServerMessage.PartyPasswordWrong(
                    obj.optString("room_id"), obj.optInt("attempts_left"), obj.optInt("wait_seconds"),
                    obj.optString("message").ifBlank { "Wrong password" }
                )
                "party_themes" -> {
                    val arr = obj.optJSONArray("themes")
                    val list = ArrayList<ServerMessage.PartyThemeInfo>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val t = arr.optJSONObject(i) ?: continue
                            list.add(ServerMessage.PartyThemeInfo(t.optString("id"), t.optString("name"), t.optLong("price"), t.optString("image"), t.optBoolean("owned")))
                        }
                    }
                    ServerMessage.PartyThemes(list, obj.optString("current"), obj.optBoolean("can_manage"), obj.optBoolean("can_set", obj.optBoolean("can_manage")))
                }
                "party_user_gifts" -> {
                    val arr = obj.optJSONArray("gifts")
                    val list = ArrayList<ServerMessage.ReceivedGift>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val g = arr.optJSONObject(i) ?: continue
                            list.add(ServerMessage.ReceivedGift(g.optString("id"), g.optString("name"), g.optLong("count")))
                        }
                    }
                    ServerMessage.PartyUserGifts(obj.optLong("game_id"), obj.optLong("total"), list)
                }
                "party_user_card" -> ServerMessage.PartyUserCard(
                    obj.optLong("game_id"), obj.optString("gender", "male"), obj.optLong("level", 1),
                    obj.optInt("royal"), obj.optString("vip"), obj.optBoolean("official_user", false)
                )
                "user_profile" -> ServerMessage.UserProfileMsg(
                    obj.optLong("game_id"), obj.optBoolean("found", false), obj.optString("name"), obj.optString("avatar"),
                    obj.optString("frame"), obj.optInt("royal"), obj.optString("vip"), obj.optString("flag_name"),
                    obj.optString("flag_icon"), obj.optString("gender", "male"), obj.optString("bio"),
                    obj.optLong("level", 1), obj.optLong("wins"), obj.optLong("games"), obj.optLong("win_rate_x10"),
                    obj.optString("relation", "none"), obj.optInt("league"), obj.optInt("best_league"), obj.optBoolean("official_user", false),
                    obj.optString("card"),
                    obj.optJSONObject("room")?.let { m ->
                        ServerMessage.PartyRoomItem(m.optString("room_id"), m.optString("name"), m.optInt("members"), m.optLong("owner_game_id"),
                            m.optString("avatar"), false, "", m.optBoolean("locked", false), m.optBoolean("official", false))
                    }
                )
                "shop_state" -> ServerMessage.ShopStateMsg(parseShopState(obj))
                "royal_state" -> ServerMessage.RoyalStateMsg(parseRoyal(obj.optJSONObject("royal")))
                "vip_activated" -> ServerMessage.VipActivated(obj.optString("tier", "knight"), obj.optLong("days", 30), obj.optLong("c"), obj.optLong("d"))
                "shop_order_ok" -> ServerMessage.ShopOrderOk(obj.optString("label"), obj.optDouble("price"), obj.optString("currency", "USD"), obj.optLong("game_id"))
                "shop_orders" -> {
                    val arr = obj.optJSONArray("orders")
                    val list = ArrayList<ShopOrderRow>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            list.add(ShopOrderRow(o.optString("id"), o.optString("label"), o.optDouble("price"), o.optString("currency", "USD"), o.optString("status"), o.optString("note")))
                        }
                    }
                    ServerMessage.ShopOrders(list)
                }
                "shop_error" -> ServerMessage.ShopError(obj.optString("message", "Something went wrong."))
                "magic_list" -> {
                    val arr = obj.optJSONArray("cards")
                    ServerMessage.MagicList((0 until (arr?.length() ?: 0)).map { i ->
                        val o = arr!!.getJSONObject(i)
                        ServerMessage.MagicCardItem(o.optString("id"), o.optLong("price"))
                    })
                }
                "billing_result" -> ServerMessage.BillingResult(obj.optBoolean("ok", false), obj.optString("message"), obj.optString("product_id"), obj.optString("label"))
                "billing_receipts" -> {
                    val arr = obj.optJSONArray("receipts")
                    ServerMessage.BillingReceiptsMsg((0 until (arr?.length() ?: 0)).map { i ->
                        val o = arr!!.getJSONObject(i)
                        ServerMessage.BillingReceipt(o.optString("order_id"), o.optString("product_id"), o.optString("label"),
                            o.optDouble("price"), o.optString("currency", "USD"), o.optString("status"), o.optString("time"))
                    })
                }
                "events_state" -> ServerMessage.EvStateMsg(parseEvState(obj))
                "events_error" -> ServerMessage.EvError(obj.optString("message", "Something went wrong."))
                "party_trophy" -> {
                    val arr = obj.optJSONArray("rows")
                    val list = ArrayList<ServerMessage.TrophyRow>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            list.add(ServerMessage.TrophyRow(o.optLong("game_id"), o.optString("name"), o.optString("avatar"), o.optLong("amount")))
                        }
                    }
                    ServerMessage.PartyTrophy(obj.optString("mode", "24h"), obj.optLong("total"), list)
                }
                "yt_load", "yt_play", "yt_pause", "yt_seek", "yt_sync", "yt_stop" -> ServerMessage.YouTube(parseYtEvent(obj))
                "royal_fx" -> ServerMessage.RoyalFx(obj.optString("kind"), obj.optInt("level"), obj.optString("url"), obj.optBoolean("ok", false))
                "party_emoji" -> ServerMessage.PartyEmoji(obj.optInt("seat", -1), obj.optLong("game_id"), obj.optString("emoji"))
                "party_sticker" -> ServerMessage.PartySticker(obj.optString("name"), obj.optLong("game_id"), obj.optString("sticker"), obj.optInt("count", 1))
                "party_chat_clear" -> ServerMessage.PartyChatClear
                "party_gs" -> {
                    val sc = HashMap<Long, Long>()
                    obj.optJSONArray("scores")?.let { arr -> for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { sc[it.optLong("g")] = it.optLong("s") } }
                    ServerMessage.PartyGs(obj.optBoolean("active", false), obj.optString("phase"), obj.optInt("dur", 0), obj.optInt("remaining", 0), sc, obj.optString("by"),
                        obj.optLong("gs_id", 0L),
                        obj.optJSONArray("ranking")?.let { ra -> (0 until ra.length()).mapNotNull { i -> ra.optJSONObject(i)?.let { o ->
                            ServerMessage.PkRank(o.optInt("rank", i + 1), o.optLong("g"), o.optString("name"), o.optString("avatar"), o.optLong("score"), "") } } } ?: emptyList())
                }
                "party_pk" -> {
                    val sc = HashMap<Long, Long>()
                    obj.optJSONArray("scores")?.let { arr -> for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { sc[it.optLong("g")] = it.optLong("s") } }
                    ServerMessage.PartyPk(obj.optBoolean("active", false), obj.optString("phase"), obj.optBoolean("host", false), obj.optInt("dur", 0), obj.optInt("remaining", 0), obj.optLong("red", 0L), obj.optLong("blue", 0L), sc, obj.optString("winner"), obj.optString("by"),
                        obj.optLong("battle_id", 0L),
                        obj.optJSONArray("ranking")?.let { ra -> (0 until ra.length()).mapNotNull { i -> ra.optJSONObject(i)?.let { o ->
                            ServerMessage.PkRank(o.optInt("rank", i + 1), o.optLong("g"), o.optString("name"), o.optString("avatar"), o.optLong("score"), o.optString("team")) } } } ?: emptyList())
                }
                "party_clock" -> ServerMessage.PartyClock(obj.optString("mode"), obj.optBoolean("running", false), obj.optInt("value", 0), obj.optInt("total", 0), obj.optString("by"))
                "party_lucky" -> {
                    val ca = obj.optJSONArray("candidates")
                    val ra = obj.optJSONArray("rounds")
                    ServerMessage.PartyLucky(
                        obj.optString("status"), obj.optString("mode"), obj.optInt("participants", 0), obj.optInt("count", 0),
                        obj.optString("by"), obj.optLong("elapsed", 0L),
                        (0 until (ca?.length() ?: 0)).map { i ->
                            val o = ca!!.getJSONObject(i)
                            ServerMessage.LuckyCand(o.optLong("gid"), o.optString("name"), o.optString("avatar"))
                        },
                        (0 until (ra?.length() ?: 0)).map { i ->
                            val o = ra!!.getJSONObject(i)
                            val sa = o.optJSONArray("seq")
                            ServerMessage.LuckyRound((0 until (sa?.length() ?: 0)).map { j -> sa!!.optLong(j) }, o.optLong("winner"))
                        }
                    )
                }
                "party_chat" -> ServerMessage.PartyChatMsg(obj.optString("name"), obj.optLong("game_id"), obj.optString("message"), obj.optBoolean("official", false), obj.optString("avatar"), obj.optInt("royal", 0), obj.optString("vip"), obj.optString("image"), obj.optBoolean("official_user", false), obj.optString("reply_name"), obj.optString("reply_text"), obj.optLong("reply_gid", 0L))
                "party_rooms" -> {
                    val arr = obj.optJSONArray("rooms")
                    val jarr = obj.optJSONArray("joined_rooms")
                    ServerMessage.PartyRooms((0 until (arr?.length() ?: 0)).map { i ->
                        val o = arr!!.getJSONObject(i)
                        ServerMessage.PartyRoomItem(o.optString("room_id"), o.optString("name"), o.optInt("members"), o.optLong("owner_game_id"), o.optString("avatar"), o.optBoolean("joined", false), o.optString("announcement"), o.optBoolean("locked", false), o.optBoolean("official", false))
                    }, obj.optString("my_room_id"), obj.optJSONObject("my_room")?.let { m ->
                        ServerMessage.PartyRoomItem(m.optString("room_id"), m.optString("name"), m.optInt("members"), m.optLong("owner_game_id"), m.optString("avatar"), false, m.optString("announcement"), m.optBoolean("locked", false), m.optBoolean("official", false))
                    }, (0 until (jarr?.length() ?: 0)).map { i ->
                        val o = jarr!!.getJSONObject(i)
                        ServerMessage.PartyRoomItem(o.optString("room_id"), o.optString("name"), o.optInt("members"), o.optLong("owner_game_id"), o.optString("avatar"), true, o.optString("announcement"), o.optBoolean("locked", false), o.optBoolean("official", false))
                    })
                }
                "user_search" -> {
                    val c = obj.optJSONObject("card")
                    val r = obj.optJSONObject("room")
                    ServerMessage.UserSearch(
                        query = obj.optString("query"),
                        found = obj.optBoolean("found", false),
                        card = c?.let {
                            PlayerCardData(
                                name = it.optString("name"),
                                avatar = it.optString("avatar"),
                                bio = it.optString("bio"),
                                gender = it.optString("gender", "male"),
                                flagIcon = it.optString("flagIcon"),
                                gameId = it.optLong("gameId"),
                                wins = it.optLong("wins"),
                                losses = it.optLong("losses"),
                                games = it.optLong("games"),
                                winRate = it.optInt("winRate")
                            )
                        },
                        room = r?.let {
                            ServerMessage.PartyRoomItem(
                                it.optString("room_id"), it.optString("name"), it.optInt("members"),
                                it.optLong("owner_game_id"), it.optString("avatar"), locked = it.optBoolean("locked", false)
                            )
                        },
                        relation = obj.optString("relation")
                    )
                }
                "friend_removed" -> ServerMessage.FriendRemoved(obj.optLong("game_id"))
                "friend_result" -> ServerMessage.FriendResult(
                    obj.optString("action"), obj.optBoolean("ok", false), obj.optString("message"),
                    obj.optLong("game_id"), obj.optString("relation")
                )
                "friend_list" -> {
                    fun items(key: String): List<ServerMessage.FriendItem> {
                        val arr = obj.optJSONArray(key)
                        return (0 until (arr?.length() ?: 0)).map { i ->
                            val o = arr!!.getJSONObject(i)
                            ServerMessage.FriendItem(o.optLong("game_id"), o.optString("name"), o.optString("avatar"), o.optBoolean("online", false), o.optLong("at"), o.optInt("unread", 0), o.optInt("royal", 0), o.optString("vip"), o.optBoolean("official_user", false),
                                o.optString("room_id"), o.optBoolean("in_game", false), o.optString("watch_id"))
                        }
                    }
                    ServerMessage.FriendList(items("friends"), items("requests"))
                }
                "friend_request_in" -> ServerMessage.FriendRequestIn(
                    obj.optLong("game_id"), obj.optString("name"), obj.optString("avatar"), obj.optLong("at")
                )
                "friend_accepted" -> ServerMessage.FriendAccepted(obj.optLong("game_id"), obj.optString("name"), obj.optString("avatar"))
                "dm_in" -> ServerMessage.DmIn(
                    obj.optLong("game_id"), obj.optString("name"), obj.optString("avatar"), obj.optString("text"), obj.optLong("at")
                )
                "dm_history" -> {
                    val arr = obj.optJSONArray("messages")
                    ServerMessage.DmHistory(obj.optLong("game_id"), (0 until (arr?.length() ?: 0)).map { i ->
                        val o = arr!!.getJSONObject(i)
                        ServerMessage.DmLine(o.optBoolean("from_me", false), o.optString("text"), o.optLong("at"))
                    })
                }
                "dm_result" -> ServerMessage.DmResult(obj.optLong("game_id"), obj.optString("message"))
                "dm_gift_ok" -> ServerMessage.DmGiftOk(obj.optLong("game_id"), obj.optString("text"), obj.optLong("at"))
                "party_closed" -> {
                    inParty = false; partySeated = false
                    partyRoomId = null; partyWantedSeat = -1
                    VoiceSockets.leaveRoom()
                    ServerMessage.PartyClosed
                }
                "autoMode" -> ServerMessage.AutoMode(obj.optString("color"), obj.optBoolean("on", false))
                "turnTimer" -> ServerMessage.TurnTimer(obj.optString("color"), obj.optInt("seconds", 12))
                "forceLogout" -> {
                    // Server ne yeh (purana) connection band kar diya — apni local
                    // session state bhi turant clear kar dete hain taake app dobara
                    // isi purani auth se kuch bhejne ki koshish na kare.
                    playerId = null
                    gameId = 0
                    authToken = null
                    inGame = false
                    currentMatch = null
                    authed = false
                    partyRoomId = null; partyWantedSeat = -1
                    VoiceSockets.leaveRoom()
                    ServerMessage.ForceLogout(obj.optString("message"))
                }
                // Server ne meri DP hata di / lauta di (Official ki report) — sirf dp_disabled wale message par kaam
                // Admin ne mera Game ID badla (app khula hone par): foran naya ID, chat naye ID par, session mein save
                "game_id_changed" -> {
                    val ng = obj.optLong("game_id")
                    if (ng > 0L && ng != gameId) {
                        val old = gameId
                        gameId = ng
                        val c = ClientCache.appContext()
                        if (c != null) {
                            SessionStore.saveGameId(c, ng)
                            mainHandler.post { runCatching { com.voiceludo.app.ui.voiceparty.FriendsStore.renameOwner(c, old, ng) } }
                        }
                        ClientCache.onProfileEdited()
                        mainHandler.post { dpVersion++ }
                    }
                    null
                }
                "profile" -> {
                    // Admin ne "New Users > All" se mera naam badla: phone par bhi foran naya naam
                    if (obj.optBoolean("name_admin", false)) applyOwnNameFromAdmin(obj.optString("name"))
                    else if (obj.has("dp_disabled")) applyOwnDpFromServer(obj.optString("avatar"), obj.optBoolean("dp_disabled"))
                    else if (obj.optBoolean("dp_admin", false)) applyOwnDpFromAdmin(obj.optString("avatar")) // admin ne meri DP hatayi / badli
                    null
                }
                // Kisi bhi user ki DP hat gayi / wapas aayi — friends list (league / cache apne ingest se) foran badlo
                "user_dp" -> {
                    com.voiceludo.app.ui.voiceparty.FriendsStore.dropDp(obj.optLong("game_id"), obj.optString("avatar"))
                    null
                }
                // Admin panel mein Save hua — config dobara fetch karo (screens khud update hongi).
                "configUpdated" -> {
                    if (!replay) ClientCache.onConfigUpdated() // static config + "asset nahi mila" yaad-dasht saaf
                    AppConfigStore.refresh(force = true)
                    null
                }
                else -> null
            }
        } catch (e: Exception) {
            Log.e("BackendClient", "parse error for '$text': ${e.message}")
            null
        }
    }
}
