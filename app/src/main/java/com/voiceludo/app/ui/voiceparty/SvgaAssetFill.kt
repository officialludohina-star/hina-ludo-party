package com.voiceludo.app.ui.voiceparty

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.opensource.svgaplayer.SVGAImageView
import com.opensource.svgaplayer.SVGAParser
import com.opensource.svgaplayer.SVGAVideoEntity

// assets/ ki .svga file ko diye gaye modifier (size) mein loop mein chalata hai.
// SvgaAssetBadge (RoyalBadges.kt) jaisa hi hai, bas size modifier se aata hai (card jaisi chaukor / aspect-ratio jagahon ke liye).
private val svgaFillCache = HashMap<String, SVGAVideoEntity>()

@Composable
fun SvgaAssetFill(asset: String, modifier: Modifier = Modifier) {
    val holder = remember { arrayOfNulls<SVGAImageView>(1) }
    DisposableEffect(Unit) {
        onDispose {
            holder[0]?.stopAnimation(true)
            holder[0] = null
        }
    }
    key(asset) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                SVGAImageView(ctx).apply {
                    holder[0] = this
                    loops = 0 // hamesha chalti rahe
                    clearsAfterStop = false
                    scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                    isClickable = false
                    isFocusable = false
                    val self = this
                    val cached = svgaFillCache[asset]
                    if (cached != null) {
                        self.setVideoItem(cached)
                        self.startAnimation()
                    } else runCatching {
                        SVGAParser(ctx).decodeFromAssets(
                            asset,
                            object : SVGAParser.ParseCompletion {
                                override fun onComplete(videoItem: SVGAVideoEntity) {
                                    svgaFillCache[asset] = videoItem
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
