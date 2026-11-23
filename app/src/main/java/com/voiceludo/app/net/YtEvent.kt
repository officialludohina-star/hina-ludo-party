package com.voiceludo.app.net

import org.json.JSONObject

// Server ke YouTube sync events (yt_load | yt_play | yt_pause | yt_seek | yt_sync).
// Field names backend protocol ke hisaab se hain: type, roomId, senderId, video_id,
// position, autoplay, title, serverTs, seq.
data class YtEvent(
    val type: String,
    val roomId: String,
    val senderId: String,
    val videoId: String,
    val position: Double,   // seconds
    val autoplay: Boolean,  // yt_load/yt_sync: kya video chal raha hai
    val title: String,
    val serverTs: Long,     // server ka time, epoch MILLISECONDS
    val seq: Long           // room ke andar badhta hua number; purane events ignore karne ke liye
)

internal fun parseYtEvent(o: JSONObject): YtEvent = YtEvent(
    type = o.optString("type"),
    roomId = o.optString("roomId"),
    senderId = o.optString("senderId"),
    videoId = o.optString("video_id"),
    position = o.optDouble("position", 0.0),
    autoplay = o.optBoolean("autoplay", false),
    title = o.optString("title"),
    serverTs = o.optLong("serverTs", 0L),
    seq = o.optLong("seq", 0L)
)
