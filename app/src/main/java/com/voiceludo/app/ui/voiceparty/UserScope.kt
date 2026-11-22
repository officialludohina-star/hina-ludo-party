package com.voiceludo.app.ui.voiceparty

import android.content.Context
import com.voiceludo.app.audio.VoiceEngine
import com.voiceludo.app.net.BackendClient

// ============================================================================
// UserScope — har ID ki chat / rooms / list sirf usi ki.
// Chat phone mein har ID ke naam se alag file mein save rehti hai (app delete karne par hi jati hai).
// Logout / doosre ID se login par sirf memory (screen par dikhne wala data) saaf hota hai, taake kisi ko
// doosre ID ki chat na dikhe; wapas apne ID se login par apni chat phir aa jati hai.
// ============================================================================
object UserScope {
    // Login (auth) hone par: ID badli ho to pichle ID ka data memory se hatao aur is ID ki chat load karo. (main thread par bulao)
    fun onAuth(ctx: Context, gameId: Long) {
        if (gameId == 0L) return
        if (FriendsStore.owner == gameId) return
        if (FriendsStore.owner != 0L) PartyStore.fullReset()
        FriendsStore.switchUser(ctx, gameId)
    }

    // Logout / force-logout par. (main thread par bulao)
    fun wipe(ctx: Context) {
        runCatching {
            if (BackendClient.inParty) BackendClient.partyLeave()
            VoiceEngine.stop()
        }
        PartyStore.fullReset()
        FriendsStore.reset()
    }
}
