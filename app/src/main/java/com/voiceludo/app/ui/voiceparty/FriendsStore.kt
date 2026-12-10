package com.voiceludo.app.ui.voiceparty

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage
import org.json.JSONArray
import org.json.JSONObject

// ============================================================================
// FriendsStore — dost (Game Friends), aayi hui friend requests aur DM chat ki state.
// Backend: friends.go. Social screen, user profile (Add Friend) aur DM chat screen yahi
// se padhti hain. ensure() ek hi dafa listener lagata hai, isliye request/message jab bhi
// aaye (kisi bhi screen par) yahan pahunchta hai aur ek chhota Toast dikhata hai.
// ============================================================================
object FriendsStore {
    var friends by mutableStateOf<List<ServerMessage.FriendItem>>(emptyList())
        private set
    var requests by mutableStateOf<List<ServerMessage.FriendItem>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set

    private val threads = mutableStateMapOf<Long, List<ServerMessage.DmLine>>()
    private val unread = mutableStateMapOf<Long, Int>()
    // Jin dosto se message aaya unka naam/DP (friend list load hone se pehle bhi dikhane ke liye)
    private val peers = mutableStateMapOf<Long, ServerMessage.FriendItem>()

    private const val MAX_LINES = 200

    // Jis dost ko abhi unfriend kiya gaya (0 = koi nahi) — khuli DM chat screen isay dekh kar khud band ho jati hai.
    var removedGameId by mutableStateOf(0L)
        private set
    private var openChatId = 0L
    private var appCtx: Context? = null
    private var registered = false
    private val main = Handler(Looper.getMainLooper())

    fun ensure(context: Context) {
        appCtx = context.applicationContext
        if (owner == 0L && BackendClient.gameId != 0L) switchUser(context, BackendClient.gameId)
        if (registered) return
        registered = true
        BackendClient.addListener { msg -> main.post { handle(msg) } }
        BackendClient.requestFriendList()
    }

    // Kisi ki DP hat gayi (Official ki report) ya wapas aayi: friends / requests / chat-peers mein foran badlo.
    fun dropDp(gameId: Long, avatar: String) {
        if (gameId == 0L) return
        main.post {
            friends = friends.map { if (it.gameId == gameId) it.copy(avatar = avatar) else it }
            requests = requests.map { if (it.gameId == gameId) it.copy(avatar = avatar) else it }
            peers[gameId]?.let { peers[gameId] = it.copy(avatar = avatar) }
        }
    }

    // Kis ID ki chat abhi memory mein hai (0 = koi login nahi). Chat phone mein har ID ke naam se alag file mein rehti hai.
    var owner = 0L
        private set

    // Logout par: sirf memory saaf (phone ki file wahi rehti hai — wapas login par us ID ki chat phir aa jati hai).
    fun reset() {
        friends = emptyList()
        requests = emptyList()
        loaded = false
        threads.clear()
        unread.clear()
        peers.clear()
        openChatId = 0L
        owner = 0L
    }

    // Login par: pichle ID ki chat memory se hatao, is ID ki apni chat phone ki file se lao.
    fun switchUser(context: Context, gameId: Long) {
        appCtx = context.applicationContext
        if (owner == gameId) return
        reset()
        owner = gameId
        if (gameId != 0L) loadThreads()
    }

    // Admin ne is user ka Game ID badla: purane ID ki chat file naye ID ke naam se copy karo (apni chat na jaye).
    // Main thread par bulao.
    fun renameOwner(context: Context, oldId: Long, newId: Long) {
        if (oldId == 0L || newId == 0L || oldId == newId) return
        val ctx = context.applicationContext
        appCtx = ctx
        runCatching {
            val raw = ctx.getSharedPreferences("voiceludo_dm_$oldId", Context.MODE_PRIVATE).getString("threads", null)
            if (raw != null) {
                ctx.getSharedPreferences("voiceludo_dm_$newId", Context.MODE_PRIVATE).edit().putString("threads", raw).apply()
            }
        }
        if (owner == oldId) owner = newId // memory ki chat wahi rahe, sirf ID badle
    }

    private fun dmPrefs() = appCtx?.getSharedPreferences("voiceludo_dm_$owner", Context.MODE_PRIVATE)

