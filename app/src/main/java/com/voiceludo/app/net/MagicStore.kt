package com.voiceludo.app.net

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

// ============================================================================
// Magic Card — sab kuch server se (backend party_magic.go). App sirf dikhati hai.
//   cards   = server ki list: har card ki id + qeemat (diamonds). Qeemat server tay karta hai (100 / 170, panel se badal sakti hai).
//   cardOf  = abhi kis Game ID ki mic seat par kaun sa Magic Card laga hai ("" = koi nahi). Server party_state mein har seat ke saath bhejta hai.
// ============================================================================
data class MagicItem(val id: String, val price: Long)

object MagicStore {
    var cards by mutableStateOf<List<MagicItem>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set

    private val bySeat = mutableStateMapOf<Long, String>()

    fun cardOf(gameId: Long): String = if (gameId == 0L) "" else (bySeat[gameId] ?: "")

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
            "party_state" -> {
                // Poora snapshot: jo seat khali ho gayi / jis ka card hat gaya uska card bhi hatao
                val fresh = HashMap<Long, String>()
                val seats = obj.optJSONArray("seats")
                if (seats != null) for (i in 0 until seats.length()) {
                    val o = seats.optJSONObject(i) ?: continue
                    val gid = o.optLong("game_id")
                    val card = o.optString("magic")
                    if (o.optBoolean("taken") && gid != 0L && card.isNotBlank()) fresh[gid] = card
                }
                bySeat.keys.toList().forEach { if (it !in fresh) bySeat.remove(it) }
                fresh.forEach { (g, c) -> if (bySeat[g] != c) bySeat[g] = c }
            }
        }
    }
}
