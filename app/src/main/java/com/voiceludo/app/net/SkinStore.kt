package com.voiceludo.app.net

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

// ============================================================================
// Ludo Skin — tukde (fragments) aur khule hue skins (backend skins.go). App sirf dikhati hai.
//   frags   = skin id -> kitne tukde jama ("10006" -> 7)
//   owned   = khule hue skins (default 10000 / 11000 / 12000 / 13000 hamesha)
//   need    = kitne tukde par skin khulta hai (default 20)
//   lastDrop= Gold Chest se abhi nikle tukde (Events screen popup dikhati hai, phir null)
// ============================================================================
data class SkinDrop(val id: String, val n: Long)

object SkinStore {
    var frags by mutableStateOf<Map<String, Long>>(emptyMap())
        private set
    var owned by mutableStateOf<Set<String>>(emptySet())
        private set
    var need by mutableStateOf(20L)
        private set
    var boardOpen by mutableStateOf(false)
        private set
    var useOpen by mutableStateOf(false)
        private set
    var lastDrop by mutableStateOf<SkinDrop?>(null)
    var notice by mutableStateOf<String?>(null)

    fun isDefault(id: String) = id.endsWith("000")
    fun has(id: String) = isDefault(id) || id in owned
    fun fragsOf(id: String): Long = frags[id] ?: 0L

    // Server ka har message yahan se guzarta hai (BackendClient.parse).
    fun ingest(obj: JSONObject) {
        when (obj.optString("type")) {
            "skins_state" -> {
                val f = HashMap<String, Long>()
                obj.optJSONObject("frags")?.let { o -> o.keys().forEach { k -> f[k] = o.optLong(k) } }
                frags = f
                val ow = HashSet<String>()
                obj.optJSONArray("owned")?.let { a -> for (i in 0 until a.length()) ow.add(a.optString(i)) }
                owned = ow
                need = obj.optLong("need", 20L).coerceAtLeast(1L)
                boardOpen = obj.optBoolean("board_open", false)
                useOpen = obj.optBoolean("use_open", false)
            }
            "skins_unlocked" -> notice = obj.optString("name").ifBlank { "Skin" } + " unlocked!"
            "skins_error" -> notice = obj.optString("message").ifBlank { "Something went wrong" }
            "events_state" -> {
                val c = obj.optJSONObject("claim") ?: return
                val id = c.optString("frag_id")
                val n = c.optLong("frag_n")
                if (id.isNotBlank() && n > 0L) lastDrop = SkinDrop(id, n)
            }
        }
    }
}
