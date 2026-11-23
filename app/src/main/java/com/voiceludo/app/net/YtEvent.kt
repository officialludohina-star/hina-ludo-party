package com.voiceludo.app.net

import org.json.JSONObject

// Server ke YouTube sync events (yt_load | yt_play | yt_pause | yt_seek | yt_sync).
// Backend (youtube.go: ytEventMsg) ke asli field names: type, room_id, video_id, position, playing, server_ts, seq,
// by_game_id, by_name, sync, title. (Pehle yahan roomId / autoplay / serverTs padhe ja rahe the — wo server kabhi
// bhejta hi nahi, is liye room check fail hota tha aur remote events chup-chaap gum ho jate the.)
// Purane camelCase naam bhi accept hain (fallback).
data class YtEvent(
    val type: String,
    val roomId: String,
    val senderId: String,   // bhejne wale ka game ID (string), na ho to ""
    val videoId: String,
    val position: Double,   // seconds
    val autoplay: Boolean,  // server ka "playing": yt_load/yt_seek par video chal rahi hai ya ruki
    val title: String,
    val serverTs: Long,     // server ka time, epoch MILLISECONDS
    val seq: Long,          // room ke andar badhta hua number; purane events ignore karne ke liye
    val sync: Boolean = false // true = late-join / reconnect snapshot (poora state)
)

internal fun parseYtEvent(o: JSONObject): YtEvent {
    val byGameId = o.optLong("by_game_id", 0L)
    return YtEvent(
        type = o.optString("type"),
        roomId = o.optString("room_id").ifEmpty { o.optString("roomId") },
        senderId = if (byGameId > 0L) byGameId.toString() else o.optString("senderId"),
        videoId = o.optString("video_id"),
        position = o.optDouble("position", 0.0).let { if (it.isNaN() || it.isInfinite()) 0.0 else it },
        autoplay = if (o.has("playing")) o.optBoolean("playing", false) else o.optBoolean("autoplay", false),
        title = o.optString("title"),
        serverTs = if (o.has("server_ts")) o.optLong("server_ts", 0L) else o.optLong("serverTs", 0L),
        seq = o.optLong("seq", 0L),
        sync = o.optBoolean("sync", false)
    )
}
