package com.voiceludo.app.ui.ludo

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.opensource.svgaplayer.SVGACallback
import com.opensource.svgaplayer.SVGAImageView
import com.opensource.svgaplayer.utils.SVGARange
import com.voiceludo.app.ui.voiceparty.SvgaMem

// Pyramid (Misri) dice — skins/10001_fx.svga se:
//   frame 0-3   = dice ghoom raha hai  -> roll ke dauran yahi baar baar chalte hain
//   frame 4-34  = 6 par rukna + talwaarein / chamak -> 6 aane par ek dafa, aakhri frame par ruka rehta hai
// 1-5 aane par assets/dice/pyramid_N.webp (video se kaati hui asli tasveerein) — GameTuning.diceFace.
//
// SVGA ka canvas 326x317 hai; us mein ruka hua dice 76px ka hai aur beech se thora neeche (167.5, 181).
// Is liye view ko itna bara banate hain ke SVGA ka dice bilkul dice-box (50dp) jitna ho, aur itna upar
// khiskate hain ke dice box ke beech mein aaye — taake 1-5 ki tasveer aur SVGA ek hi size / jagah par dikhein.
private const val FX_W = 326f
private const val FX_H = 317f
private const val FX_DICE = 76f
private const val FX_DX = 167.5f - FX_W / 2f
private const val FX_DY = 181f - FX_H / 2f
private const val ROLL_FRAMES = 4      // 0..3
private const val SIX_FROM = 4         // 4..aakhir

@Composable
fun PyramidDiceFx(six: Boolean, modifier: Modifier = Modifier, boxDp: Float = 50f) {
    val k = boxDp / FX_DICE
    val holder = remember { arrayOfNulls<SVGAImageView>(1) }
    DisposableEffect(Unit) {
        onDispose {
            holder[0]?.stopAnimation(true)
            holder[0] = null
        }
    }
    key(six) {
        AndroidView(
            modifier = modifier
                .wrapContentSize(unbounded = true)
                .requiredSize((FX_W * k).dp, (FX_H * k).dp)
                .graphicsLayer {
                    translationX = -FX_DX * k * density
                    translationY = -FX_DY * k * density
                },
            factory = { ctx ->
                SVGAImageView(ctx).apply {
                    holder[0] = this
                    isClickable = false
                    isFocusable = false
                    scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                    clearsAfterStop = false
                    fillMode = SVGAImageView.FillMode.Forward // 6 ke baad aakhri frame (talwaarein) dikhta rahe
                    loops = if (six) 1 else 0                 // roll = jab tak ghoome, 6 = ek dafa
                    callback = object : SVGACallback {
                        override fun onPause() {}
                        override fun onFinished() {}
                        override fun onRepeat() {}
                        override fun onStep(frame: Int, percentage: Double) {}
                    }
                    val self = this
                    SvgaMem.load(ctx, GameTuning.PYRAMID_FX) { video ->
                        if (holder[0] === self) {
                            self.setVideoItem(video)
                            val range = if (six) SVGARange(SIX_FROM, (video.frames - SIX_FROM).coerceAtLeast(1))
                                        else SVGARange(0, ROLL_FRAMES.coerceAtMost(video.frames))
                            self.startAnimation(range, false)
                        }
                    }
                }
            }
        )
    }
}