    private fun saveThreads() {
        if (owner == 0L) return
        val p = dmPrefs() ?: return
        val root = JSONObject()
        threads.forEach { (gid, lines) ->
            if (lines.isEmpty()) return@forEach
            val arr = JSONArray()
            lines.forEach { l -> arr.put(JSONObject().put("m", l.fromMe).put("t", l.text).put("a", l.at)) }
            root.put(gid.toString(), arr)
        }
        p.edit().putString("threads", root.toString()).apply()
    }

    private fun loadThreads() {
        val raw = dmPrefs()?.getString("threads", null) ?: return
        runCatching {
            val root = JSONObject(raw)
            root.keys().forEach { k ->
                val gid = k.toLongOrNull() ?: return@forEach
                val arr = root.getJSONArray(k)
                threads[gid] = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    ServerMessage.DmLine(o.optBoolean("m"), o.optString("t"), o.optLong("a"))
                }
            }
        }
    }

    // ---- padhne wale helpers (Compose state, isliye UI khud update hoti hai) ----
    fun thread(gameId: Long): List<ServerMessage.DmLine> = threads[gameId] ?: emptyList()
    fun unreadOf(gameId: Long): Int = unread[gameId] ?: 0
    // Sab dosto ke milakar kitne message padhe nahi gaye — Social tab / nav icon ke red badge ke liye.
    // Sirf asli dosto ka (list mein jo dikhte hain); purane/anjaan ID ka bacha hua count badge mein nahi judta.
    fun totalUnread(): Int = friends.sumOf { unread[it.gameId] ?: 0 }
    fun peer(gameId: Long): ServerMessage.FriendItem? =
        friends.firstOrNull { it.gameId == gameId } ?: peers[gameId]

    // Unfriend: is ID ki saari chat (memory + phone ki file), unread aur naam/DP sab mitao, khuli chat band.
    fun forget(gameId: Long) {
        if (gameId == 0L) return
        threads.remove(gameId)
        unread.remove(gameId)
        peers.remove(gameId)
        saveThreads()
        removedGameId = gameId
    }

    // Jin se baat-cheet hui (naya message sabse upar) — Social > Messages tab ke liye.
    // Friend list aa chuki ho to sirf DOSTON ki chat (unfriend wale ki purani chat list mein nahi dikhti).
    fun chatPeers(): List<ServerMessage.FriendItem> {
        val friendIds = friends.map { it.gameId }.toSet()
        val fromThreads = threads.entries
            .filter { it.value.isNotEmpty() }
            .filter { !loaded || it.key in friendIds }
            .sortedByDescending { it.value.last().at }
            .mapNotNull { peer(it.key) }
        // Offline hone par aaye message: thread abhi load nahi hua, par unread hai — unhe bhi list mein upar dikhao.
        val extra = friends.filter { f -> unreadOf(f.gameId) > 0 && fromThreads.none { it.gameId == f.gameId } }
        return extra + fromThreads
    }

    fun lastText(gameId: Long): String = RoomCard.preview(thread(gameId).lastOrNull()?.text ?: "")

    // Aakhri baat-cheet kab hui (phone ki chat ya server ka "at") — room share list mein jin se baat hui wo upar
    fun lastChatAt(f: ServerMessage.FriendItem): Long = maxOf(thread(f.gameId).lastOrNull()?.at ?: 0L, f.at)

    // ---- DM chat screen ----
    fun openChat(gameId: Long) {
        openChatId = gameId
        if (unreadOf(gameId) > 0) BackendClient.dmRead(gameId)
        unread.remove(gameId)
    }

    fun closeChat(gameId: Long) {
        if (openChatId == gameId) openChatId = 0L
    }

    fun sendDm(gameId: Long, text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        // Foran apni screen par dikhao (optimistic); server alag se save + samne wale ko push karta hai.
        threads[gameId] = (thread(gameId) + ServerMessage.DmLine(true, t, System.currentTimeMillis())).takeLast(MAX_LINES)
        saveThreads()
        BackendClient.sendDm(gameId, t)
    }

    // ---- Friend requests ----
    fun accept(gameId: Long) {
        requests = requests.filter { it.gameId != gameId }
        BackendClient.respondFriend(gameId, true)
    }

    fun reject(gameId: Long) {
        requests = requests.filter { it.gameId != gameId }
        BackendClient.respondFriend(gameId, false)
    }

    private fun toast(text: String) {
        val c = appCtx ?: return
        Toast.makeText(c, text, Toast.LENGTH_SHORT).show()
    }

    private fun handle(msg: ServerMessage) {
        when (msg) {
            is ServerMessage.FriendList -> {
                friends = msg.friends
                requests = msg.requests
                loaded = true
                // Server ki ginti hi asal hai (offline aaye message bhi ginte hain). Jo chat abhi khuli hai uska unread 0.
                msg.friends.forEach { f ->
                    if (f.unread > 0 && f.gameId != openChatId) unread[f.gameId] = f.unread else unread.remove(f.gameId)
                }
            }
            is ServerMessage.FriendRequestIn -> {
                if (requests.none { it.gameId == msg.gameId }) {
                    requests = listOf(ServerMessage.FriendItem(msg.gameId, msg.name, msg.avatar, true, msg.at)) + requests
                }
                toast("${msg.name} sent you a friend request")
            }
            is ServerMessage.FriendAccepted -> {
                toast("${msg.name} accepted your friend request")
                BackendClient.requestFriendList(force = true)
            }
            is ServerMessage.FriendResult -> {
                if (msg.action == "delete") {
                    if (msg.ok) {
                        friends = friends.filter { it.gameId != msg.gameId }
                        forget(msg.gameId) // chat bhi phone se mitao
                    }
                    BackendClient.requestFriendList(force = true)
                } else if (msg.action == "report") {
                    // profile screen toast dikhati hai
                } else if (msg.action == "respond") {
                    requests = requests.filter { it.gameId != msg.gameId }
                    if (!msg.ok) toast(msg.message)
                    BackendClient.requestFriendList(force = true)
                } else if (msg.relation == "friend") {
                    // Samne wale ki request pehle se thi, Add Friend par seedha dost ban gaye.
                    BackendClient.requestFriendList(force = true)
                }
            }
            is ServerMessage.DmIn -> {
                peers[msg.gameId] = ServerMessage.FriendItem(msg.gameId, msg.name, msg.avatar, true, msg.at)
                threads[msg.gameId] = (thread(msg.gameId) + ServerMessage.DmLine(false, msg.text, msg.at)).takeLast(MAX_LINES)
                saveThreads()
                if (openChatId != msg.gameId) {
                    unread[msg.gameId] = unreadOf(msg.gameId) + 1
                    // Neeche kaala toast ("Naam: message") ab NAHI — sirf Messages par unread ginti badhti hai
                } else {
                    // Chat khuli hai: server ne +1 kiya tha, wapis 0 karwao
                    BackendClient.dmRead(msg.gameId)
                }
            }
            is ServerMessage.FriendRemoved -> {
                friends = friends.filter { it.gameId != msg.gameId }
                forget(msg.gameId)
            }
            is ServerMessage.DmHistory -> {
                // Ab dost nahi aur server par chat khali (unfriend par mit gayi thi): phone wali purani chat bhi mitao
                if (msg.messages.isEmpty() && loaded && friends.none { it.gameId == msg.gameId } && thread(msg.gameId).isNotEmpty()) {
                    forget(msg.gameId)
                }
                // Server sirf aakhri 60 deta hai; phone mein is se zyada purani chat ho to wahi rakho
                else if (msg.messages.size >= thread(msg.gameId).size) {
                    threads[msg.gameId] = msg.messages
                    saveThreads()
                }
            }
            is ServerMessage.DmResult -> toast(msg.message)
            is ServerMessage.DmGiftOk -> {
                // Gift chala gaya (server ne diamonds kaat liye): meri chat mein line
                threads[msg.gameId] = (thread(msg.gameId) + ServerMessage.DmLine(true, msg.text, if (msg.at > 0L) msg.at else System.currentTimeMillis())).takeLast(MAX_LINES)
                saveThreads()
            }
            is ServerMessage.Auth -> BackendClient.requestFriendList()
            else -> {}
        }
    }
}
