package com.voiceludo.app.net

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

// League (server: league.go). league 0..5 = Bronze, Silver, Gold, Platinum, Diamond, Legend
object LeagueStore {
    data class Row(
        val rank: Int, val gameId: Long, val name: String, val avatar: String, val frame: String,
        val flagIcon: String, val royal: Int, val coins: Long, val bot: Boolean
    )

    var loaded by mutableStateOf(false); private set
    var league by mutableStateOf(0); private set
    var best by mutableStateOf(0); private set
    var rank by mutableStateOf(0); private set
    var globalRank by mutableStateOf(0); private set // 0 = 1000+
    var coins by mutableStateOf(0L); private set
    var stars by mutableStateOf(0L); private set
    var endsAt by mutableStateOf(0L); private set

    var listLeague by mutableStateOf(0); private set
    var rows by mutableStateOf<List<Row>>(emptyList()); private set
    var meRank by mutableStateOf(0); private set
    var meCoins by mutableStateOf(0L); private set
    var listLoaded by mutableStateOf(false); private set

    fun refresh() = BackendClient.leagueInfo()

    fun openList(l: Int) {
        listLoaded = false
        BackendClient.leagueList(l)
    }

    fun ingest(obj: JSONObject) {
        when (obj.optString("type")) {
            "league_info" -> {
                league = obj.optInt("league"); best = maxOf(obj.optInt("best"), league)
                rank = obj.optInt("rank"); globalRank = obj.optInt("global_rank")
                coins = obj.optLong("coins"); stars = obj.optLong("stars"); endsAt = obj.optLong("ends_at")
                loaded = true
            }
            // Kisi ki DP hat gayi (Official ki report) ya wapas aayi: list mein foran badlo
            "user_dp" -> {
                val gid = obj.optLong("game_id"); val av = obj.optString("avatar")
                if (gid != 0L) rows = rows.map { if (it.gameId == gid) it.copy(avatar = av) else it }
            }
            "league_list" -> {
                listLeague = obj.optInt("league"); endsAt = obj.optLong("ends_at"); stars = obj.optLong("stars")
                val arr = obj.optJSONArray("rows")
                rows = (0 until (arr?.length() ?: 0)).map { i ->
                    val o = arr!!.getJSONObject(i)
                    Row(
                        o.optInt("rank"), o.optLong("game_id"), o.optString("name"), o.optString("avatar"), o.optString("frame"),
                        o.optString("flag_icon"), o.optInt("royal"), o.optLong("coins"), o.optBoolean("bot")
                    )
                }
                val me = obj.optJSONObject("me")
                meRank = me?.optInt("rank") ?: 0
                meCoins = me?.optLong("coins") ?: 0L
                listLoaded = true
            }
        }
    }
}
