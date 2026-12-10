package com.voiceludo.app.ui.voiceparty
import com.voiceludo.app.ui.common.safePop

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import com.voiceludo.app.R
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.voiceludo.app.ui.common.AsyncImage
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.AppConfigStore
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.ui.common.ConfigScreenElements
import com.voiceludo.app.ui.common.RemoteArt
import com.voiceludo.app.ui.common.cfgElement
import com.voiceludo.app.ui.common.parseConfigColor
import java.io.File

// Video / GIF DP kis Royal level se (server mein royalGifProfileLevel = 3 — wahi rakhna)
private const val VIDEO_DP_MIN_ROYAL = 3


// ============================================================================
// Asal HTML ke #profileEdit screen ka hoobahoo Compose version — Name, Flag,
// Gender, Bio (sab dashed rows, tap karne par ek modal khulta hai) aur upar
// Avatar + "Gallery" button (preset avatars ka grid, wahi yalla.games default
// pictures jo HTML mein thay) + device se apni photo choose karne ka option.
// Data ProfileStore (SharedPreferences) mein save hota hai, HTML ke
// window.currentUserData + Firestore setDoc jaisa hi, bas on-device.
// ============================================================================

// Default avatar placeholder (jab tak user apni photo nahi lagata) — wahi
// asal generic person-icon jo pehle se tha.
private const val DEFAULT_AVATAR = "file:///android_asset/img/user-icon.png"
// Poore screen ka background (green gradient + glow/sparkles + card frame) —
// user ne diya hua link.
private const val SCREEN_BACKGROUND_IMAGE = "https://i.postimg.cc/W4MZk05H/file-00000000076882088e096a6ce8072b70.png"
private const val UPLOAD_PHOTO_ICON = "https://i.postimg.cc/PrbZKVL7/IMG-20260831-WA0011.jpg"
private const val FEMALE_ICON = "https://i.postimg.cc/SKgfdTvw/female.webp"
private const val MALE_ICON = "https://i.postimg.cc/65CVg5SN/male.webp"

// Gender icon ab image se load hoti hai (female.webp / male.webp) — pehle
// Unicode ♀/♂ symbol draw hota tha, ab asal icon dikhta hai.
@Composable
internal fun GenderIcon(gender: String, size: androidx.compose.ui.unit.Dp) {
    // Game mein pehle se use hone wala gol icon (female gulabi, male neela) — room user card wala hi
    Image(
        painter = painterResource(if (gender == "female") R.drawable.uc_ic_gender_f else R.drawable.uc_ic_gender_m),
        contentDescription = gender,
        modifier = Modifier.height(size)
    )
}

// COUNTRY_LIST (CountryList.kt) already "🇵🇰 +92 Pakistan" jaisi 195 entries rakhti
// hai (phone signup dropdown ke liye) — flag modal ke liye usi se icon+name nikal
// kar A-Z sort kar dete hain, taake dobara wahi list ko hardcode na karna pare.
private val FLAG_LIST: List<Pair<String, String>> by lazy {
    val regex = Regex("^(\\S+)\\s+\\+\\d+\\s+(.+)$")
    COUNTRY_LIST.mapNotNull { entry ->
        regex.find(entry)?.let { m -> m.groupValues[1] to m.groupValues[2] }
    }.distinctBy { it.second }.sortedBy { it.second }
}

// Naya dark-green "glow" theme (reference screenshot ke mutabiq) — pehle wala
// halka-safed card theme ab sirf dialogs ke liye reh gaya hai.
private val ProfileGreenBg = Color(0xFF06170f)          // poore screen ka dark base
private val ProfileGreenBorder = Color(0xFF0a2e1c)       // (ab use nahi hota, backward-compat ke liye rakha)
private val ProfileGreenDark = Color(0xFFcafcdc)         // field values (halka mint-white)
private val ProfileGreenAccent = Color(0xFF3ce87a)       // labels, arrows, glow accent
private val FieldBoxBg = Color(0xFF0b2418)
private val FieldBoxBorder = Color(0xFF1f5c3a)
private val PlaceholderTextColor = Color(0xFF5f9c7c)

// Naya light/mint card (reference background-image ke andar wala blank
// panel) — fields ab isi card ke andar, light theme mein render hoti hain.
private val CardBg = Color(0xFFeef8f2)
private val CardBorder = Color(0xFFcfe8d8)
private val CardLabelColor = Color(0xFF0a7a42)
private val CardValueColor = Color(0xFF1e4d30)
private val CardArrowColor = Color(0xFF22c55e)
private val CardPlaceholderColor = Color(0xFF8fb89f)
private val CardFieldBoxBg = Color(0xFFf6fffa)
private val CardFieldBoxBorder = Color(0xFFd7ecdf)

