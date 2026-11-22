package com.voiceludo.app.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ConnState
import com.voiceludo.app.net.NetworkMonitor
import kotlinx.coroutines.delay

// ============================================================================
// Poori app ke upar (har screen par, MainActivity se): jab bhi phone ka internet band ho, ya internet
// to hai lekin game-server tak connection nahi ban raha, beech mein "Please check your network
// connection" wala toast 3 second ke liye aata hai (jab tak masla rahe, har 8 second baad dobara).
// Net wapis aate hi band. Yeh sirf dikhta hai, touch nahi rokta; purana laal banner / kali screen nahi.
// ============================================================================
// Background se wapsi ke baad itni der (ms) toast nahi aata
private const val RESUME_GRACE_MS = 8000L

@Composable
fun ConnectionStatusOverlay(modifier: Modifier = Modifier) {
    val hasInternet by NetworkMonitor.hasInternet.collectAsState()
    val connState by BackendClient.state.collectAsState()

    val problem = !hasInternet || connState != ConnState.CONNECTED
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(problem, hasInternet) {
        if (!problem) {
            show = false
            return@LaunchedEffect
        }
        // Chhota wakfa (background se wapsi, network badalna) ho to toast na chamke
        delay(if (!hasInternet) 800L else 3500L)
        while (true) {
            // App abhi background se wapas aayi hai to reconnect ko RESUME_GRACE_MS tak chup chap waqt do —
            // is dauran net/server wapas aa gaya to toast kabhi dikhega hi nahi (problem false hote hi yeh effect band).
            val wait = RESUME_GRACE_MS - (System.currentTimeMillis() - BackendClient.lastForegroundAt)
            if (wait > 0L) {
                show = false
                delay(wait)
                continue
            }
            show = true
            delay(3000)
            show = false
            delay(5000)
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        NetworkErrorToast(visible = show)
    }
}
