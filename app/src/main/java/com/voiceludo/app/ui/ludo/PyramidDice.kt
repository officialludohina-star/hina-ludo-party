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
// Purana naam (Pyramid) — ab har dice skin ke liye SkinDiceFx.
@Composable
fun PyramidDiceFx(six: Boolean, modifier: Modifier = Modifier, boxDp: Float = 50f, onDone: (() -> Unit)? = null) =
    SkinDiceFx("10001", six, modifier, boxDp, onDone)

// Skin ki .svga: six=false -> shuru ke rollFrames baar baar (ghoomna); six=true -> sixFrom se aakhir tak EK dafa, phir onDone.
// View itna bara banta hai ke .svga ka dice bilkul boxDp jitna ho, aur itna khiskaya jata hai ke dice dabbe ke beech aaye.
@Composable
fun SkinDiceFx(skinId: String, six: Boolean, modifier: Modifier = Modifier, boxDp: Float = 50f, onDone: (() -> Unit)? = null) {
    val sp = DiceSkins.spec(skinId)
    val k = boxDp / sp.dice
    val dx = sp.cx - sp.canvasW / 2f
    val dy = sp.cy - sp.canvasH / 2f
    val done = androidx.compose.runtime.rememberUpdatedState(onDone)
    val holder = remember { arrayOfNulls<SVGAImageView>(1) }
    DisposableEffect(Unit) {
        onDispose {
            holder[0]?.stopAnimation(true)
            holder[0] = null
        }
    }
    key(six, skinId) {
        AndroidView(
            modifier = modifier
                .wrapContentSize(unbounded = true)
                .requiredSize((sp.canvasW * k).dp, (sp.canvasH * k).dp)
                .graphicsLayer {
                    translationX = -dx * k * density
                    translationY = -dy * k * density
                },
            factory = { ctx ->
                SVGAImageView(ctx).apply {
                    holder[0] = this
                    isClickable = false
                    isFocusable = false
                    scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                    clearsAfterStop = false
                    fillMode = SVGAImageView.FillMode.Forward
                    loops = if (six) 1 else 0                 // roll = jab tak ghoome, 6 = ek dafa
                    callback = object : SVGACallback {
                        override fun onPause() {}
                        override fun onFinished() { if (six) done.value?.invoke() }
                        override fun onRepeat() {}
                        override fun onStep(frame: Int, percentage: Double) {}
                    }
                    val self = this
                    SvgaMem.load(ctx, DiceSkins.fx(skinId)) { video ->
                        if (holder[0] === self) {
                            self.setVideoItem(video)
                            val range = if (six) SVGARange(sp.sixFrom, (video.frames - sp.sixFrom).coerceAtLeast(1))
                                        else SVGARange(0, sp.rollFrames.coerceAtMost(video.frames))
                            self.startAnimation(range, false)
                        }
                    }
                }
            }
        )
    }
}
