package com.voiceludo.app.ui.voiceparty

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.voiceludo.app.ui.common.AsyncImage
import com.opensource.svgaplayer.SVGAImageView
import com.opensource.svgaplayer.SVGAParser
import com.opensource.svgaplayer.SVGAVideoEntity
import com.voiceludo.app.R
import com.voiceludo.app.audio.SoundManager
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

// ============================================================================
// Basic Info — profile DP par tap karne par khulne wala section.
//   Tab 1: Profile Frame (Obtained / Golds / Diamonds / VIP)
//   Tab 2: Profile Photo (12 preset photos) + Upload button (apni photo, square crop ke saath)
// Photos:  app/src/main/assets/avatars/defaultPhoto_1..12.webp
// Frames:  FrameCatalog.kt
// ============================================================================

private val BiTeal = Color(0xFF3CCFA3)
private val BiTealDark = Color(0xFF1C8A6E)
private val BiPanel = Color(0xFFF2FFFA)
private const val PRESET_COUNT = 12

// ---------------- Frame ko dikhana ----------------

// Chalti hui SVGA frames ka chhota cache (sirf 6) — warna bahut saare frame dekhne par memory bhar jati.
private val frameSvgaCache = object : LinkedHashMap<String, SVGAVideoEntity>(8, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SVGAVideoEntity>?): Boolean = size > 6
}

@Composable
private fun FrameSvga(asset: String, size: Dp, modifier: Modifier = Modifier) {
    val holder = remember { arrayOfNulls<SVGAImageView>(1) }
    DisposableEffect(Unit) {
        onDispose {
            holder[0]?.stopAnimation(true)
            holder[0] = null
        }
    }
    key(asset) {
        AndroidView(
            modifier = modifier.size(size),
            factory = { ctx ->
                SVGAImageView(ctx).apply {
                    holder[0] = this
                    loops = 0
                    clearsAfterStop = false
                    scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                    isClickable = false
                    isFocusable = false
                    val self = this
                    val cached = frameSvgaCache[asset]
                    if (cached != null) {
                        self.setVideoItem(cached)
                        self.startAnimation()
                    } else runCatching {
                        SVGAParser(ctx).decodeFromAssets(
                            asset,
                            object : SVGAParser.ParseCompletion {
                                override fun onComplete(videoItem: SVGAVideoEntity) {
                                    frameSvgaCache[asset] = videoItem
                                    self.setVideoItem(videoItem)
                                    self.startAnimation()
                                }

                                override fun onError() {}
                            }
                        )
                    }
                }
            }
        )
    }
}

// Sirf frame (animation ho to chalti hui, warna static png)
@Composable
fun FrameImage(f: FrameDef, size: Dp, modifier: Modifier = Modifier) {
    if (f.animated) {
        FrameSvga(f.asset, size, modifier)
    } else {
        AsyncImage(
            model = "file:///android_asset/" + f.asset,
            contentDescription = null,
            modifier = modifier.size(size),
            contentScale = ContentScale.Fit
        )
    }
}

// Photo + uske ird gird frame. size = frame ka poora size; photo frame ke andar wali gol jagah mein aati hai.
@Composable
fun FramedAvatar(frameId: String, size: Dp, modifier: Modifier = Modifier, photo: @Composable (Dp) -> Unit) {
    val f = FrameCatalog.get(frameId)
    val inner = size * f.fit // photo bari, frame us se thoda hi bada (FrameDef.fit)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Box(Modifier.size(inner).clip(CircleShape)) { photo(inner) }
        FrameImage(f, size)
    }
}

// ---------------- Chhote icons (X aur camera) ----------------

@Composable
internal fun BiCloseX(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.size(44.dp).clickable { SoundManager.playClick(); onClick() }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(26.dp)) {
            val w = size.width
            val st = 7.dp.toPx()
            drawLine(BiTealDark, Offset(st / 2, st / 2), Offset(w - st / 2, w - st / 2), st, StrokeCap.Round)
            drawLine(BiTealDark, Offset(w - st / 2, st / 2), Offset(st / 2, w - st / 2), st, StrokeCap.Round)
        }
    }
}

