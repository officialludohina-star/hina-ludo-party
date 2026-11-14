package com.voiceludo.app.ui.voiceparty
import com.voiceludo.app.ui.common.safePop

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.voiceludo.app.audio.SoundManager
import com.voiceludo.app.net.AppConfigStore
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.ui.common.ConfigScreenElements
import com.voiceludo.app.ui.common.RemoteArt
import com.voiceludo.app.ui.common.cfgElement
import com.voiceludo.app.ui.common.parseConfigColor
import java.io.File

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
private fun GenderIcon(gender: String, size: androidx.compose.ui.unit.Dp) {
    val isFemale = gender == "female"
    AsyncImage(
        model = if (isFemale) FEMALE_ICON else MALE_ICON,
        contentDescription = gender,
        modifier = Modifier.size(size).clip(CircleShape),
        contentScale = ContentScale.Crop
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
    var profile by remember { mutableStateOf(ProfileStore.get(context)) }
    // Game ID — bekend se milta hai (BackendClient.gameId). Agar kisi wajah se
    // abhi tak load nahi hui (jaise app dobara khuli aur auth response ka
    // intezar hai), to locally save ki hui id (SessionStore) fallback ke
    // taur par dikha dete hain.
    val gameId = remember {
        BackendClient.gameId.takeIf { it > 0 }
            ?: com.voiceludo.app.net.SessionStore.getGameId(context)
    }
    var idCopied by remember { mutableStateOf(false) }

    var showNameDialog by remember { mutableStateOf(false) }
    var showBioDialog by remember { mutableStateOf(false) }
    var showGenderDialog by remember { mutableStateOf(false) }
    var showFlagDialog by remember { mutableStateOf(false) }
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
        if (presetNo == 0 && (mime == "image/jpeg" || mime == "image/jpg" || mime == "image/png" || mime == "image/webp")) {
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
            onEditBio = { showBioDialog = true }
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
                    pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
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


    // ---- Name modal ----
    if (showNameDialog) {
        TextInputDialog(
            title = "Enter name (max 24 chars)",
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
            title = "Bio (max ${RoyalStore.state.bioMax} chars)",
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
        AlertDialog(
            onDismissRequest = { showGenderDialog = false },
            title = { Text("Select gender", fontWeight = FontWeight.Black) },
            text = {
                Column {
                    listOf("male" to "Male", "female" to "Female").forEach { (value, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    SoundManager.playClick()
                                    ProfileStore.saveGender(context, value)
                                    profile = ProfileStore.get(context)
                                    pushProfileToBackend(profile)
                                    showGenderDialog = false
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = profile.gender == value, onClick = {
                                SoundManager.playClick()
                                ProfileStore.saveGender(context, value)
                                profile = ProfileStore.get(context)
                                pushProfileToBackend(profile)
                                showGenderDialog = false
                            })
                            Spacer(Modifier.width(6.dp))
                            GenderIcon(value, 20.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { SoundManager.playClick(); showGenderDialog = false }) { Text("Close") }
            }
        )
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

@Composable
private fun TextInputDialog(
    title: String,
    initial: String,
    maxLen: Int,
    singleLine: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Black, fontSize = 14.sp) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.codePointCount(0, it.length) <= maxLen) text = it },
                    singleLine = singleLine,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text("${text.codePointCount(0, text.length)}/$maxLen", fontSize = 11.sp, color = Color.Gray)
            }
        },
        confirmButton = {
            TextButton(onClick = { SoundManager.playClick(); onConfirm(text) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = { SoundManager.playClick(); onDismiss() }) { Text("Cancel") }
        }
    )
}

@Composable
private fun FlagPickerDialog(onDismiss: () -> Unit, onSelect: (icon: String, name: String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        if (query.isBlank()) FLAG_LIST
        else FLAG_LIST.filter { it.second.contains(query, ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Country A-Z", fontWeight = FontWeight.Black, fontSize = 14.sp) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("Search country...", fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(filtered) { (icon, name) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { SoundManager.playClick(); onSelect(icon, name) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(icon, fontSize = 16.sp)
                            Spacer(Modifier.width(8.dp))
                            Text(name, fontSize = 13.sp, color = CardValueColor)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