@Composable
fun ProfileEditScreen(navController: NavController) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    // dpVersion key: admin ne naam / DP badli to khuli screen bhi phone mein save hui nayi profile foran dikhaye
    var profile by remember(BackendClient.dpVersion) { mutableStateOf(ProfileStore.get(context)) }
    // Game ID — bekend se milta hai (BackendClient.gameId). Agar kisi wajah se
    // abhi tak load nahi hui (jaise app dobara khuli aur auth response ka
    // intezar hai), to locally save ki hui id (SessionStore) fallback ke
    // taur par dikha dete hain.
    // dpVersion key: admin ne ID badla ("game_id_changed") to yeh screen khuli ho tab bhi naya ID + uski GIF foran
    // (pehle bina key ke remember tha — purana ID atka rehta tha, GIF tab tak nahi aati thi jab tak screen dobara na khule).
    val gameId = remember(BackendClient.dpVersion) {
        BackendClient.gameId.takeIf { it > 0 }
            ?: com.voiceludo.app.net.SessionStore.getGameId(context)
    }
    var idCopied by remember { mutableStateOf(false) }

    var showNameDialog by remember { mutableStateOf(false) }
    var showBioDialog by remember { mutableStateOf(false) }
    var showGenderDialog by remember { mutableStateOf(false) }
    var showFlagDialog by remember { mutableStateOf(false) }
    var showEditInfo by remember { mutableStateOf(false) } // pencil: naam / bio / gender / mulk / Royal dikhana
    // Photo upload: HTML wala Loading -> Tick popup (overlay, layout ko nahi hilata)
    var avatarPopup by remember { mutableStateOf<com.voiceludo.app.ui.common.PopupMode?>(null) }
    var avatarError by remember { mutableStateOf<String?>(null) }

    // Naam/avatar badalte hi bekend (real account, game-partners ko dikhne wala)
    // ko bhi sync kar dete hain — kabhi bhi local file path avatar ke taur par
    // nahi bhejte, sirf pehle se hosted http(s) URL (upload hone ke baad).
    fun pushProfileToBackend(currentProfile: UserProfile) {
        // BUG FIX: khali avatar bekend ko na bhejein — server ka UpdateProfile
        // hamesha avatar column overwrite karta hai, chahe khali ho. Pehle yahan
        // "" bhej dete thay jab is device par avatarUri http URL na ho (jaise
        // sirf naam edit kiya ho) — is se pehle se saved DP database se mit
        // jati thi (logout/on-off ke baad "DP/naam gayab" wala bug yahi tha).
        val avatarForBackend = currentProfile.avatarUri.takeIf { it.startsWith("http") } ?: BackendClient.myAvatar
        BackendClient.updateProfile(
            currentProfile.name, avatarForBackend,
            bio = currentProfile.bio, gender = currentProfile.gender,
            flagName = currentProfile.flagName, flagIcon = currentProfile.flagIcon
        )
    }

    // Device ki photo picker (Android system picker — koi runtime permission nahi
    // chahiye). Photo pehle internal storage mein copy karte hain (turant preview
    // ke liye), phir usay bekend ke POST /avatar par upload karte hain — response
    // mein mila hosted URL hi asal avatarUri ban jata hai (README ke mutabiq
    // base64/local path kabhi bhi bekend/doosre players ko nahi bheja jata).
    // Basic Info (DP par tap): frame / preset photo / upload
    var showBasicInfo by remember { mutableStateOf(false) }
    // Laga hua frame server se (frames.go); khali = Classic
    val frameId = com.voiceludo.app.net.FrameStore.active.ifBlank { FrameCatalog.CLASSIC }
    LaunchedEffect(Unit) { BackendClient.framesGet() }
    var preset by remember { mutableStateOf(ProfileStore.getPreset(context)) }

    // Photo (gallery ki ya preset) ko bekend par upload karo. preset = 0 => gallery ki photo (square crop hoti hai).
    fun startUpload(rawBytes: ByteArray, rawMime: String, presetNo: Int) {
        var bytes = rawBytes
        var mime = rawMime
        // Video DP (Royal 3+): server MP4 ko GIF bana deta hai. Max 15MB, aur video ka local preview nahi (GIF URL milte hi dikhegi).
        val isVideo = mime.startsWith("video/")
        if (isVideo && bytes.size > 15 * 1024 * 1024) {
            avatarError = "Video is too large (max 15MB). Please pick a shorter one."
            return
        }
        // Gallery ki photo: beech se square crop (GIF / video / preset ko nahi chhedte)
        if (presetNo == 0 && (mime == "image/jpeg" || mime == "image/jpg" || mime == "image/png" || mime == "image/webp" ||
                mime == "image/heic" || mime == "image/heif")) { // HEIC (kai phones ki camera photo) bhi JPEG ban kar jaye
            cropSquareImage(bytes, mime)?.let { (b, m) -> bytes = b; mime = m }
        }
        if (!isVideo) {
            // Turant local preview (upload complete hone tak)
            val outFile = File(context.filesDir, "profile_avatar.jpg")
            outFile.writeBytes(bytes)
            profile = profile.copy(avatarUri = outFile.absolutePath)
        }
        avatarError = null
        avatarPopup = com.voiceludo.app.ui.common.PopupMode.LOADING
        BackendClient.uploadAvatar(bytes, mime) { url, err ->
            if (url != null) {
                ProfileStore.saveAvatar(context, url)
                ProfileStore.savePreset(context, presetNo)
                preset = presetNo
                profile = profile.copy(avatarUri = url)
                pushProfileToBackend(profile)
                avatarPopup = com.voiceludo.app.ui.common.PopupMode.DONE
            } else {
                avatarPopup = null
                // Upload fail — local preview hi reh jati hai is device par,
                // lekin doosre players ko nahi dikhegi jab tak dobara try na ho.
                avatarError = err ?: "Couldn't upload the photo. Please try again."
            }
        }
    }

    // Device ki photo picker (Android system picker — koi runtime permission nahi chahiye).
    val pickPhoto = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                // Royal 3 se kam: video / GIF kabhi upload nahi (picker kuch devices par filter na bhi maane tab bhi)
                if (RoyalStore.state.level < VIDEO_DP_MIN_ROYAL && (mime.startsWith("video/") || mime == "image/gif")) {
                    avatarError = "Video / GIF photos unlock at Royal $VIDEO_DP_MIN_ROYAL."
                    return@rememberLauncherForActivityResult
                }
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes == null) {
                    avatarError = "Couldn't read the photo"
                    return@rememberLauncherForActivityResult
                }
                startUpload(bytes, mime, 0)
            } catch (_: Exception) {
                avatarError = "Couldn't save the photo"
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Poora background — green gradient + glow/sparkles (user ka diya link)
        // Panel (Screens > Profile edit) ka background: rang / image / GIF / SVG. Na bana ho to yehi default.
        val profCfg = AppConfigStore.screen("profile")
        if (profCfg != null && profCfg.bgColor.isNotBlank()) {
            Box(Modifier.fillMaxSize().background(parseConfigColor(profCfg.bgColor, Color(0xFF06170f))))
        }
        // Purana "Edit Profile" wala baked background (admin mein pehle save ho chuka ho sakta hai) ab kabhi nahi dikhta —
        // nayi Yalla-style page ka apna dark background hi chalta hai. Koi nayi alag image set karo to wo dikhegi.
        if (profCfg != null && profCfg.bgImage.isNotBlank() && !profCfg.bgImage.contains("W4MZk05H")) {
            RemoteArt(profCfg.bgImage, Modifier.fillMaxSize(), ContentScale.Crop)
        } else {
            // Default: reference jaisa gehra (dark) background
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color(0xFF262A35), Color(0xFF2A3340), Color(0xFF262C3A)))
                )
            )
        }
        // Panel ke items jo "Icons ke PEECHE" set hain
        ConfigScreenElements("profile", navController, "back")

        // Nayi Profile page (reference screenshot jaisa) — ProfilePageUi.kt. Edit dialogs yahin neeche hain.
        ProfilePageBody(
            navController = navController,
            profile = profile,
            gameId = gameId,
            frameId = frameId,
            avatarModel = when {
                profile.avatarUri.isEmpty() -> AppConfigStore.element("profAvatar").image.ifBlank { DEFAULT_AVATAR }
                profile.avatarUri.startsWith("http") -> profile.avatarUri
                else -> File(profile.avatarUri)
            },
            avatarIsDefault = profile.avatarUri.isEmpty(),
            idCopied = idCopied,
            onCopyId = {
                clipboard.setText(AnnotatedString(gameId.toString()))
                idCopied = true
            },
            onEditPhoto = { showBasicInfo = true },
            onEditName = { showNameDialog = true },
            onEditFlag = { showFlagDialog = true },
            onEditGender = { showGenderDialog = true },
            onEditBio = { showBioDialog = true },
            onEditInfo = { showEditInfo = true }
        )
        // Panel ke items jo "Icons ke AAGE" set hain
        ConfigScreenElements("profile", navController, "front")

        // Basic Info: Profile Frame / Profile Photo
        if (showBasicInfo) {
            BasicInfoDialog(
                avatarModel = when {
                    profile.avatarUri.isEmpty() -> DEFAULT_AVATAR
                    profile.avatarUri.startsWith("http") -> profile.avatarUri
                    else -> File(profile.avatarUri)
                },
                activeFrameId = frameId,
                selectedPreset = preset,
                onClose = { showBasicInfo = false },
                onUpload = {
                    showBasicInfo = false
                    // Royal 3 se kam ko gallery mein sirf photos; video / GIF sirf Royal 3+ ko
                    pickPhoto.launch(PickVisualMediaRequest(
                        if (RoyalStore.state.level >= VIDEO_DP_MIN_ROYAL) ActivityResultContracts.PickVisualMedia.ImageAndVideo
                        else ActivityResultContracts.PickVisualMedia.ImageOnly
                    ))
                },
                onPickPreset = { n ->
                    runCatching {
                        context.assets.open("avatars/defaultPhoto_$n.webp").use { it.readBytes() }
                    }.onSuccess { b ->
                        showBasicInfo = false
                        startUpload(b, "image/webp", n)
                    }.onFailure { avatarError = "Couldn't load this photo" }
                },
                onUseFrame = { id -> BackendClient.frameUse(id) }
            )
        }

        // Photo upload popup: Loading ring -> Tick (sab se upar, layout ke bahar)
        com.voiceludo.app.ui.common.LoadingTickPopup(
            mode = avatarPopup,
            loadingText = "Uploading",
            doneText = "Done",
            onHide = { avatarPopup = null }
        )
        // Upload fail ho to chhota laal message, upar overlay mein (layout nahi hilta), 3 sec baad khud hat jata hai
        avatarError?.let { err ->
            LaunchedEffect(err) { kotlinx.coroutines.delay(3000); avatarError = null }
            Text(
                err,
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 76.dp)
                    .background(Color(0xCCB3261E), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }


    // ---- Edit Profile (pencil): sab ek jagah. Naam / Bio / Mulk par tap = unka apna khana (upar khulta hai) ----
    if (showEditInfo) {
        EditInfoDialog(
            profile = profile,
            onClose = { showEditInfo = false },
            onName = { showNameDialog = true },
            onBio = { showBioDialog = true },
            onFlag = { showFlagDialog = true },
            onGender = { value ->
                ProfileStore.saveGender(context, value)
                profile = ProfileStore.get(context)
                pushProfileToBackend(profile)
            }
        )
    }

    // ---- Name modal ----
    if (showNameDialog) {
        TextInputDialog(
            title = "Username",
            label = "Modify your username here",
            initial = profile.name,
            maxLen = 24,
            onDismiss = { showNameDialog = false },
            onConfirm = { t ->
                ProfileStore.saveName(context, t)
                profile = ProfileStore.get(context)
                pushProfileToBackend(profile)
                showNameDialog = false
            }
        )
    }

    // ---- Bio modal ----
    if (showBioDialog) {
        TextInputDialog(
            title = "Bio",
            initial = profile.bio,
            maxLen = RoyalStore.state.bioMax,
            singleLine = false,
            onDismiss = { showBioDialog = false },
            onConfirm = { t ->
                ProfileStore.saveBio(context, t)
                profile = ProfileStore.get(context)
                pushProfileToBackend(profile)
                showBioDialog = false
            }
        )
    }

    // ---- Gender modal ----
    if (showGenderDialog) {
        PeDialogShell("Gender", onClose = { showGenderDialog = false }) {
            listOf("male" to "Male", "female" to "Female").forEach { (value, label) ->
                val sel = profile.gender == value
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (sel) Color(0xFFBFEBDC) else Color(0xFFD5EDE5))
                        .clickable {
                            SoundManager.playClick()
                            ProfileStore.saveGender(context, value)
                            profile = ProfileStore.get(context)
                            pushProfileToBackend(profile)
                            showGenderDialog = false
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GenderIcon(value, 28.dp)
                    Spacer(Modifier.width(14.dp))
                    Text(label, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF636363))
                }
            }
        }
    }

    // ---- Flag modal (A-Z searchable country list) ----
    if (showFlagDialog) {
        FlagPickerDialog(
            onDismiss = { showFlagDialog = false },
            onSelect = { icon, name ->
                ProfileStore.saveFlag(context, name, icon)
                profile = ProfileStore.get(context)
                pushProfileToBackend(profile)
                showFlagDialog = false
            }
        )
    }

}