@Composable
private fun BiCameraIcon(size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val c = Color(0xFFB4540A)
        val sw = 2.6.dp.toPx()
        // upar ka chhota ubhar
        drawRoundRect(c, Offset(w * 0.30f, h * 0.10f), Size(w * 0.30f, h * 0.18f), CornerRadius(3.dp.toPx()), style = Stroke(sw))
        // camera ka body
        drawRoundRect(c, Offset(w * 0.06f, h * 0.24f), Size(w * 0.88f, h * 0.66f), CornerRadius(6.dp.toPx()), style = Stroke(sw))
        // lens
        drawCircle(c, w * 0.20f, Offset(w * 0.50f, h * 0.57f), style = Stroke(sw))
    }
}

// ---------------- Dialog ----------------

@Composable
fun BasicInfoDialog(
    avatarModel: Any,
    activeFrameId: String,
    selectedPreset: Int,
    onClose: () -> Unit,
    onUpload: () -> Unit,
    onPickPreset: (Int) -> Unit,
    onUseFrame: (String) -> Unit
) {
    var tab by remember { mutableStateOf(1) }            // 0 = Profile Frame, 1 = Profile Photo (pehle photo khulti hai)
    var subTab by remember { mutableStateOf(0) }         // 0 Obtained, 1 Golds, 2 Diamonds, 3 VIP, 4 Royal, 5 Gift
    var previewId by remember { mutableStateOf(activeFrameId) }
    LaunchedEffect(activeFrameId) { previewId = activeFrameId }
    val noRipple = remember { MutableInteractionSource() }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().clickable(interactionSource = noRipple, indication = null) { onClose() },
            contentAlignment = Alignment.Center
        ) {
            Column(
                Modifier
                    .padding(horizontal = 8.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(0.76f)
                    .shadow(20.dp, RoundedCornerShape(26.dp))
                    .clip(RoundedCornerShape(26.dp))
                    // Asli panel: gehra emerald sheesha + sunehri patli kinari (pehle chamakdar cartoon hara tha)
                    .background(Brush.verticalGradient(listOf(Color(0xFF1B6B53), Color(0xFF114A3A), Color(0xFF0B3529))))
                    .border(1.5.dp, Brush.verticalGradient(listOf(Color(0xFFFFF0B0), Color(0x66E0A100))), RoundedCornerShape(26.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
            ) {
                // ---- Header ----
                Box(
                    Modifier.fillMaxWidth().height(58.dp).background(Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color(0x00FFFFFF)))),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Basic Info", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black,
                        style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0x99000000), Offset(0f, 2f), 4f))
                    )
                    GameCloseIcon(32.dp, Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).clickable { SoundManager.playClick(); onClose() })
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(1.dp)
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0x88FFE27A), Color.Transparent))))
                }

                // ---- Body ----
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, bottom = 8.dp, top = 6.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0x26000000))
                        .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(20.dp))
                ) {
                    // Upar ki row: photo (frame ke saath) + likhai + button
                    val shownFrame = if (tab == 0) previewId else activeFrameId
                    Row(
                        Modifier.fillMaxWidth().height(104.dp).padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                        // peeche roshni ka gola (spotlight)
                        Box(Modifier.size(96.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0x55BFFFE6), Color(0x00BFFFE6)))))
                        FramedAvatar(shownFrame, 88.dp) { d ->
                            AsyncImage(
                                model = avatarModel,
                                contentDescription = null,
                                modifier = Modifier.size(d),
                                contentScale = ContentScale.Crop
                            )
                        }
                        }
                        Spacer(Modifier.width(8.dp))
                        if (tab == 1) {
                            Text(
                                "Select your\nprofile photo",
                                color = Color(0xE6FFFFFF), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center, lineHeight = 22.sp, softWrap = false,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(6.dp))
                            // Upload button: reference screenshot se kata hua image
                            BiGoldButton("Upload", camera = true) { onUpload() }
                        } else {
                            // Frame ka hal server se (kaun sa khula hai, kaise khulta hai)
                            val frameInfo = com.voiceludo.app.net.FrameStore.info(previewId)
                            val isActive = previewId == activeFrameId
                            val canUse = previewId == FrameCatalog.CLASSIC || frameInfo?.owned == true
                            Text(
                                if (!canUse && frameInfo != null) frameUnlockText(frameInfo) else FrameCatalog.name(previewId),
                                color = Color(0xE6FFFFFF), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(start = 6.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            when {
                                isActive -> BiPill("\u2713 Active", Color(0xFF2BC46B), Color.White, false) { }
                                canUse -> BiGoldButton("Use") { onUseFrame(previewId) }
                                frameInfo != null && frameInfo.kind == "coins" ->
                                    BiGoldButton("Buy") { com.voiceludo.app.net.BackendClient.frameBuy(previewId) }
                                frameInfo != null && frameInfo.kind == "diamonds" ->
                                    BiGoldButton("Buy") { com.voiceludo.app.net.BackendClient.frameBuy(previewId) }
                                else -> BiPill(frameLockLabel(frameInfo), Color(0x33FFFFFF), Color(0xCCFFFFFF), false) { }
                            }
                        }
                    }

                    // Tabs: Profile Frame | Profile Photo
                    // Segmented tabs (sheesha) — chuni hui par hari chamak + sunehri kinari
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(RoundedCornerShape(14.dp))
                            .background(Color(0x33000000)).border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(14.dp)).padding(3.dp)
                    ) {
                        BiTab("Profile Frame", tab == 0, Modifier.weight(1f)) { tab = 0 }
                        BiTab("Profile Photo", tab == 1, Modifier.weight(1f)) { tab = 1 }
                    }
                    Spacer(Modifier.height(6.dp))

                    // Tab ka content
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0x1A000000))
                    ) {
                        if (tab == 1) PhotoGrid(selectedPreset, onPickPreset)
                        else FrameTab(subTab, { subTab = it }, previewId, activeFrameId) { previewId = it }
                    }
                }
            }
        }
    }
}

