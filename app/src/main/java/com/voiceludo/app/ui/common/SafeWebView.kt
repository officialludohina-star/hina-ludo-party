package com.voiceludo.app.ui.common

// ============================================================================
// WebView ka renderer (Chrome ka alag process) kabhi memory kam hone par band ho jata hai. Android ka QAIDA: agar app
// onRenderProcessGone() mein "sambhal liya" (true) na bataye to POORI APP band (crash) ho jati hai — "game band ho jata
// hai" wali shikayat. Ye client har animation / SVG / sticker WebView par lagta hai: renderer gire to sirf wo WebView
// khamoshi se hat jata hai, app chalti rehti hai.
// ============================================================================

import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient

open class SafeWebViewClient : WebViewClient() {
    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
        try {
            (view?.parent as? android.view.ViewGroup)?.removeView(view)
            view?.destroy()
        } catch (_: Throwable) { }
        return true // app band NA ho
    }
}

/** Animation wale WebView ke liye: crash-safe client + halka (scroll / zoom / focus band). */
fun WebView.makeSafeAnimView() {
    webViewClient = SafeWebViewClient()
    isVerticalScrollBarEnabled = false
    isHorizontalScrollBarEnabled = false
    overScrollMode = android.view.View.OVER_SCROLL_NEVER
}
