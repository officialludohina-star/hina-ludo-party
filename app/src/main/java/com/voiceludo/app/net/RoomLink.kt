package com.voiceludo.app.net

import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// Share link se aaya room ID. MainActivity set karti hai, login + home ready hone par room mein enter kar ke null kar deti hai.
object RoomLink {
    var pending by mutableStateOf<String?>(null)

    private val ID = Regex("[a-z0-9]{3,32}")

    fun parse(intent: Intent?): String? {
        val d = intent?.data ?: return null
        val seg = d.pathSegments
        val id = when {
            d.scheme == "voiceparty" && d.host == "room" -> seg.firstOrNull()
            d.scheme == "https" && seg.firstOrNull() == "r" -> seg.getOrNull(1)
            else -> null
        }?.lowercase()
        return id?.takeIf { ID.matches(it) }
    }
}
