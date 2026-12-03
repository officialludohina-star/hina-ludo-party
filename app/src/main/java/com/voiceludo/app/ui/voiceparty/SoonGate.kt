package com.voiceludo.app.ui.voiceparty

import com.voiceludo.app.net.AppConfigStore
import com.voiceludo.app.net.BackendClient

// ============================================================================
// "Coming soon" items (Entry Effects ke naye banners, Profile Cards, Royal Vehicle) — admin panel > Coming soon:
//   soon_test_ids = jin Game IDs ke liye abhi khule hain (wo "Coming soon" nahi dekhte, khol kar dekh sakte hain)
//   soon_open_all = "1" to sab users ke liye khule
// Baaki sab users ko "Coming soon" hi dikhta hai.
// ============================================================================
object SoonGate {
    fun open(): Boolean {
        if (AppConfigStore.setting("soon_open_all", "0").trim() == "1") return true
        val me = BackendClient.gameId
        if (me == 0L) return false
        val ids = AppConfigStore.setting("soon_test_ids", "")
            .split(',', ' ', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        return ids.contains(me.toString())
    }

    // "Coming soon" ki jagah khule hue user ko dikhne wala lafz
    fun label(): String = if (open()) "Available" else "Coming soon"
}