@Composable
private fun BiPill(text: String, bg: Color, fg: Color, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(bg.copy(alpha = (bg.alpha * 1.0f).coerceAtMost(1f)), bg)))
            .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(22.dp))
            .then(if (enabled) Modifier.clickable { SoundManager.playClick(); onClick() } else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = fg, fontSize = 15.sp, fontWeight = FontWeight.Black, maxLines = 1)
    }
}

// Sunehra 3D button (neeche gehra kinara + upar sheesha), dabane par andar dabta hai. camera = Upload ka nishan.
@Composable
private fun BiGoldButton(text: String, camera: Boolean = false, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    Box(Modifier.height(46.dp).clickable(interactionSource = press, indication = null) { SoundManager.playClick(); onClick() }) {
        Box(Modifier.matchParentSize().padding(top = 4.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFA86A00)))
        Row(
            Modifier.offset(y = if (pressed) 3.dp else 0.dp).height(42.dp).clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFFFF1A8), Color(0xFFFFC21A), Color(0xFFF29A00))))
                .border(1.dp, Color(0xFFFFF6D0), RoundedCornerShape(16.dp))
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(listOf(Color(0x55FFFFFF), Color(0x00FFFFFF)), endY = size.height * 0.5f))
                }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (camera) { BiCameraIcon(20.dp); Spacer(Modifier.width(6.dp)) }
            Text(text, color = Color(0xFF5A2C00), fontSize = 16.sp, fontWeight = FontWeight.Black, maxLines = 1)
        }
    }
}

