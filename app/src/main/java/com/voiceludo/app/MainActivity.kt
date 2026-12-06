package com.voiceludo.app
import com.voiceludo.app.ui.common.safeNavigate

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavType
import coil.Coil
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.SvgDecoder
import com.voiceludo.app.net.AppConfigStore
import com.voiceludo.app.ui.common.ConfigPageScreen
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.voiceludo.app.ui.ludo.LudoModeSelectScreen
import com.voiceludo.app.ui.ludo.LudoGameScreen
import com.voiceludo.app.ui.ludo.LudoMatchingScreen
import com.voiceludo.app.ui.voiceparty.VoicePartyMainScreen
import com.voiceludo.app.ui.voiceparty.UserProfileScreen
import com.voiceludo.app.ui.voiceparty.MobileLoginScreen
import com.voiceludo.app.ui.voiceparty.FacebookLoginScreen
import com.voiceludo.app.ui.voiceparty.GmailLoginScreen
import com.voiceludo.app.ui.voiceparty.GmailSignupScreen
import com.voiceludo.app.ui.voiceparty.ForgotPasswordScreen
import com.voiceludo.app.ui.voiceparty.SetPasswordScreen
import com.voiceludo.app.ui.voiceparty.YallaHomeScreen
import com.voiceludo.app.ui.voiceparty.PartyLobbyScreen
import com.voiceludo.app.ui.voiceparty.PartyRoomScreen
import com.voiceludo.app.ui.voiceparty.EventsScreen
import com.voiceludo.app.ui.voiceparty.VipActivatedPopup
import com.voiceludo.app.ui.voiceparty.ShopScreen
import com.voiceludo.app.ui.voiceparty.RoyalLevelScreen
import com.voiceludo.app.ui.voiceparty.ProfileEditScreen
import com.voiceludo.app.ui.voiceparty.SearchScreen
import com.voiceludo.app.ui.voiceparty.UserProfileScreen
import com.voiceludo.app.ui.voiceparty.SocialScreen
import com.voiceludo.app.ui.voiceparty.DmChatScreen
import com.voiceludo.app.ui.voiceparty.AccountStore
import com.voiceludo.app.ui.voiceparty.SplashAutoLoginScreen
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage
import com.voiceludo.app.net.SessionStore
import com.voiceludo.app.net.NetworkMonitor
import com.voiceludo.app.ui.common.ConnectionStatusOverlay

