package com.voiceludo.app.net

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

// ============================================================================
// ClientCache — server ke "dobara-dobara maange jane wale" jawabon ka yaad-dasht.
//
// Is app ka Firestore SIRF Go backend (Railway) ke andar hai; app ke paas koi Firestore SDK / listener nahi.
// Har read asal mein ek WebSocket request (user_profile, party_user_card, friend_list, league_list ...) se
// shuru hota hai. Isliye yahan jawab (raw JSON) TTL ke sath memory + SharedPreferences mein rakhe jate hain,
// aur TTL ke andar wahi request dobara aaye to server ko bheje bina purana jawab "replay" hota hai
// (BackendClient.cachedRequest). Real-time cheezein (game, voice, room state, chat, gifts, YouTube) yahan se
// KABHI nahi guzarti.
//
//  * Har account (Game ID) ka cache alag file mein — doosra ID usi phone par login kare to kuch share nahi hota.
//  * Logout par us ID ka disk cache bhi saaf (SessionStore.clear -> onLogout).
//  * "Not found" jawab (user nahi mila) bhi cache hote hain, chhoti TTL (5 min) ke sath.
//  * Server ka push / user ka edit aate hi related entries foran invalidate (onServerMessage / onProfileEdited ...).
// ============================================================================
object ClientCache {
    // ---- TTLs ----
    const val TTL_PROFILE = 5 * 60_000L        // user_profile / party_user_card (naam, DP, badge, level)
    const val TTL_NOT_FOUND = 5 * 60_000L      // "user/asset nahi mila" — chhota negative cache
    const val TTL_SEARCH = 60_000L             // search_user (found) — relation badal sakti hai
    const val TTL_FRAMES = 10 * 60_000L        // frames_state (kaun sa frame khula / laga)
    const val TTL_LEAGUE_INFO = 3 * 60_000L
    const val TTL_LEAGUE_LIST = 5 * 60_000L    // server khud 4 ghante ka snapshot rakhta hai
    const val TTL_MY_STATS = 60_000L           // my_profile_stats (level / XP / wins)
    const val TTL_USER_GIFTS = 2 * 60_000L
    const val TTL_TROPHY = 2 * 60_000L
    const val TTL_STATIC = 30 * 60_000L        // party_gifts (gift list + prices) — static config
    const val TTL_FRIEND_LIST = 2 * 60_000L    // sirf "dobara na maango" gate — jawab replay nahi hota (neeche dekho)

    private const val MAX_MEM = 400
    private const val MAX_DISK_ENTRY = 96 * 1024
    private const val INFLIGHT_MS = 6_000L

    private class Entry(val raw: String, val at: Long, val ttl: Long) {
        fun fresh(now: Long) = now - at in 0 until ttl
    }

