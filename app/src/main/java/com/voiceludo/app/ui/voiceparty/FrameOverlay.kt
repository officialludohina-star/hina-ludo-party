package com.voiceludo.app.ui.voiceparty

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

// DP ke upar laga hua profile frame (server se aaya frame ID). photoSize = DP ka size; frame uske ird gird bahar tak
// faila hota hai (frame ke beech ka gol hissa DP ke size ka hota hai), isliye parent se bada ho sakta hai.
// Box ke andar `Modifier.align(Alignment.Center)` ke saath lagao. frameId khali ho ya Classic ("1") to kuch nahi lagta.
@Composable
fun FrameOverlay(frameId: String, photoSize: Dp, modifier: Modifier = Modifier) {
    if (frameId.isBlank() || frameId == FrameCatalog.CLASSIC) return
    val f = FrameCatalog.get(frameId)
    val total = photoSize / f.fit // DP se thoda hi bada (FrameDef.fit)
    FrameImage(f, total, modifier.requiredSize(total))
}

// Chhoti jagah (jaise mic seat) ke liye: frame ka poora size maxTotal se bada na ho, isliye DP ko frame ke andar wali
// gol jagah ke barabar (ya usse chhota) rakho. Frame aur DP dono mein yahi size use karo taake frame DP par theek baithe.
fun frameFitPhoto(frameId: String, photoSize: Dp, maxTotal: Dp): Dp {
    if (frameId.isBlank() || frameId == FrameCatalog.CLASSIC) return photoSize
    val fitted = maxTotal * FrameCatalog.get(frameId).fit
    return if (fitted < photoSize) fitted else photoSize
}

