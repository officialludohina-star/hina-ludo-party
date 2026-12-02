package com.voiceludo.app.net

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

// ============================================================================
// Magic Card — sab kuch server se (backend party_magic.go). App sirf dikhati hai.
//   cards   = server ki list: har card ki id + qeemat (diamonds). Qeemat server tay karta hai (100 / 170, panel se badal sakti hai).
//   cardOf  = abhi kis Game ID ki mic seat par kaun sa Magic Card laga hai ("" = koi nahi). Server party_state mein har seat ke saath bhejta hai.
//   Card 10 minute ka hota hai: server har seat ke saath "magic_left" (second) bhejta hai; app usi waqt par khud hata deti hai.
//   announce = abhi abhi laga card (server "party_magic") — room mein sab ke saamne bada dikhta hai (MagicAnnounceOverlay).
// ============================================================================
data class MagicItem(val id: String, val price: Long)

// Room mein abhi laga Magic Card: kaun sa, kis ne, kis par, kitni der ke liye. nonce = har naye card par naya.
data class MagicAnnounce(val card: String, val byName: String, val toName: String, val toGameId: Long, val seconds: Long, val nonce: Long)

object MagicStore {
    var cards by mutableStateOf<List<MagicItem>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set

    private val bySeat = mutableStateMapOf<Long, String>()
    private val untilMs = HashMap<Long, Long>() // Game ID -> card kab khatam (phone ka waqt, ms)
    private val main = Handler(Looper.getMainLooper())
    private val expireTask = Runnable { purgeExpired() }

    var announce by mutableStateOf<MagicAnnounce?>(null)
        private set

    fun cardOf(gameId: Long): String = if (gameId == 0L) "" else (bySeat[gameId] ?: "")

    // Card ke kitne second baqi (0 = koi card nahi)
    fun secondsLeft(gameId: Long): Long {
        val u = untilMs[gameId] ?: return 0L
        return ((u - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
    }

    fun clearAnnounce(nonce: Long) {
        if (announce?.nonce == nonce) announce = null
    }

    // Waqt khatam wale cards hatao, phir agle khatam hone wale card ke waqt par dobara chalo
    private fun purgeExpired() {
        main.removeCallbacks(expireTask)
        val now = System.currentTimeMillis()
        untilMs.entries.filter { it.value <= now }.map { it.key }.forEach { g -> untilMs.remove(g); bySeat.remove(g) }
        untilMs.values.minOrNull()?.let { next -> main.postDelayed(expireTask, (next - now).coerceAtLeast(250L)) }
    }

    fun ingest(obj: JSONObject) {
        when (obj.optString("type")) {
            "magic_list" -> {
                val arr = obj.optJSONArray("cards")
                val list = ArrayList<MagicItem>()
                if (arr != null) for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isNotBlank()) list.add(MagicItem(id, o.optLong("price")))
                }
                cards = list
                loaded = true
            }
            "party_magic" -> {
                val card = obj.optString("card")
                if (card.isNotBlank()) announce = MagicAnnounce(
                    card = card,
                    byName = obj.optString("by_name"),
                    toName = obj.optString("to_name"),
                    toGameId = obj.optLong("to_game_id"),
                    seconds = obj.optLong("seconds", 600L),
                    nonce = System.nanoTime()
                )
            }
            "party_state" -> {
                // Poora snapshot: jo seat khali ho gayi / jis ka card hat gaya uska card bhi hatao.
                // (Card server par user ke saath 10 min rehta hai — wo mic par wapis aaye to snapshot mein phir aa jata hai.)
                val now = System.currentTimeMillis()
                val fresh = HashMap<Long, Pair<String, Long>>()
                val seats = obj.optJSONArray("seats")
                if (seats != null) for (i in 0 until seats.length()) {
                    val o = seats.optJSONObject(i) ?: continue
                    val gid = o.optLong("game_id")
                    val card = o.optString("magic")
                    // Purana server magic_left nahi bhejta: tab 10 min maan lo
                    val left = o.optLong("magic_left", 600L)
                    if (o.optBoolean("taken") && gid != 0L && card.isNotBlank() && left > 0L) fresh[gid] = card to (now + left * 1000L)
                }
                bySeat.keys.toList().forEach { if (it !in fresh) { bySeat.remove(it); untilMs.remove(it) } }
                fresh.forEach { (g, cu) ->
                    if (bySeat[g] != cu.first) bySeat[g] = cu.first
                    untilMs[g] = cu.second
                }
                purgeExpired()
            }
        }
    }
}