    private fun newMap() = object : LinkedHashMap<String, Entry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?) = size > MAX_MEM
    }

    private val lock = Any()
    private val userMem = newMap()     // is account ke entries
    private val sharedMem = newMap()   // sab accounts ke liye ek jaise (static config)
    private val inflight = HashMap<String, Long>()

    private var app: Context? = null
    private var userPrefs: SharedPreferences? = null
    private var sharedPrefs: SharedPreferences? = null
    @Volatile private var owner = 0L

    // friend_list ka jawab replay nahi hota (unread badge / online server-truth hain), sirf yeh gate hai:
    // list pichle TTL mein aa chuki ho aur beech mein koi friend event na aaya ho to dobara server se nahi maangte.
    @Volatile private var friendListAt = 0L

    // Royal / VIP badalne ka pata lagane ke liye (shop_state mein aate hain)
    @Volatile private var lastBadgeSig: String? = null

    // App ka context (MainActivity ne init kiya hua) — BackendClient local DP saaf karne ke liye use karta hai.
    fun appContext(): Context? = app

    // ------------------------------------------------------------------ setup

    fun init(ctx: Context) {
        if (app != null) return
        app = ctx.applicationContext
        sharedPrefs = app!!.getSharedPreferences("vp_cache_shared", Context.MODE_PRIVATE)
        synchronized(lock) { load(sharedPrefs!!, sharedMem) }
    }

    // Login / restoreSession par: is Game ID ka apna cache (disk se) lagao. ID badli to pichla memory se hat jata hai.
    fun bind(gameId: Long) {
        val ctx = app ?: return
        if (gameId == 0L || owner == gameId) return
        synchronized(lock) {
            owner = gameId
            userMem.clear()
            inflight.clear()
            friendListAt = 0L
            lastBadgeSig = null
            userPrefs = ctx.getSharedPreferences("vp_cache_u_$gameId", Context.MODE_PRIVATE)
            load(userPrefs!!, userMem)
        }
    }

    // Logout par (SessionStore.clear): memory + is ID ki disk file dono saaf.
    fun onLogout() {
        synchronized(lock) {
            userPrefs?.edit()?.clear()?.apply()
            userPrefs = null
            userMem.clear()
            inflight.clear()
            owner = 0L
            friendListAt = 0L
            lastBadgeSig = null
        }
    }

    private fun load(p: SharedPreferences, into: MutableMap<String, Entry>) {
        val now = System.currentTimeMillis()
        val dead = ArrayList<String>()
        for ((k, v) in p.all) {
            val s = v as? String ?: continue
            val a = s.split('|', limit = 3)
            val e = if (a.size == 3) {
                val at = a[0].toLongOrNull(); val ttl = a[1].toLongOrNull()
                if (at != null && ttl != null) Entry(a[2], at, ttl) else null
            } else null
            if (e != null && e.fresh(now)) into[k] = e else dead.add(k)
        }
        if (dead.isNotEmpty()) p.edit().apply { dead.forEach { remove(it) } }.apply()
    }

    // ------------------------------------------------------------------ read / write

    fun get(key: String, shared: Boolean = false): String? {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val m = if (shared) sharedMem else userMem
            if (!shared && owner == 0L) return null
            val e = m[key] ?: return null
            if (e.fresh(now)) return e.raw
            m.remove(key)
            (if (shared) sharedPrefs else userPrefs)?.edit()?.remove(key)?.apply()
            return null
        }
    }

    fun put(key: String, raw: String, ttlMs: Long, shared: Boolean = false) {
        synchronized(lock) {
            if (!shared && owner == 0L) return
            val e = Entry(raw, System.currentTimeMillis(), ttlMs)
            (if (shared) sharedMem else userMem)[key] = e
            if (raw.length <= MAX_DISK_ENTRY) {
                (if (shared) sharedPrefs else userPrefs)?.edit()?.putString(key, "${e.at}|${e.ttl}|$raw")?.apply()
            }
            inflight.remove(key)
        }
    }

    fun invalidate(key: String, shared: Boolean = false) {
        synchronized(lock) {
            (if (shared) sharedMem else userMem).remove(key)
            (if (shared) sharedPrefs else userPrefs)?.edit()?.remove(key)?.apply()
            inflight.remove(key)
        }
    }

    fun invalidatePrefix(prefix: String, shared: Boolean = false) {
        synchronized(lock) {
            val m = if (shared) sharedMem else userMem
            val p = if (shared) sharedPrefs else userPrefs
            val keys = m.keys.filter { it.startsWith(prefix) }
            keys.forEach { m.remove(it); inflight.remove(it) }
            // disk par bhi (memory mein na aayi hui purani entries ho sakti hain)
            if (p != null) {
                val ks = p.all.keys.filter { it.startsWith(prefix) }
                if (ks.isNotEmpty()) p.edit().apply { ks.forEach { remove(it) } }.apply()
            }
        }
    }

    // ------------------------------------------------------------------ in-flight gate (ek jaisi request do baar nahi)

    fun inFlight(key: String): Boolean = synchronized(lock) {
        val t = inflight[key] ?: return false
        if (System.currentTimeMillis() - t < INFLIGHT_MS) true else { inflight.remove(key); false }
    }

    fun markSent(key: String) { synchronized(lock) { inflight[key] = System.currentTimeMillis() } }

    // Socket toot'ne par: raste mein padi requests mar gayi, naye sire se maangni parengi.
    fun clearInFlight() { synchronized(lock) { inflight.clear() } }

    fun friendListFresh(): Boolean = System.currentTimeMillis() - friendListAt in 0 until TTL_FRIEND_LIST

    // ------------------------------------------------------------------ invalidation (user edit / royal / VIP / game end)

    // Apna naam / DP / bio / gender / flag badla.
    fun onProfileEdited() = invalidateMine()

    // Apna frame badla / khareeda.
    fun onFrameChanged() {
        invalidate("frames_get")
        invalidateMine()
    }

    // Game khatam: wins / XP / league coins badal gaye.
    fun onGameFinished() {
        invalidate("my_profile_stats")
        invalidate("league_info")
        invalidatePrefix("league_list:")
    }

    // Apni profile / card / frames / league (Royal-VIP badge wahin dikhte hain) — foran.
    fun invalidateMine() {
        val me = BackendClient.gameId
        if (me != 0L) {
            invalidate("user_profile:$me")
            invalidate("party_user_card:$me")
        }
        invalidate("frames_get")
        invalidate("my_profile_stats")
        invalidate("league_info")
        invalidatePrefix("league_list:")
    }

    // Kisi bhi user (Game ID) ki cached profile + card
    fun invalidateUser(gameId: Long) {
        if (gameId == 0L) return
        invalidate("user_profile:$gameId")
        invalidate("party_user_card:$gameId")
    }

    // Royal / VIP badla: apna card (UserCardCache) foran taaza — badge turant badal jaye, TTL ka intezar nahi.
    private fun refreshMyCard() {
        val me = BackendClient.gameId
        if (me != 0L) BackendClient.partyUserCard(me, force = true)
    }

    // Admin panel mein Save: static config dobara
    fun onConfigUpdated() {
        invalidatePrefix("", shared = true)
        AssetNegativeCache.clear()
    }

    // ------------------------------------------------------------------ server ke har JSON message ke liye (BackendClient.parse)
    // OkHttp thread par chalta hai, notify() se PEHLE — isliye UI ki agli request hamesha taza data par jati hai.

    fun onServerMessage(obj: JSONObject, raw: String) {
        val now = System.currentTimeMillis()
        when (obj.optString("type")) {
            "auth" -> {
                bind(obj.optLong("game_id"))
                friendListAt = 0L // naye connection par unread / online server se dobara
            }
            // ---- jawab cache karo ----
            "user_profile" -> {
                val gid = obj.optLong("game_id")
                if (gid != 0L) put("user_profile:$gid", raw, if (obj.optBoolean("found", false)) TTL_PROFILE else TTL_NOT_FOUND)
            }
            "party_user_card" -> {
                val gid = obj.optLong("game_id")
                if (gid != 0L) put("party_user_card:$gid", raw, TTL_PROFILE)
            }
            "user_search" -> {
                val q = obj.optString("query").trim().lowercase()
                if (q.isNotEmpty()) put("search_user:$q", raw, if (obj.optBoolean("found", false)) TTL_SEARCH else TTL_NOT_FOUND)
            }
            "league_info" -> put("league_info", raw, TTL_LEAGUE_INFO)
            "league_list" -> put("league_list:${obj.optInt("league")}", raw, TTL_LEAGUE_LIST)
            "my_profile_stats" -> put("my_profile_stats", raw, TTL_MY_STATS)
            "frames_state" -> put("frames_get", raw, TTL_FRAMES)
            "party_gifts" -> put("party_gifts", raw, TTL_STATIC, shared = true)
            "party_user_gifts" -> {
                val gid = obj.optLong("game_id")
                if (gid != 0L) put("party_user_gifts:$gid", raw, TTL_USER_GIFTS)
            }
            "party_trophy" -> put("party_trophy:${obj.optString("mode", "24h")}", raw, TTL_TROPHY)
            "friend_list" -> {
                friendListAt = now
                synchronized(lock) { inflight.remove("friend_list") }
            }

            // ---- badalne wali cheezein: foran invalidate ----
            // Official ki report se kisi ki DP hat gayi (ya wapas aayi): us user ka card / profile, league + trophy lists,
            // search aur friend list purani DP ke sath replay na hon.
            "user_dp" -> {
                invalidateUser(obj.optLong("game_id"))
                invalidatePrefix("league_list:")
                invalidatePrefix("party_trophy:")
                invalidatePrefix("search_user:")
                invalidatePrefix("party_user_gifts:")
                invalidate("league_info")
                friendListAt = 0L
            }
            "profile" -> if (obj.has("dp_disabled")) invalidateMine() // meri DP server ne hatayi / lautayi
            "party_frame" -> invalidateUser(obj.optLong("game_id"))
            "party_gift" -> {
                val me = BackendClient.gameId
                val from = obj.optLong("game_id"); val to = obj.optLong("to_game_id")
                invalidate("party_user_gifts:$to")
                invalidatePrefix("party_trophy:")
                if (me != 0L && (from == me || to == me)) { invalidate("frames_get"); invalidate("my_profile_stats") }
            }
            "vip_activated", "royal_state" -> { invalidateMine(); refreshMyCard() }
            "shop_state" -> {
                // Royal level ya VIP (active/tier) badla to apni cached profile/card/frames purani — foran hatao.
                val vip = obj.optJSONObject("vip")
                val sig = "${obj.optJSONObject("royal")?.optInt("level") ?: 0}|${vip?.optBoolean("active") ?: false}|${vip?.optString("tier") ?: ""}"
                val prev = lastBadgeSig
                lastBadgeSig = sig
                if (prev != null && prev != sig) { invalidateMine(); refreshMyCard() }
            }
            // relation (friend / pending / none) badli — us user ki profile + search purani
            "friend_result", "friend_accepted", "friend_request_in" -> {
                val gid = obj.optLong("game_id")
                invalidate("user_profile:$gid")
                invalidatePrefix("search_user:")
                friendListAt = 0L
            }
        }
    }
}