// Poori app ka navigation graph — Voice Party (login/home) aur Ludo (mode-select/game)
// dono yahan se navigate hote hain, sab kuch native Kotlin/Compose mein.
class MainActivity : ComponentActivity() {
    // Poori app ko full-screen/immersive banata hai — status bar (battery, network,
    // clock waghera) aur navigation bar dono hide ho jate hain, taake mobile par game
    // bilkul edge-to-edge, "app jaisa" nazar aaye, browser/system chrome jaisa nahi.
    // User swipe kar ke bars ko thori der ke liye wapis la sakta hai (transient), is
    // liye onWindowFocusChanged mein dobara hide kar dete hain taake woh sticky rahe.
    private fun applyImmersiveFullScreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        // Notch/camera-cutout wale phones par, immersive mode ke bawajood, us
        // cutout ke peechay content draw nahi hota jab tak yeh explicitly allow
        // na kiya jaye — warna wahan hamesha ek black patti dikhti rehti hai
        // (chahe status bar hidden ho). Yeh line poori screen tak content ko
        // extend karti hai, cutout ke peechay bhi.
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    if (Build.VERSION.SDK_INT >= 30) {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    } else {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
            }
        }
    }

    // System ke 3 buttons (back / home / recents) kabhi bottom edge ke paas tap / halka swipe hone se thori der ke liye upar aa
    // jate hain. App ki screen ko koi bhi touch (system bar par touch yahan tak aati hi nahi) aate hi unhe foran dobara chhupa do.
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
            val ins = androidx.core.view.ViewCompat.getRootWindowInsets(window.decorView)
            if (ins != null && (ins.isVisible(WindowInsetsCompat.Type.navigationBars()) || ins.isVisible(WindowInsetsCompat.Type.statusBars()))) {
                window.decorView.post { applyImmersiveFullScreen() }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveFullScreen()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Crash ho to error file mein (agli baar khulne par screen par dikhta hai) — CrashCatcher.kt
        CrashCatcher.install(this)
        CrashCatcher.activityRef = java.lang.ref.WeakReference(this)
        // Android ne background mein app (process) band kar diya ho to wapas aane par purani screen (room / game)
        // khali memory ke saath restore hoti thi aur app crash ("Close app") ho jati thi. Ab aisi halat mein
        // app saaf shuru hoti hai (splash -> auto login -> home). Sirf process zinda rehte hue activity bani ho to
        // purani screen wapas aati hai.
        val restoredAfterDeath = savedInstanceState != null && !AppProcess.started
        AppProcess.started = true
        super.onCreate(if (restoredAfterDeath) null else savedInstanceState)
        // Volume button hamesha MEDIA ka (room ke bolne wale ab media speaker par — VoiceEngine LOUD mode).
        // Pehle khaali screen par button "Ring" ka volume badalta tha. Call mode (voice_prefs call_mode) mein system khud chunta hai.
        try {
            if (!getSharedPreferences("voice_prefs", MODE_PRIVATE).getBoolean("call_mode", false)) {
                volumeControlStream = android.media.AudioManager.STREAM_MUSIC
            }
        } catch (_: Exception) {}
        // Share link (https://.../r/<roomId> ya voiceparty://room/<roomId>) se app khuli ho to room yaad rakho
        com.voiceludo.app.net.RoomLink.parse(intent)?.let { com.voiceludo.app.net.RoomLink.pending = it }
        applyImmersiveFullScreen()
        com.voiceludo.app.audio.SoundManager.init(this)
        // Home ke 6 SVGA (mode cards + chand-taare) aur Royal crown / VIP tag pehle se decode — Home khulte hi foran chalen
        com.voiceludo.app.ui.voiceparty.SvgaMem.warmStartup(this)
        com.voiceludo.app.net.ClientCache.init(applicationContext)
        com.voiceludo.app.net.AppGate.checkLocal(applicationContext) // MT Manager / edit ki hui APK? (AppGate.kt)
        AppConfigStore.init(applicationContext)
        com.voiceludo.app.ui.voiceparty.RoyalStore.install()
        com.voiceludo.app.ui.voiceparty.RoyalCongratsStore.install(this)
        // Process band hone ke baad restore (savedInstanceState != null): saved login memory mein wapas, taake reconnect par re-login ho
        if (savedInstanceState != null) BackendClient.restoreSession(this)

        // Dice-roll GIF (aur koi bhi doosri animated GIF) ko sahi se animate karne ke liye
        // Coil ke default ImageLoader mein GIF decoder register karna zaroori hai — warna
        // AsyncImage GIF ka sirf pehla frame static dikhata hai.
        //
        // Disk + memory cache bhi yahan explicitly configure ki hai, aur
        // respectCacheHeaders(false) lagaya hai — hamare hosted images (i.postimg.cc)
        // sahi Cache-Control headers nahi bhejtin, is wajah se Coil unhe by-default
        // kabhi disk par cache hi nahi karta tha aur app khulte hi HAR baar dobara
        // poori tarah internet se load hoti thin (isi liye pehli baar dhundla/khali
        // dikhta tha jab tak network na aa jaye). Ab ek dafa load hone ke baad
        // (chahe pichli app-session mein hi kyun na ho) yeh images disk cache se
        // turant mil jati hain — bina internet ka intezaar kiye.
        com.voiceludo.app.net.BundledAssets.init(this)
        val gifImageLoader = ImageLoader.Builder(this)
            .components {
                if (Build.VERSION.SDK_INT >= 28) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                // Admin panel ki (static) SVG files ke liye
                add(SvgDecoder.Factory())
                // Admin panel ki jo files APK mein (assets/admin) rakhi hain, wo foran dikhein
                add(com.voiceludo.app.net.BundledUrlMapper())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20) // 0.35 sasti (kam RAM) phones par GIF/SVGA ke sath OutOfMemory -> "Close app" deta tha
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizePercent(0.05)
                    .build()
            }
            .respectCacheHeaders(false)
            // Kuch phones (Mali / Tecno / purane Android) par HARDWARE bitmap wali DP / images KHALI ya kaali dikhti hain —
            // software bitmap sab phones par theek dikhta hai (thodi zyada RAM, par DP kabhi khali nahi).
            .allowHardware(false)
            // Hamare server ki jo image / SVG 404 de use 5 min dobara na maango (server par har miss = Firestore lookup)
            .okHttpClient(com.voiceludo.app.net.AssetNegativeCache.newClient())
            .build()
        Coil.setImageLoader(gifImageLoader)
        // App ki apni saari images abhi se memory cache mein (tab / screen badalte hi foran dikhein)
        com.voiceludo.app.net.ConfigAssetCache.prefetchLocalAssets(this)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    // Pichli baar crash hui thi: error dikhao (Copy kar ke bhej sakte ho), Continue par app normal
                    var lastCrash by remember { mutableStateOf(CrashCatcher.read(this@MainActivity)) }
                    val crashText = lastCrash
                    if (crashText != null) {
                        CrashReportScreen(crashText) { CrashCatcher.clear(this@MainActivity); lastCrash = null }
                        return@Surface
                    }
                    val navController = rememberNavController()
                    // Aakhri bachao: agar kisi wajah se back stack khali ho jaye (white screen), to app khud
                    // splash par wapis jaati hai (saved session ho to seedha home), user ko khali screen nahi dikhti.
                    val navEntry by navController.currentBackStackEntryAsState()
                    var hadNavEntry by remember { mutableStateOf(false) }
                    androidx.compose.runtime.LaunchedEffect(navEntry) {
                        CrashCatcher.screen = navEntry?.destination?.route ?: ""
                        if (navEntry != null) {
                            hadNavEntry = true
                        } else if (hadNavEntry) {
                            kotlinx.coroutines.delay(200)
                            if (navController.currentBackStackEntry == null) {
                                navController.navigate("vp_splash") { popUpTo(0) }
                            }
                        }
                    }
                    val context = LocalContext.current

                    // Phone ka internet on/off track karna shuru — ek hi dafa (poori app
                    // ke liye), taake ConnectionStatusOverlay sab screens par kaam kare.
                    // WebSocket connection bhi yahin se turant shuru kar dete hain (pehle
                    // sirf login button dabane par connect hota tha) — warna saved-session
                    // wale users ke liye SplashAutoLoginScreen ka "connState == CONNECTED"
                    // wala intezaar kabhi poora hi na hota, aur "loading..." par hamesha
                    // atki reh jati.
                    DisposableEffect(Unit) {
                        NetworkMonitor.start(context)
                        BackendClient.ensureConnected()
                        onDispose {}
                    }

                    // Server "resumed" bheje (app kill/restart ke baad bhi chalti game mil gayi) aur hum
                    // game screen par nahi hain to seedha usi game mein wapis jao.
                    DisposableEffect(navController) {
                        val resumeListener: com.voiceludo.app.net.ServerListener = { msg ->
                            if (msg is ServerMessage.Resumed) {
                                val route = navController.currentDestination?.route ?: ""
                                if (!route.startsWith("ludo_game")) {
                                    navController.safeNavigate("ludo_game/${msg.mode.uppercase()}/${msg.players.size}/${msg.state.magicOn}/0") {
                                        launchSingleTop = true
                                    }
                                }
                            }
                        }
                        BackendClient.addListener(resumeListener)
                        onDispose { BackendClient.removeListener(resumeListener) }
                    }

                    // Pehle se saved session (auth_token) mile to "vp_splash" se shuru
                    // karte hain (jo khud-b-khud login try karti hai) — warna seedha
                    // "vp_main" (login/signup choose karne wali screen). Isi se woh purana
                    // bug fix hota hai: "1 dafa login karne ke baad app band/on karne par
                    // dobara signup maanga jata tha" — pehle koi bhi saved session check
                    // hi nahi hoti thi.
                    // Ab har start par pehle "vp_splash" (home photo + network check + icons preload), phir wahi
                    // saved session ho to seedha home, warna login screen par bhejti hai.
                    val startDestination = remember { "vp_splash" }

                    // 1 ID = 1 device — bekend ne yeh connection "forceLogout" kar diya
                    // (matlab yehi account kisi doosre phone/device par login/signup ho
                    // gaya hai). Yahan poori app ke liye ek hi global listener hai
                    // (chahe user is waqt kisi bhi screen par ho), taake turant local
                    // session clear ho kar login screen par wapis bheja ja sake.
                    var forceLogoutMsg by remember { mutableStateOf<String?>(null) }
                    DisposableEffect(Unit) {
                        val listener: (ServerMessage) -> Unit = { msg ->
                            if (msg is ServerMessage.ForceLogout) {
                                forceLogoutMsg = msg.message.ifBlank { "Your ID has been logged in on another phone/device." }
                                android.os.Handler(android.os.Looper.getMainLooper()).post { com.voiceludo.app.ui.voiceparty.UserScope.wipe(context) }
                            } else if (msg is ServerMessage.Auth) {
                                // Is phone par pichla ID alag tha to uski chat / rooms / list saaf
                                android.os.Handler(android.os.Looper.getMainLooper()).post {
                                    com.voiceludo.app.ui.voiceparty.UserScope.onAuth(context, msg.gameId)
                                    com.voiceludo.app.ui.voiceparty.GiftVideoQueue.startPrefetch(context)
                                }
                            }
                        }
                        BackendClient.addListener(listener)
                        onDispose { BackendClient.removeListener(listener) }
                    }
                    // Share link se aaya room: login + home ready hote hi us room mein enter
                    val pendingRoom = com.voiceludo.app.net.RoomLink.pending
                    androidx.compose.runtime.LaunchedEffect(pendingRoom) {
                        val rid = pendingRoom ?: return@LaunchedEffect
                        com.voiceludo.app.ui.voiceparty.PartyStore.ensure()
                        fun ready(): Boolean {
                            val r = navController.currentDestination?.route ?: return false
                            return BackendClient.isAuthed && r != "vp_splash" && r != "vp_main" &&
                                !r.contains("login") && !r.contains("signup") && !r.contains("password") && !r.startsWith("ludo_")
                        }
                        var waited = 0L
                        while (!ready() && waited < 300_000L) { kotlinx.coroutines.delay(300); waited += 300 }
                        if (!ready()) { com.voiceludo.app.net.RoomLink.pending = null; return@LaunchedEffect }
                        var failMsg: String? = null
                        var pwAsked = false // locked room: password dialog (RoomPasswordHost) sambhalti hai
                        val errL: (ServerMessage) -> Unit = { m ->
                            if (m is ServerMessage.Err) failMsg = m.message
                            else if (m is ServerMessage.PartyPasswordRequired || m is ServerMessage.PartyPasswordWrong) pwAsked = true
                        }
                        BackendClient.addListener(errL)
                        try {
                            if (com.voiceludo.app.ui.voiceparty.PartyStore.state?.roomId != rid) {
                                BackendClient.partyJoin(rid)
                                var w = 0L
                                while (com.voiceludo.app.ui.voiceparty.PartyStore.state?.roomId != rid && failMsg == null && !pwAsked && w < 15_000L) {
                                    kotlinx.coroutines.delay(200); w += 200
                                }
                            }
                        } finally {
                            BackendClient.removeListener(errL)
                        }
                        if (com.voiceludo.app.ui.voiceparty.PartyStore.state?.roomId == rid) {
                            navController.safeNavigate("vp_party_room") { launchSingleTop = true }
                        } else if (!pwAsked) {
                            android.widget.Toast.makeText(context, failMsg ?: "Could not open the room", android.widget.Toast.LENGTH_SHORT).show()
                        }
                        com.voiceludo.app.net.RoomLink.pending = null
                    }
                    // Server ne app rok di (app_gate.go): purani app = Update, modded APK = "No connection". Band nahi hota.
                    com.voiceludo.app.net.AppGate.block?.let { b ->
                        AlertDialog(
                            onDismissRequest = {},
                            properties = androidx.compose.ui.window.DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
                            title = { Text(when (b.kind) { "update" -> "Update required"; "tampered" -> "App modified"; else -> "No connection" }, fontWeight = FontWeight.Black) },
                            text = { Text(b.message) },
                            confirmButton = {
                                TextButton(onClick = {
                                    if (b.kind == "tampered") {
                                        (context as? android.app.Activity)?.finishAffinity() // badli hui app band
                                    } else if (b.kind == "update") {
                                        val link = b.url.ifBlank { "https://play.google.com/store/apps/details?id=" + context.packageName }
                                        runCatching {
                                            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                        }
                                    } else {
                                        com.voiceludo.app.net.AppGate.block = null
                                        BackendClient.ensureConnected()
                                    }
                                }) { Text(when (b.kind) { "update" -> "Update"; "tampered" -> "Close"; else -> "Retry" }) }
                            }
                        )
                    }
                    forceLogoutMsg?.let { msg ->
                        AlertDialog(
                            onDismissRequest = {},
                            title = { Text("Logged Out", fontWeight = FontWeight.Black) },
                            text = { Text(msg) },
                            confirmButton = {
                                TextButton(onClick = {
                                    AccountStore.clearSession(context)
                                    SessionStore.clear(context)
                                    forceLogoutMsg = null
                                    navController.safeNavigate("vp_main") { popUpTo(0) }
                                }) { Text("OK") }
                            }
                        )
                    }

                    androidx.compose.runtime.CompositionLocalProvider(com.voiceludo.app.ui.common.LocalCfgNav provides navController) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        NavHost(
                            navController = navController,
                            startDestination = startDestination,
                            enterTransition = { androidx.compose.animation.EnterTransition.None },
                            exitTransition = { androidx.compose.animation.ExitTransition.None },
                            popEnterTransition = { androidx.compose.animation.EnterTransition.None },
                            popExitTransition = { androidx.compose.animation.ExitTransition.None }
                        ) {
                            composable("vp_splash") { SplashAutoLoginScreen(navController) }
                            composable("vp_main") { VoicePartyMainScreen(navController) }
                            composable("vp_mobile_login") { MobileLoginScreen(navController) }
                            composable("vp_facebook_login") { FacebookLoginScreen(navController) }
                            composable("vp_gmail_login") { GmailLoginScreen(navController) }
                            composable("vp_gmail_signup") { GmailSignupScreen(navController) }
                            composable("vp_forgot_password") { ForgotPasswordScreen(navController) }
                            composable(
                                "vp_set_password/{method}/{contact}",
                                arguments = listOf(
                                    navArgument("method") { type = NavType.StringType },
                                    navArgument("contact") { type = NavType.StringType }
                                )
                            ) { backStackEntry ->
                                val method = backStackEntry.arguments?.getString("method") ?: "gmail"
                                val contact = backStackEntry.arguments?.getString("contact") ?: ""
                                SetPasswordScreen(navController, method = method, contact = contact)
                            }
                            composable("vp_home") { YallaHomeScreen(navController) }
                            composable("vp_party") { PartyLobbyScreen(navController) }
                            composable("vp_party_room") { PartyRoomScreen(navController) }
                            // Search (ID se user/room), kisi user ka profile, aur Social (friends/messages)
                            composable("vp_search") { SearchScreen(navController) }
                            composable("vp_user/{gameId}") { entry ->
                                UserProfileScreen(navController, entry.arguments?.getString("gameId") ?: "")
                            }
                            composable("vp_social") { SocialScreen(navController) }
                            composable("vp_league") { com.voiceludo.app.ui.voiceparty.LeagueScreen(navController) }
                            composable("vp_events") { EventsScreen(navController) }
                            composable("vp_shop") { ShopScreen(navController) }
                            // "vp_bills" (Purchases & Bills / transaction list) hata diya — payment ab sirf shop se Google Play par
                            composable("vp_store") { com.voiceludo.app.ui.voiceparty.StoreScreen(navController) }
                            composable("vp_entry_fx") { com.voiceludo.app.ui.voiceparty.EntryEffectsScreen(navController) }
                            composable("vp_profile_cards") { com.voiceludo.app.ui.voiceparty.ProfileCardsScreen(navController) }
                            composable("vp_royal_vehicles") { com.voiceludo.app.ui.voiceparty.RoyalVehiclesScreen(navController) }
                            composable("vp_ludo_skin") { com.voiceludo.app.ui.voiceparty.LudoSkinScreen(navController) }
                            composable("vp_royal") { RoyalLevelScreen(navController) }
                            // Dost ke saath private chat (Game Friends / Messages / profile ka "Message" button)
                            composable("vp_dm/{gameId}") { entry ->
                                DmChatScreen(navController, entry.arguments?.getString("gameId") ?: "")
                            }
                            // Kisi dusre user ki poori profile (DP par tap: room / member list / Social list)
                            composable("vp_user/{gameId}") { entry ->
                                UserProfileScreen(navController, entry.arguments?.getString("gameId")?.toLongOrNull() ?: 0L)
                            }
                            // Admin panel se banaye gaye naye pages
                            composable("vp_page/{id}") { entry ->
                                ConfigPageScreen(navController, entry.arguments?.getString("id") ?: "")
                            }
                            composable("vp_profile_edit") { ProfileEditScreen(navController) }
                            composable("ludo_mode_select") { LudoModeSelectScreen(navController) }
                            composable("ludo_matching/{mode}/{players}/{magic}/{betIndex}") { backStackEntry ->
                                val mode = backStackEntry.arguments?.getString("mode") ?: "classic"
                                val players = backStackEntry.arguments?.getString("players")?.toIntOrNull() ?: 4
                                val magic = backStackEntry.arguments?.getString("magic")?.toBooleanStrictOrNull() ?: false
                                val betIndex = backStackEntry.arguments?.getString("betIndex")?.toIntOrNull() ?: 0
                                LudoMatchingScreen(navController, mode = mode, players = players, magic = magic, betIndex = betIndex)
                            }
                            composable("team_mode_select") { com.voiceludo.app.ui.ludo.TeamModeSelectScreen(navController) }
                            composable("team_lobby") { com.voiceludo.app.ui.ludo.TeamLobbyScreen(navController) }
                            composable("team_matching/{mode}/{magic}/{betIndex}") { backStackEntry ->
                                val mode = backStackEntry.arguments?.getString("mode") ?: "CLASSIC"
                                val magic = backStackEntry.arguments?.getString("magic")?.toBooleanStrictOrNull() ?: false
                                val betIndex = backStackEntry.arguments?.getString("betIndex")?.toIntOrNull() ?: 0
                                LudoMatchingScreen(navController, mode = mode, players = 4, magic = magic, betIndex = betIndex, team = true)
                            }
                            composable("ludo_game/{mode}/{players}/{magic}/{betIndex}") { backStackEntry ->
                                val mode = backStackEntry.arguments?.getString("mode") ?: "classic"
                                val players = backStackEntry.arguments?.getString("players")?.toIntOrNull() ?: 4
                                val magic = backStackEntry.arguments?.getString("magic")?.toBooleanStrictOrNull() ?: false
                                val betIndex = backStackEntry.arguments?.getString("betIndex")?.toIntOrNull() ?: 0
                                LudoGameScreen(navController, mode = mode, players = players, magic = magic, betIndex = betIndex)
                            }
                        }

                        // Poori app ke upar (har route ke upar) — internet/server connection
                        // chali jaye to sabse pehle yeh nazar aata hai.
                        ConnectionStatusOverlay(modifier = Modifier.align(Alignment.TopCenter))

                        // Locked room mein jaate waqt "Input Password" (4 digit) — kisi bhi screen se join ho, yahin khulta hai
                        com.voiceludo.app.ui.voiceparty.RoomPasswordHost(navController)

                        // VIP approve hote hi bonus ka popup (kisi bhi screen par)
                        VipActivatedPopup()

                        // Official ki report se restriction: room mein neeche bacha hua waqt + mana hone par countdown dialog
                        if (navEntry?.destination?.route == "vp_party_room") {
                            com.voiceludo.app.ui.voiceparty.RestrictRoomPill(
                                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 78.dp)
                            )
                        }
                        com.voiceludo.app.ui.voiceparty.RestrictDialogHost()

                        // Dost ka Team invite popup (kisi bhi screen par)
                        com.voiceludo.app.ui.ludo.TeamInviteHost(navController)

                        // Royal 1..5 khulte hi poori screen ke upar Congratulations animation
                        com.voiceludo.app.ui.voiceparty.RoyalCongratsOverlay()

                        // Room "Keep" kiya ho to chhota room bubble (har screen par)
                        com.voiceludo.app.ui.voiceparty.KeptRoomBubble(
                            navController,
                            Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 110.dp)
                        )
                    }
                    }
                }
            }
        }
    }

    // App poori tarah background gayi (home, app-switch, screen off) — server is seat ko auto kar deta hai.
    // (onStart/onStop use kiye, taake permission dialog jaisi cheezon par galti se "away" na jaye.)
    // App pehle se khuli ho aur koi room link tap kare (launchMode=singleTask)
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        com.voiceludo.app.net.RoomLink.parse(intent)?.let { com.voiceludo.app.net.RoomLink.pending = it }
    }

    override fun onStart() {
        super.onStart()
        // Background se wapas: foreground reconnect mein kuch bhi phanse to app crash na ho
        runCatching { BackendClient.onAppForeground() }
    }

    override fun onStop() {
        super.onStop()
        // Background jate waqt kuch bhi phanse to app crash na ho (onStart / onResume ki tarah)
        runCatching { BackendClient.onAppBackground() }
    }

    override fun onPause() {
        super.onPause()
        // App background chali jaye (home button, app-switch, screen off,
        // waghera) to lobby/matching screen ka background music turant ruk
        // jaye — pehle sirf screen se nikalne (composable dispose) par rukta
        // tha, app minimize karne par nahi (Compose tree tab bhi zinda rehta
        // hai, isliye music bajta reh jata tha).
        runCatching { com.voiceludo.app.audio.SoundManager.pauseLobbyMusic() }
    }

    override fun onResume() {
        super.onResume()
        // Background se wapas: music/config refresh mein kuch bhi phanse to app crash na ho
        runCatching { com.voiceludo.app.audio.SoundManager.resumeLobbyMusic() }
        runCatching { AppConfigStore.refresh() }
    }

    // Phone ki RAM kam pad rahi ho to images ki memory cache khali karo — warna kam RAM wale phones par
    // OutOfMemory se app khud band ho jati hai (kuch bhi tap karte hi "Close app").
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            runCatching { Coil.imageLoader(this).memoryCache?.clear() }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { Coil.imageLoader(this).memoryCache?.clear() }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (CrashCatcher.activityRef?.get() === this) CrashCatcher.activityRef = null
        // Back / band hote waqt release ke dauran koi exception ho to bhi crash na ho
        runCatching { com.voiceludo.app.audio.SoundManager.release() }
        runCatching { com.voiceludo.app.ui.voiceparty.youtube.YouTubeRoomHostHolder.destroy() }
    }
}

// Process zinda hai ya naya shuru hua (Android ne background mein band kar diya tha) — MainActivity.onCreate dekhta hai
object AppProcess { @Volatile var started = false }
