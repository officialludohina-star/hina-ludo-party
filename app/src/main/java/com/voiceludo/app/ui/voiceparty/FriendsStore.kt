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
    private var openChatId = 0L
    private var appCtx: Context? = null
    private var registered = false
    private val main = Handler(Looper.getMainLooper())

    fun ensure(context: Context) {
        appCtx = context.applicationContext
        if (registered) return
        registered = true
        BackendClient.addListener { msg -> main.post { handle(msg) } }
        BackendClient.requestFriendList()
    }

    // ---- padhne wale helpers (Compose state, isliye UI khud update hoti hai) ----
    fun thread(gameId: Long): List<ServerMessage.DmLine> = threads[gameId] ?: emptyList()
    fun unreadOf(gameId: Long): Int = unread[gameId] ?: 0
    // Sab dosto ke milakar kitne message padhe nahi gaye — Social tab / nav icon ke red badge ke liye.
    // Sirf asli dosto ka (list mein jo dikhte hain); purane/anjaan ID ka bacha hua count badge mein nahi judta.
    fun totalUnread(): Int = friends.sumOf { unread[it.gameId] ?: 0 }
    fun peer(gameId: Long): ServerMessage.FriendItem? =
        friends.firstOrNull { it.gameId == gameId } ?: peers[gameId]

    // Jin se baat-cheet hui (naya message sabse upar) — Social > Messages tab ke liye.
    fun chatPeers(): List<ServerMessage.FriendItem> {
        val fromThreads = threads.entries
            .filter { it.value.isNotEmpty() }
            .sortedByDescending { it.value.last().at }
            .mapNotNull { peer(it.key) }
        // Offline hone par aaye message: thread abhi load nahi hua, par unread hai — unhe bhi list mein upar dikhao.
        val extra = friends.filter { f -> unreadOf(f.gameId) > 0 && fromThreads.none { it.gameId == f.gameId } }
        return extra + fromThreads
    }

    fun lastText(gameId: Long): String = thread(gameId).lastOrNull()?.text ?: ""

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
                BackendClient.requestFriendList()
            }
            is ServerMessage.FriendResult -> {
                if (msg.action == "delete") {
                    if (msg.ok) friends = friends.filter { it.gameId != msg.gameId }
                    BackendClient.requestFriendList()
                } else if (msg.action == "report") {
                    // profile screen toast dikhati hai
                } else if (msg.action == "respond") {
                    requests = requests.filter { it.gameId != msg.gameId }
                    if (!msg.ok) toast(msg.message)
                    BackendClient.requestFriendList()
                } else if (msg.relation == "friend") {
                    // Samne wale ki request pehle se thi, Add Friend par seedha dost ban gaye.
                    BackendClient.requestFriendList()
                }
            }
            is ServerMessage.DmIn -> {
                peers[msg.gameId] = ServerMessage.FriendItem(msg.gameId, msg.name, msg.avatar, true, msg.at)
                threads[msg.gameId] = (thread(msg.gameId) + ServerMessage.DmLine(false, msg.text, msg.at)).takeLast(MAX_LINES)
                if (openChatId != msg.gameId) {
                    unread[msg.gameId] = unreadOf(msg.gameId) + 1
                    toast("${msg.name}: ${msg.text}")
                } else {
                    // Chat khuli hai: server ne +1 kiya tha, wapis 0 karwao
                    BackendClient.dmRead(msg.gameId)
                }
            }
            is ServerMessage.DmHistory -> threads[msg.gameId] = msg.messages
            is ServerMessage.DmResult -> toast(msg.message)
            is ServerMessage.Auth -> BackendClient.requestFriendList()
            else -> {}
        }
    }
}