@Composable
private fun BiTab(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(42.dp)
            .clip(RoundedCornerShape(11.dp))
            .then(
                if (selected) Modifier.background(Brush.verticalGradient(listOf(Color(0xFF2FBF8C), Color(0xFF168A62))))
                    .border(1.dp, Color(0x99FFE27A), RoundedCornerShape(11.dp))
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color(0x00FFFFFF)), endY = size.height * 0.5f))
                    }
                else Modifier
            )
            .clickable { SoundManager.playClick(); onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (selected) Color.White else Color(0x99E6FFF5),
            fontSize = 16.sp, fontWeight = FontWeight.Black, maxLines = 1
        )
    }
}

// ---------------- Profile Photo tab ----------------

@Composable
private fun PhotoGrid(selectedPreset: Int, onPick: (Int) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items((1..PRESET_COUNT).toList()) { n ->
            val sel = n == selectedPreset
            Box(Modifier.aspectRatio(1f)) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .shadow(5.dp, CircleShape)
                        .clip(CircleShape)
                        .border(if (sel) 3.dp else 1.5.dp, if (sel) Brush.linearGradient(listOf(Color(0xFFFFF3B0), Color(0xFFE0A100))) else Brush.linearGradient(listOf(Color(0x66FFFFFF), Color(0x22FFFFFF))), CircleShape)
                        .clickable { SoundManager.playClick(); onPick(n) }
                ) {
                    AsyncImage(
                        model = "file:///android_asset/avatars/defaultPhoto_$n.webp",
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                if (sel) Box(
                    Modifier.align(Alignment.BottomEnd).size(22.dp).clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFFFFE27A), Color(0xFFE0A100)))).border(1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) { Text("\u2713", color = Color(0xFF5A2C00), fontSize = 13.sp, fontWeight = FontWeight.Black) }
            }
        }
    }
}

// ---------------- Profile Frame tab ----------------

