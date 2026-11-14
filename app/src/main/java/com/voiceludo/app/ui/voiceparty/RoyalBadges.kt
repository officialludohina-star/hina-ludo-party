package com.voiceludo.app.ui.voiceparty

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.opensource.svgaplayer.SVGAImageView
import com.opensource.svgaplayer.SVGAParser
import com.opensource.svgaplayer.SVGAVideoEntity

// ============================================================================
// Royal crown (Royal 1..5) aur VIP tag (Knight / Baron) — chalti hui SVGA animation.
// Files: app/src/main/assets/svga/  r1..r5.svga, vip_knight_tag.svga, vip_baron_tag.svga
// Server (party.go / party_card.go) har user ke saath "royal" (1..5) aur "vip" ("knight"|"baron") bhejta hai.
// ============================================================================

private val svgaAssetCache = HashMap<String, SVGAVideoEntity>()

// assets/ ki ek .svga file ko loop mein chalao
@Composable
fun SvgaAssetBadge(asset: String, size: Dp, modifier: Modifier = Modifier) {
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
                    loops = 0 // hamesha chalti rahe
                    clearsAfterStop = false
                    scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                    isClickable = false
                    isFocusable = false
                    val self = this
                    val cached = svgaAssetCache[asset]
                    if (cached != null) {
                        self.setVideoItem(cached)
                        self.startAnimation()
                    } else runCatching {
                        SVGAParser(ctx).decodeFromAssets(
                            asset,
                            object : SVGAParser.ParseCompletion {
                                override fun onComplete(videoItem: SVGAVideoEntity) {
                                    svgaAssetCache[asset] = videoItem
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

// Royal level 1..5 ka crown (0 ya is se bahar => kuch nahi)
@Composable
fun RoyalCrown(level: Int, size: Dp, modifier: Modifier = Modifier) {
    if (level in 1..5) SvgaAssetBadge("svga/r$level.svga", size, modifier)
}

// VIP tag: "knight" | "baron" (khali => kuch nahi)
@Composable
fun VipTag(tier: String, size: Dp, modifier: Modifier = Modifier) {
    val t = tier.lowercase()
    if (t == "knight" || t == "baron") SvgaAssetBadge("svga/vip_${t}_tag.svga", size, modifier)
}

// DP ke NEECHE chhota badge.
//   roomMode = true  (room: DP row, mic seat, join banner): Royal hai to SIRF Royal (thoda bada, upar-right), warna sirf VIP.
//   roomMode = false (profile card): dono saath (VIP left, Royal uske saath).
@Composable
fun DpBadgeRow(royal: Int, vip: String, vipSize: Dp, modifier: Modifier = Modifier, royalSize: Dp = vipSize, roomMode: Boolean = false) {
    val t = vip.lowercase()
    val hasVip = t == "knight" || t == "baron"
    val hasRoyal = royal in 1..5
    if (!hasVip && !hasRoyal) return
    if (roomMode) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            if (hasRoyal) RoyalCrown(royal, royalSize + 2.dp, Modifier.offset(x = 12.dp, y = (-3).dp))
            else VipTag(t, vipSize)
        }
        return
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        if (hasVip) VipTag(t, vipSize)
        if (hasRoyal) RoyalCrown(royal, royalSize)
    }
}
