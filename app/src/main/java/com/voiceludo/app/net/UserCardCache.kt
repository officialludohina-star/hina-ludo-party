package com.voiceludo.app.net

import org.json.JSONObject

// Room card (DP par tap) ke badges (gender, level, Royal, VIP) ka yaad-dasht: card turant poora dikhe,
// server ka jawab aane ka intezar na karna pade. Room mein dakhil hote hi apna card pehle se mangwa lete hain.
object UserCardCache {
    data class Entry(val gender: String, val level: Long, val royal: Int, val vip: String, val official: Boolean = false)

    val map = HashMap<Long, Entry>()

    fun ingest(obj: JSONObject) {
        if (obj.optString("type") != "party_user_card") return
        val id = obj.optLong("game_id")
        if (id == 0L) return
        map[id] = Entry(obj.optString("gender", "male"), obj.optLong("level", 1), obj.optInt("royal"), obj.optString("vip"), obj.optBoolean("official_user", false))
    }
}
