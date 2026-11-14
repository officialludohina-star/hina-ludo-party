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
    val total = photoSize / f.inner
    FrameImage(f, total, modifier.requiredSize(total))
}
