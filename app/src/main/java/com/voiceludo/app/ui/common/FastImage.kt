package com.voiceludo.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.DefaultAlpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage as CoilAsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import coil.size.Size

// ============================================================================
// FOREN DIKHNE WALI IMAGES (tab / screen badalte hi koi icon / background "reload" na ho)
// Sabab: pehle app ke andar ki images (file:///android_asset/...) layout ke size se load hoti thin,
// jabke prefetch 1024 size se hota tha — cache key alag hone se har screen par dobara decode hoti
// thin aur pehle khali / purani screen nazar aati thi.
// Ab: app ki apni (assets) images HAMESHA ek hi fixed size (1024) se load hoti hain — wahi size jo
// app khulte hi prefetch (ConfigAssetCache.prefetchLocalAssets) mein use hota hai. Memory cache
// mein pehle se hoti hain, isliye pehle hi frame par nazar aati hain.
// Baqi sab (avatar File / http / Uri) pehle jaisa hi chalta hai.
// ============================================================================
@Composable
fun AsyncImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    alpha: Float = DefaultAlpha,
    colorFilter: ColorFilter? = null,
    contentScale: ContentScale = ContentScale.Fit,
    alignment: Alignment = Alignment.Center,
    onSuccess: ((AsyncImagePainter.State.Success) -> Unit)? = null,
    onError: ((AsyncImagePainter.State.Error) -> Unit)? = null
) {
    val ctx = LocalContext.current
    val fixed = model is String && model.startsWith("file:///android_asset/")
    val m: Any? = if (fixed) {
        remember(model) { ImageRequest.Builder(ctx).data(model).size(Size(1024, 1024)).build() }
    } else model
    CoilAsyncImage(
        model = m,
        contentDescription = contentDescription,
        modifier = modifier,
        alpha = alpha,
        colorFilter = colorFilter,
        contentScale = contentScale,
        alignment = alignment,
        onSuccess = onSuccess,
        onError = onError
    )
}