// Label jo har field box ke upar dikhta hai (jaisa "Username (0/3 times per
// day)", "Gender", "Country", "Bio" reference image mein).
// ---- Apni profile ke neeche: jo gifts mile (room ke card jaisa hi data, mint theme mein) ----
@Composable
private fun ProfileGiftsCard(gameId: Long) {
    var gifts by remember(gameId) { mutableStateOf<List<com.voiceludo.app.net.ServerMessage.ReceivedGift>>(emptyList()) }
    var total by remember(gameId) { mutableStateOf(0L) }
    var loaded by remember(gameId) { mutableStateOf(false) }
    DisposableEffect(gameId) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val l: (com.voiceludo.app.net.ServerMessage) -> Unit = { m ->
            if (m is com.voiceludo.app.net.ServerMessage.PartyUserGifts && m.gameId == gameId) {
                main.post { gifts = m.gifts; total = m.total; loaded = true }
            } else if (m is com.voiceludo.app.net.ServerMessage.PartyGift && m.toGameId == gameId) {
                main.post { BackendClient.partyUserGifts(gameId) }
            }
        }
        BackendClient.addListener(l)
        if (gameId > 0L) BackendClient.partyUserGifts(gameId)
        onDispose { BackendClient.removeListener(l) }
    }
    Column(
        Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth()
            .clip(RoundedCornerShape(20.dp)).background(CardBg).border(1.dp, CardBorder, RoundedCornerShape(20.dp))
            .padding(18.dp)
    ) {
        Text(
            if (total > 0) "Gifts  ($total)" else "Gifts",
            color = CardLabelColor, fontSize = 15.sp, fontWeight = FontWeight.Black
        )
        Spacer(Modifier.height(10.dp))
        if (gifts.isEmpty()) {
            Text(
                if (loaded) "No gifts yet" else "Loading...",
                color = CardPlaceholderColor, fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        } else {
            gifts.chunked(4).forEach { rowItems ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    rowItems.forEach { g ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier.size(62.dp).clip(RoundedCornerShape(12.dp)).background(CardFieldBoxBg)
                                    .border(1.dp, CardFieldBoxBorder, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = stickerUrl(g.id), contentDescription = null,
                                    contentScale = ContentScale.Fit, modifier = Modifier.size(54.dp)
                                )
                            }
                            Text(
                                g.name, color = CardValueColor, fontSize = 10.sp,
                                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Text("x${g.count}", color = CardLabelColor, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    repeat(4 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text,
        color = ProfileGreenAccent,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

// Outlined rounded box (dark fill, green border), andar content + right arrow —
// reference screenshot ke har row jaisa. Bio ke liye taller/top-aligned bhi ho sakta hai.
@Composable
private fun FieldBox(
    onClick: () -> Unit,
    minHeight: androidx.compose.ui.unit.Dp = 52.dp,
    alignTop: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(RoundedCornerShape(10.dp))
            .background(FieldBoxBg)
            .border(1.dp, FieldBoxBorder, RoundedCornerShape(10.dp))
            .clickable { SoundManager.playClick(); onClick() }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = if (alignTop) Alignment.Top else Alignment.CenterVertically
    ) {
        content()
        Text("\u276F", color = ProfileGreenAccent, fontSize = 14.sp)
    }
}

// Light/mint card ke andar wali label + box variants (dark text on light bg) —
// naye background-image design ke card ke liye.
@Composable
private fun CardFieldLabel(text: String) {
    Text(
        text,
        color = CardLabelColor,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

@Composable
private fun CardFieldBox(
    onClick: () -> Unit,
    minHeight: androidx.compose.ui.unit.Dp = 50.dp,
    alignTop: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(RoundedCornerShape(10.dp))
            .background(CardFieldBoxBg)
            .border(1.dp, CardFieldBoxBorder, RoundedCornerShape(10.dp))
            .clickable { SoundManager.playClick(); onClick() }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = if (alignTop) Alignment.Top else Alignment.CenterVertically
    ) {
        content()
        Text("\u276F", color = CardArrowColor, fontSize = 13.sp)
    }
}

// ---- Reference jaisa dialog: teal header (title + X) + mint panel ----
@Composable
private fun PeDialogShell(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .padding(horizontal = 14.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF4DDDB0), Color(0xFF2FBF95))))
        ) {
            Box(Modifier.fillMaxWidth().height(58.dp), contentAlignment = Alignment.Center) {
                Text(title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
                BiCloseX(onClose, Modifier.align(Alignment.CenterEnd).padding(end = 10.dp))
            }
            Column(
                Modifier
                    .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFFE0FAF3))
                    .padding(horizontal = 14.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content
            )
        }
    }
}

// Save / Confirm button: badlav na ho to grey, badlav ho to peela
@Composable
private fun PeActionButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier
            .width(180.dp)
            .clip(shape)
            .background(Brush.verticalGradient(if (enabled) listOf(Color(0xFFFFD84A), Color(0xFFFFB300)) else listOf(Color(0xFFC9C9C9), Color(0xFFA6A6A6))))
            .border(1.5.dp, if (enabled) Color(0xFFE59A00) else Color(0xFF8E8E8E), shape)
            .then(if (enabled) Modifier.clickable { SoundManager.playClick(); onClick() } else Modifier)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) Color(0xFFB4540A) else Color(0xFF6E6E6E), fontSize = 24.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun TextInputDialog(
    title: String,
    initial: String,
    maxLen: Int,
    label: String = "",
    singleLine: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    val count = text.codePointCount(0, text.length)
    PeDialogShell(title, onClose = onDismiss) {
        if (label.isNotBlank()) {
            Text(label, color = Color(0xFF3E8C77), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp))
        }
        Box(
            Modifier
                .fillMaxWidth()
                .then(if (singleLine) Modifier else Modifier.height(150.dp))
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White)
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            BasicTextField(
                value = text,
                onValueChange = { text = if (it.codePointCount(0, it.length) <= maxLen) it else it.substring(0, it.offsetByCodePoints(0, maxLen)) }, // lamba paste radd nahi, limit tak kat kar
                singleLine = singleLine,
                textStyle = TextStyle(color = Color(0xFF666666), fontSize = 18.sp, fontWeight = FontWeight.Medium),
                cursorBrush = SolidColor(Color(0xFF3CCFA3)),
                modifier = Modifier.fillMaxWidth().then(if (singleLine) Modifier.padding(end = 56.dp) else Modifier)
            )
            Text(
                "$count/$maxLen", color = Color(0xFFC4C4C4), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(if (singleLine) Alignment.CenterEnd else Alignment.BottomEnd)
            )
        }
        Spacer(Modifier.height(18.dp))
        PeActionButton("Save", enabled = text != initial && text.isNotBlank()) { onConfirm(text.trim()) }
    }
}

