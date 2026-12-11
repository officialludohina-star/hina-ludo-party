package com.voiceludo.app.net

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

// ============================================================================
// "Coming soon" items jo ab DIAMONDS se khareed kar lagaye jaate hain (backend soon_items.go):
//   fx_*   = Entry Effects ke naye banners (room mein aate waqt)
//   card_* = Profile Cards (room mein DP par tap wale card ke peeche)
//   veh_*  = Royal Vehicle (room mein aate waqt poori screen par gaadi)
// Admin panel > Coming soon: jin Game IDs ko likha (ya "Sab ke liye kholo") wahi khareed sakte hain; qeemat bhi wahin se.
// ============================================================================

data class SoonItemInfo(val id: String, val kind: String, val price: Long, val owned: Boolean, val sale: Boolean, val royal: Int = 0, val always: Boolean = false) // royal = sirf is Royal se (0 = sab); always = "Coming soon" nahi, sab khareed sakte

object SoonStore {
    var loaded by mutableStateOf(false)
        private set
    // Server ke hisaab se kya yeh user khareed sakta hai (soon_open_all / soon_test_ids)
    var open by mutableStateOf(false)
        private set
    var items by mutableStateOf<Map<String, SoonItemInfo>>(emptyMap())
        private set
    var fx by mutableStateOf("")
        private set
    var card by mutableStateOf("")
        private set
    var vehicle by mutableStateOf("")
        private set
    // Khareedne ka jawab aane tak button par "..." (do baar na kate)
    var busy by mutableStateOf("")

    private val cardByGameId = mutableStateMapOf<Long, String>()
    private val vehicleByGameId = mutableStateMapOf<Long, String>()

    fun item(id: String): SoonItemInfo? = items[id]

    // Room mein kisi ka laga hua profile card ("" = koi nahi) — party_user_card se aata hai
    fun cardOf(gameId: Long): String {
        if (gameId == 0L) return ""
        if (gameId == BackendClient.gameId && loaded) return card
        return cardByGameId[gameId] ?: ""
    }

    // Room mein aate waqt us user ki gaadi ("" = koi nahi) — party_join se aata hai
    fun vehicleOf(gameId: Long): String = if (gameId == 0L) "" else (vehicleByGameId[gameId] ?: "")

    fun ingest(obj: JSONObject) {
        when (obj.optString("type")) {
            "soon_state" -> {
                val arr = obj.optJSONArray("items")
                val out = LinkedHashMap<String, SoonItemInfo>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id")
                        if (id.isBlank()) continue
                        out[id] = SoonItemInfo(id, o.optString("kind"), o.optLong("price"), o.optBoolean("owned"), o.optBoolean("sale", true), o.optInt("royal", 0), o.optBoolean("always", false))
                    }
                }
                items = out
                open = obj.optBoolean("open")
                fx = obj.optString("fx")
                card = obj.optString("card")
                vehicle = obj.optString("vehicle")
                loaded = true
                busy = ""
                val me = BackendClient.gameId
                if (me != 0L) {
                    if (card.isBlank()) cardByGameId.remove(me) else cardByGameId[me] = card
                }
            }
            "entryfx_state" -> fx = obj.optString("active").takeIf { it.startsWith("fx_") } ?: ""
            "party_user_card" -> {
                val gid = obj.optLong("game_id")
                if (gid != 0L) {
                    val c = obj.optString("card")
                    if (c.isBlank()) cardByGameId.remove(gid) else cardByGameId[gid] = c
                }
            }
            "party_join" -> {
                val gid = obj.optLong("game_id")
                if (gid != 0L) {
                    val v = obj.optString("vehicle")
                    if (v.isBlank()) vehicleByGameId.remove(gid) else vehicleByGameId[gid] = v
                }
            }
        }
    }
}
