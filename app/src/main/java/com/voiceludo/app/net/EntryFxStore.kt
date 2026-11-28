package com.voiceludo.app.net

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

// ============================================================================
// Entry Effects — room mein aate waqt dikhne wali patti (backend entryfx.go). App sirf dikhati hai.
//   list    = saare effects + har ek ke liye Royal level jo chahiye aur ye user use kar sakta hai ya nahi
//   active  = maine jo chuna ("" = default: apne Royal level ki patti)
//   fxOf    = room mein kisi bhi Game ID ka join ke waqt chuna hua effect (party_join se aata hai)
// ============================================================================

data class EntryFxInfo(val id: String, val need: Int, val owned: Boolean)

object EntryFxStore {
    const val BANNER_RED = "banner_red"

    var list by mutableStateOf<List<EntryFxInfo>>(emptyList())
        private set
    var active by mutableStateOf("")
        private set
    var royal by mutableStateOf(0)
        private set

    private val byGameId = mutableStateMapOf<Long, String>()

    fun fxOf(gameId: Long): String = if (gameId == 0L) "" else (byGameId[gameId] ?: "")

    // Server ka har message yahan se guzarta hai (BackendClient.parse).
    fun ingest(obj: JSONObject) {
        when (obj.optString("type")) {
            "entryfx_state" -> {
                val arr = obj.optJSONArray("list")
                val out = ArrayList<EntryFxInfo>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        out.add(EntryFxInfo(o.optString("id"), o.optInt("need"), o.optBoolean("owned")))
                    }
                }
                list = out
                active = obj.optString("active")
                royal = obj.optInt("royal")
            }
            "party_join" -> {
                val gid = obj.optLong("game_id")
                if (gid != 0L) {
                    val fx = obj.optString("entry_fx")
                    if (fx.isBlank()) byGameId.remove(gid) else byGameId[gid] = fx
                }
            }
        }
    }
}