@Composable
private fun FlagPickerDialog(onDismiss: () -> Unit, onSelect: (icon: String, name: String) -> Unit) {
    var picked by remember { mutableStateOf<Pair<String, String>?>(null) }
    PeDialogShell("Country", onClose = onDismiss) {
        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
            items(FLAG_LIST) { (icon, name) ->
                val sel = picked?.second == name
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (sel) Color(0xFFBFEBDC) else Color(0xFFD5EDE5))
                        .clickable { SoundManager.playClick(); picked = icon to name }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(icon, fontSize = 24.sp)
                    Spacer(Modifier.width(16.dp))
                    Text(name, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color(0xFF636363), maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        PeActionButton("Confirm", enabled = picked != null) { picked?.let { onSelect(it.first, it.second) } }
    }
}


// ---------------- Edit Profile (pencil) — POORI screen ----------------
// Upar: hara banner + DP + naam + abhi doosron ko dikhne wala crown (live preview).
// "Basic Info" card: Name / Bio / Gender / Country. "Royal Badge" card: game ke ASLI chalte crowns (svga_royal) mein se
// chuno — Hide, Royal 1 ... apna asli Royal. Fayde asli Royal ke hi (server royal_show.go), sirf badge badalta hai.
private val EiTitle = Color(0xFF4B8070)
private val EiText = Color(0xFF3B6F61)
private val EiSub = Color(0xFF8FB5A9)

@Composable
private fun EditInfoDialog(
    profile: UserProfile,
    onClose: () -> Unit,
    onName: () -> Unit,
    onBio: () -> Unit,
    onFlag: () -> Unit,
    onGender: (String) -> Unit
) {
    val realRoyal = RoyalStore.state.level.coerceIn(0, 5)
    var shown by remember { mutableStateOf(-1) } // -1 = asli
    var saving by remember { mutableStateOf(-2) } // jis option ka jawab aa raha hai
    DisposableEffect(Unit) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val l: (com.voiceludo.app.net.ServerMessage) -> Unit = { m ->
            if (m is com.voiceludo.app.net.ServerMessage.RoyalShow) main.post { shown = m.value; saving = -2 }
            else if (m is com.voiceludo.app.net.ServerMessage.Err) main.post { saving = -2 }
        }
        BackendClient.addListener(l)
        BackendClient.royalShowGet()
        onDispose { BackendClient.removeListener(l) }
    }
    val cur = if (shown < 0 || shown > realRoyal) realRoyal else shown // doosron ko abhi yeh dikhta hai
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFFDDF0EA)).verticalScroll(rememberScrollState())) {
            // ---- Upar ka banner + live preview ----
            Box(Modifier.fillMaxWidth()) {
                Box(
                    Modifier.fillMaxWidth().height(150.dp).background(
                        Brush.verticalGradient(listOf(Color(0xFF0B4A33), Color(0xFF128556), Color(0xFF1FB574)))
                    )
                ) {
                    Row(
                        Modifier.statusBarsPadding().padding(start = 6.dp, top = 6.dp, end = 12.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(42.dp).clip(CircleShape).clickable { SoundManager.playClick(); onClose() },
                            contentAlignment = Alignment.Center
                        ) { Text("‹", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black) }
                        Text("Edit Profile", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                    }
                }
                Column(Modifier.fillMaxWidth().padding(top = 96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val av = profile.avatarUri.takeIf { it.startsWith("http") } ?: BackendClient.myAvatar
                    Box(
                        Modifier.size(96.dp).clip(CircleShape).background(Color(0xFF0D2818))
                            .border(3.dp, Brush.linearGradient(royalSkinOf(cur).metal), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        coil.compose.AsyncImage(
                            model = av.ifBlank { DEFAULT_AVATAR }, contentDescription = "avatar",
                            contentScale = ContentScale.Crop, modifier = Modifier.size(90.dp).clip(CircleShape)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    RoyalNameText(profile.name.ifBlank { "Your Name" }, cur, Color(0xFF2E6B5A), 21.sp, Modifier.padding(horizontal = 40.dp))
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (cur in 1..5) {
                            RoyalCrownLive(cur, 30.dp)
                            Box(Modifier.padding(horizontal = 6.dp).width(1.5.dp).height(16.dp).background(Color(0xFF9CC9BD)))
                        }
                        Text(profile.flagIcon.ifBlank { "🌐" }, fontSize = 22.sp)
                        Spacer(Modifier.width(6.dp))
                        GenderIcon(profile.gender, 22.dp)
                    }
                    Text("Preview — this is how others see you", color = EiSub, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(6.dp))

            // ---- Basic Info ----
            RoyalProfileCard(realRoyal, "Basic Info") {
                EiRow("Name", onName) {
                    Text(profile.name.ifBlank { "Tap to set" }, color = EiText, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
                EiDash()
                EiRow("Bio", onBio) {
                    Text(profile.bio.ifBlank { "Tap to write your bio" }, color = if (profile.bio.isBlank()) EiSub else EiText, fontSize = 14.sp,
                        maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
                EiDash()
                EiRow("Gender", null) {
                    Spacer(Modifier.weight(1f))
                    listOf("male" to "Male", "female" to "Female").forEach { (v, lab) ->
                        val sel = profile.gender == v
                        Row(
                            Modifier.padding(start = 8.dp).clip(RoundedCornerShape(20.dp))
                                .background(
                                    if (sel) Brush.horizontalGradient(if (v == "male") listOf(Color(0xFF4FA8FF), Color(0xFF2B6FE0)) else listOf(Color(0xFFFF8FC8), Color(0xFFE04C9B)))
                                    else Brush.horizontalGradient(listOf(Color(0xFFEFFFF9), Color(0xFFEFFFF9)))
                                )
                                .border(1.dp, if (sel) Color.Transparent else Color(0xFFB5D8D1), RoundedCornerShape(20.dp))
                                .clickable { SoundManager.playClick(); if (!sel) onGender(v) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GenderIcon(v, 18.dp)
                            Spacer(Modifier.width(4.dp))
                            Text(lab, color = if (sel) Color.White else EiText, fontSize = 14.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
                EiDash()
                EiRow("Country", onFlag) {
                    Spacer(Modifier.weight(1f))
                    Text(profile.flagIcon.ifBlank { "🌐" }, fontSize = 24.sp)
                    Spacer(Modifier.width(6.dp))
                    Text(profile.flagName.ifBlank { "Choose" }, color = EiText, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }

            // ---- Royal Badge (game ke asli crowns) ----
            if (realRoyal >= 1) {
                RoyalProfileCard(realRoyal, "Royal Badge") {
                    Text(
                        "Choose which Royal others see. Your benefits stay Royal $realRoyal.",
                        color = EiTitle, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 16.dp, end = 14.dp, top = 10.dp)
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        (listOf(0) + (1..realRoyal).toList()).forEach { k ->
                            EiCrownOption(k, selected = cur == k, busy = saving == k, modifier = Modifier.weight(1f)) {
                                if (cur != k && saving == -2) { saving = k; BackendClient.royalShow(if (k == realRoyal) -1 else k) }
                            }
                        }
                        repeat(5 - realRoyal) { Spacer(Modifier.weight(1f)) } // jagah barabar (6 khane)
                    }
                    Text(
                        when { cur == 0 -> "Hidden — others won't see your Royal crown."; cur < realRoyal -> "Others see Royal $cur."; else -> "Others see your real Royal $realRoyal." },
                        color = Color(0xFFB8860B), fontSize = 13.sp, fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(start = 16.dp, end = 14.dp, bottom = 12.dp)
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

// Card ke andar ek line: label (baayein) + value (daayein) + teer
@Composable
private fun EiRow(label: String, onClick: (() -> Unit)?, value: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.clickable { SoundManager.playClick(); onClick() } else Modifier)
            .padding(start = 16.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = EiTitle, fontSize = 17.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(84.dp))
        value()
        if (onClick != null) {
            Spacer(Modifier.width(6.dp))
            Text("›", color = Color(0xFF79B8A5), fontSize = 26.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun EiDash() {
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.5.dp)) {
        drawLine(
            Color(0xFF9CC9BD), androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(size.width, 0f),
            strokeWidth = size.height, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 9f))
        )
    }
}

// Ek crown ka khana: game ka asli chalta crown (Hide = wahi crown halka / be-rang + laal kraas). Chuna hua = sunehri chamakti kinari + ✓
@Composable
private fun EiCrownOption(level: Int, selected: Boolean, busy: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val tr = androidx.compose.animation.core.rememberInfiniteTransition(label = "ei")
    val glow by tr.animateFloat(
        0.45f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(900), androidx.compose.animation.core.RepeatMode.Reverse),
        label = "g"
    )
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).clickable { SoundManager.playClick(); onClick() }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                .background(if (selected) Color(0xFFFFF4D2) else Color(0xFFF4FBF8))
                .border(
                    if (selected) 2.5.dp else 1.dp,
                    if (selected) Color(0xFFD4A017).copy(alpha = glow) else Color(0xFFCFE5DD),
                    RoundedCornerShape(12.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (level == 0) {
                coil.compose.AsyncImage(
                    model = "file:///android_asset/royal/crown_1.png", contentDescription = "Hide",
                    modifier = Modifier.fillMaxSize(0.72f).alpha(0.45f),
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                        androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) }
                    )
                )
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize(0.62f)) {
                    drawLine(Color(0xFFE53935), androidx.compose.ui.geometry.Offset(0f, size.height), androidx.compose.ui.geometry.Offset(size.width, 0f), strokeWidth = 5f)
                }
            } else {
                RoyalCrownLive(level, 40.dp) // game ka asli chalta crown
            }
            if (selected) Box(
                Modifier.align(Alignment.TopEnd).padding(2.dp).size(16.dp).clip(CircleShape).background(Color(0xFF2FBF95)),
                contentAlignment = Alignment.Center
            ) { Text("✓", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black) }
            if (busy) Box(Modifier.matchParentSize().background(Color(0x55FFFFFF)), contentAlignment = Alignment.Center) { Text("⏳", fontSize = 14.sp) }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            if (level == 0) "Hide" else "Royal $level",
            color = if (selected) Color(0xFFB8860B) else EiTitle, fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1
        )
    }
}
