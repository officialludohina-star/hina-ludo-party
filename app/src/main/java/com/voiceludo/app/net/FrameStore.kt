package com.voiceludo.app.net

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

// ============================================================================
// Profile frames — sab kuch server se (backend frames.go). App sirf dikhati hai.
//   frames  = mere frames ki poori list + har ek ka rule (gift / vip / royal / diamonds / coins / free) aur khula hai ya nahi
//   active  = maine jo frame lagaya hai ("" = koi nahi / Classic)
//   frameOf = room / game mein kisi bhi Game ID ka laga hua frame (server seats, join, card, live badlav bhejta hai)
// ============================================================================

data class FrameInfo(
    val id: String,
    val kind: String,        // free | gift | vip | royal | diamonds | coins | off
    val value: String,       // gift id ya vip tier ("knight" / "baron")
    val amount: Long,        // royal level ya qeemat
    val owned: Boolean,      // yeh user abhi isse laga sakta hai
    val giftName: String = "",
    val giftPrice: Long = 0L
)

object FrameStore {
    var frames by mutableStateOf<List<FrameInfo>>(emptyList())
        private set
    var active by mutableStateOf("")
        private set

    private val byGameId = mutableStateMapOf<Long, String>()

    fun frameOf(gameId: Long): String = if (gameId == 0L) "" else (byGameId[gameId] ?: "")

    fun info(id: String): FrameInfo? = frames.firstOrNull { it.id == id }

    private fun put(gameId: Long, frame: String) {
        if (gameId == 0L) return
        if (frame.isBlank()) byGameId.remove(gameId) else byGameId[gameId] = frame
    }

    // Server ka har message yahan se guzarta hai (BackendClient.parse). Sirf frame se jude message / fields uthata hai.
    fun ingest(obj: JSONObject) {
        when (obj.optString("type")) {
            "frames_state" -> {
                val arr = obj.optJSONArray("frames")
                val list = ArrayList<FrameInfo>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        list.add(
                            FrameInfo(
                                id = o.optString("id"), kind = o.optString("kind"), value = o.optString("val"),
                                amount = o.optLong("amount"), owned = o.optBoolean("owned"),
                                giftName = o.optString("gift_name"), giftPrice = o.optLong("gift_price")
                            )
                        )
                    }
                }
                frames = list
                active = obj.optString("active")
                put(BackendClient.gameId, active)
            }
            "party_frame", "party_join", "party_user_card", "user_profile" ->
                put(obj.optLong("game_id"), obj.optString("frame"))
            "party_state" -> {
                val seats = obj.optJSONArray("seats")
                if (seats != null) for (i in 0 until seats.length()) {
                    val o = seats.optJSONObject(i) ?: continue
                    if (o.optBoolean("taken")) put(o.optLong("game_id"), o.optString("frame"))
                }
                val users = obj.optJSONArray("users")
                if (users != null) for (i in 0 until users.length()) {
                    val o = users.optJSONObject(i) ?: continue
                    put(o.optLong("game_id"), o.optString("frame"))
                }
            }
        }
    }
}