@Composable
private fun FrameTab(subTab: Int, onSubTab: (Int) -> Unit, previewId: String, activeId: String, onPreview: (String) -> Unit) {
    val titles = listOf("Obtained", "Golds", "Diamonds", "VIP", "Royal", "Gift")
    // Frames ki list aur rules server se (frames.go)
    LaunchedEffect(Unit) { com.voiceludo.app.net.BackendClient.framesGet() }
    val infos = com.voiceludo.app.net.FrameStore.frames
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            titles.forEachIndexed { i, t ->
                val sel = i == subTab
                Box(
                    Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (sel) Brush.verticalGradient(listOf(Color(0xFFFFE58A), Color(0xFFE0A100))) else Brush.verticalGradient(listOf(Color(0x24FFFFFF), Color(0x10FFFFFF))))
                        .border(1.dp, if (sel) Color(0xFFFFF3C4) else Color(0x33FFFFFF), RoundedCornerShape(18.dp))
                        .clickable { SoundManager.playClick(); onSubTab(i) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(t, color = if (sel) Color(0xFF4A2E00) else Color(0xCCE6FFF5), fontSize = 15.sp, fontWeight = FontWeight.Black, maxLines = 1)
                }
            }
        }
        // Section ki patti
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xAAFFD86A)))))
            Text(titles[subTab], color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 10.dp))
            Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(Color(0xAAFFD86A), Color.Transparent))))
        }
        val shownInfos = when (subTab) {
            0 -> infos.filter { it.owned && it.kind != "off" }
            1 -> infos.filter { it.kind == "coins" }
            2 -> infos.filter { it.kind == "diamonds" }
            3 -> infos.filter { it.kind == "vip" }
            4 -> infos.filter { it.kind == "royal" }
            else -> infos.filter { it.kind == "gift" }
        }
        val infoById = infos.associateBy { it.id }
        val list: List<FrameDef> = shownInfos.map { FrameCatalog.get(it.id) }
        if (list.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (infos.isEmpty()) "Loading..." else "No frames here yet", color = Color(0x99E6FFF5), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(list, key = { it.id }) { f ->
                    val previewed = f.id == previewId
                    Box(
                        Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF1E5546), Color(0xFF0E2E25))))
                            .drawWithContent {
                                drawRect(Brush.radialGradient(listOf(Color(0x30FFFFFF), Color(0x00FFFFFF)), center = Offset(size.width / 2f, size.height * 0.4f), radius = size.width * 0.6f))
                                drawContent()
                            }
                            .border(
                                if (previewed) 2.dp else 1.dp,
                                if (previewed) Brush.verticalGradient(listOf(Color(0xFFFFF3B0), Color(0xFFE0A100))) else Brush.verticalGradient(listOf(Color(0x44FFFFFF), Color(0x11FFFFFF))),
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { SoundManager.playClick(); onPreview(f.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        // frame ke andar halka gol (jaise screenshot mein photo ki jagah)
                        Box(Modifier.fillMaxSize(f.inner * 0.98f).clip(CircleShape).background(Color(0x33FFFFFF)))
                        AsyncImage(
                            model = "file:///android_asset/" + f.preview,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize().padding(2.dp),
                            contentScale = ContentScale.Fit
                        )
                        if (f.id == activeId) {
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp).clip(CircleShape)
                                    .background(Brush.verticalGradient(listOf(Color(0xFF4BE3A8), Color(0xFF1FB37C)))).border(1.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center
                            ) { Text("\u2713", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black) }
                        }
                        val fInfo = infoById[f.id]
                        if (fInfo != null && !fInfo.owned) {
                            Text(
                                frameLockLabel(fInfo),
                                color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp)
                                    .clip(RoundedCornerShape(6.dp)).background(Color(0xAA000000)).padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------- Apni photo: square crop ----------------

// Gallery se chuni photo ko beech se square kaat kar (max 720px) wapas deta hai. Fail ho to null (asli photo hi jayegi).
internal fun cropSquareImage(bytes: ByteArray, mime: String): Pair<ByteArray, String>? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxSide / sample > 1600) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp: Bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null

        // JPEG ki ghumi hui (EXIF) photo seedhi karo
        if (mime == "image/jpeg" || mime == "image/jpg") {
            val rot = runCatching {
                when (android.media.ExifInterface(ByteArrayInputStream(bytes))
                    .getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }.getOrDefault(0f)
            if (rot != 0f) {
                val m = Matrix().apply { postRotate(rot) }
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            }
        }

        val side = minOf(bmp.width, bmp.height)
        var sq = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
        // DP ke liye 512px kaafi hai (chhoti file = jaldi upload, photo server par kam bojh)
        if (side > 512) sq = Bitmap.createScaledBitmap(sq, 512, 512, true)

        val out = ByteArrayOutputStream()
        return if (mime == "image/png") {
            sq.compress(Bitmap.CompressFormat.PNG, 100, out)
            Pair(out.toByteArray(), "image/png")
        } else {
            sq.compress(Bitmap.CompressFormat.JPEG, 86, out)
            Pair(out.toByteArray(), "image/jpeg")
        }
    } catch (_: Throwable) {
        null
    }
}

// ---------------- Frame kholne ke rules ka text (server ke rule se) ----------------

private fun frameUnlockText(i: com.voiceludo.app.net.FrameInfo): String = when (i.kind) {
    "gift" -> "Send the ${i.giftName.ifBlank { "required" }} gift to unlock"
    "vip" -> "Unlocked with VIP " + i.value.replaceFirstChar { it.uppercase() }
    "royal" -> "Unlocked at Royal ${i.amount}"
    "coins" -> "${i.amount} Golds"
    "diamonds" -> "${i.amount} Diamonds"
    else -> "Locked"
}

private fun frameLockLabel(i: com.voiceludo.app.net.FrameInfo?): String {
    if (i == null) return "Locked"
    return when (i.kind) {
        "gift" -> "Gift"
        "vip" -> "VIP " + i.value.replaceFirstChar { it.uppercase() }
        "royal" -> "Royal ${i.amount}"
        "coins" -> "${i.amount} Golds"
        "diamonds" -> "${i.amount} Diamonds"
        else -> "Locked"
    }
}
