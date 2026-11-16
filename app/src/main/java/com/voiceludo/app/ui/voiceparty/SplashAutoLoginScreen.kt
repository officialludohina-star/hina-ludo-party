package com.voiceludo.app.ui.voiceparty
import com.voiceludo.app.ui.common.safeNavigate

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.voiceludo.app.ui.common.AsyncImage
import com.voiceludo.app.net.AppConfigStore
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ConfigAssetCache
import com.voiceludo.app.net.ConnState
import com.voiceludo.app.net.SessionStore
import com.voiceludo.app.ui.common.ConnectingPopup
import com.voiceludo.app.ui.common.RemoteArt
import kotlinx.coroutines.delay

// ============================================================================
// App ki pehli screen (ab har start par yahi). Peeche home screen ki photo, neeche chhota loading
// indicator. Is dauran:
//   1) phone ka net check hota hai,
//   2) panel ki icons / SVG (Login with Google waghera) pehle se tayyar ho jati hain (max ~2.5 sec),
//   3) saved session ho to server se khud-b-khud login, phir seedha home (ID) par;
//      warna seedha login screen par — icons tab tak load ho chuki hoti hain.
// "Restoring your session..." hata diya; ab user ke HTML wala "Connecting..." popup (ConnectingPopup).
// Internet na ho to "Please check your network connection" toast poori app ke upar khud aata hai.
// ============================================================================
@Composable
fun SplashAutoLoginScreen(navController: NavController) {
    val context = LocalContext.current
    val connState by BackendClient.state.collectAsState()
    val hasSession = remember { SessionStore.hasSession(context) }
    var assetsReady by remember { mutableStateOf(false) }
    var attempted by remember { mutableStateOf(false) }

    // Icons / images tayyar hone ka intezar — kam az kam 0.5 sec (flash na ho), zyada se zyada 2.5 sec
    LaunchedEffect(Unit) {
        val start = SystemClock.elapsedRealtime()
        while (true) {
            val el = SystemClock.elapsedRealtime() - start
            if ((el >= 500 && ConfigAssetCache.ownSvgsReady(AppConfigStore.config) && ConfigAssetCache.homeAssetsReady(AppConfigStore.config)) || el >= 2500) break
            delay(50)
        }
        assetsReady = true
    }

    LaunchedEffect(connState, assetsReady) {
        if (!assetsReady || attempted) return@LaunchedEffect
        if (!hasSession) {
            attempted = true
            navController.safeNavigate("vp_main") { popUpTo("vp_splash") { inclusive = true } }
            return@LaunchedEffect
        }
        if (connState == ConnState.CONNECTED) {
            attempted = true
            val token = SessionStore.getToken(context)
            if (token == null) {
                navController.safeNavigate("vp_main") { popUpTo("vp_splash") { inclusive = true } }
                return@LaunchedEffect
            }
            BackendClient.autoLogin(token) { success, _ ->
                if (success) {
                    navController.safeNavigate("vp_home") { popUpTo("vp_splash") { inclusive = true } }
                } else {
                    // Saved token ab valid nahi (server-side account/session reset) — login screen par.
                    SessionStore.clear(context)
                    navController.safeNavigate("vp_main") { popUpTo("vp_splash") { inclusive = true } }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0a2f1a))) {
        // Home screen ki photo: panel mein "home" screen ka background ho to wahi, warna app ki apni.
        // Upar "Connecting..." popup (user ke HTML wala), peeche photo halki blur (Android 12+).
        val homeBg = AppConfigStore.screen("home")?.bgImage.orEmpty()
        val bgMod = Modifier.fillMaxSize().blur(6.dp)
        if (homeBg.isNotBlank()) {
            RemoteArt(homeBg, bgMod, ContentScale.Crop)
        } else {
            AsyncImage(
                model = "file:///android_asset/img/lobby_bg.png",
                contentDescription = null,
                modifier = bgMod,
                contentScale = ContentScale.Crop
            )
        }
        ConnectingPopup()
    }
}
