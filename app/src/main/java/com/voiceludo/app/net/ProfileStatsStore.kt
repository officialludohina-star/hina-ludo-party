package com.voiceludo.app.net

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

// Apni Profile page ke liye: level + XP aur Ludo ke wins (server: profile_stats.go -> "my_profile_stats").
object ProfileStatsStore {
    var level by mutableStateOf(1L)
        private set
    var xp by mutableStateOf(0L)
        private set
    var xpNext by mutableStateOf(0L)
        private set
    var wins by mutableStateOf(0L)
        private set
    var games by mutableStateOf(0L)
        private set
    var winRateX10 by mutableStateOf(0L)   // 479 = 47.9%
        private set

    fun ingest(obj: JSONObject) {
        if (obj.optString("type") != "my_profile_stats") return
        level = obj.optLong("level", 1L)
        xp = obj.optLong("xp")
        xpNext = obj.optLong("xp_next")
        wins = obj.optLong("wins")
        games = obj.optLong("games")
        winRateX10 = obj.optLong("win_rate_x10")
    }
}
