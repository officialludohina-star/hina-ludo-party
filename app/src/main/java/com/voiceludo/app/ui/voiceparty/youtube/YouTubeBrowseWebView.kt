package com.voiceludo.app.ui.voiceparty.youtube

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.voiceludo.app.net.YouTubeLink

// ============================================================================
// Room ke andar YouTube browse (m.youtube.com) — search, channel, sab kuch yahin chalega.
//  - Video tap hone par wo browse mein NAHI chalta. onPick(videoId) hota hai, aur
//    video sync player mein load hota hai (control walon ke liye).
//  - Browse ki search / history room mein kisi ko nahi jaati; sirf chuna hua video ID.
//  - Sirf YouTube hosts khulte hain. Bahar ke links block.
//  - mediaPlaybackRequiresUserGesture = true: browse mein kuch apne aap nahi chalega.
// ============================================================================

private const val BROWSE_HOME = "https://m.youtube.com/"
private val ALLOWED_HOSTS = setOf(
    "m.youtube.com", "www.youtube.com", "youtube.com", "consent.youtube.com"
)

// Video link par click ko capture karke navigation rokta hai (YouTube ka SPA navigation bhi).
private const val PICK_JS = """
(function () {
  if (window.__vpPick) return;
  window.__vpPick = true;
  document.addEventListener('click', function (e) {
    var a = e.target && e.target.closest ? e.target.closest('a[href]') : null;
    if (!a) return;
    if (/[?&]v=|\/shorts\/|youtu\.be\//.test(a.href)) {
      e.preventDefault();
      e.stopPropagation();
      Android.onPick(a.href);
    }
  }, true);
  // Fallback: agar YouTube bina link click ke /watch par pahunch jaye to wahin se wapas
  var last = location.href;
  setInterval(function () {
    if (location.href !== last) {
      last = location.href;
      if (/^\/(watch|shorts\/)/.test(location.pathname)) {
        Android.onPick(location.href);
        history.back();
      }
    }
  }, 400);
})();
"""

private class BrowseBridge(private val cb: (String) -> Unit) {
    @JavascriptInterface
    fun onPick(url: String) {
        cb(url)
    }
}

@SuppressLint("SetJavaScriptEnabled")
internal fun createYouTubeBrowseWebView(context: Context, onPick: (String) -> Unit): WebView {
    val main = Handler(Looper.getMainLooper())
    // Video ID nikal kar main thread par onPick
    fun pick(url: String) {
        val id = YouTubeLink.extractVideoId(url) ?: return
        main.post { onPick(id) }
    }

    return WebView(context).apply {
        setBackgroundColor(Color.BLACK)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.setSupportMultipleWindows(false)
        settings.javaScriptCanOpenWindowsAutomatically = false
        // WebView ka default user-agent ("; wv") dekh kar YouTube ajeeb / adhoori mobile site deta hai.
        // Asli Chrome Mobile jaisa user-agent lagane se wahi official YouTube (search, thumbnails, channels) aata hai.
        settings.userAgentString = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0.0.0 Mobile Safari/537.36"
        settings.setSupportZoom(false)
        settings.builtInZoomControls = false
        webChromeClient = WebChromeClient()
        webViewClient = object : com.voiceludo.app.ui.common.SafeWebViewClient() { // renderer gire to app crash na ho
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return true
                if (uri.host.orEmpty() !in ALLOWED_HOSTS) return true   // bahar ka link: band
                val path = uri.path.orEmpty()
                if (path.startsWith("/watch") || path.startsWith("/shorts/")) {
                    pick(uri.toString())                               // video: browse mein nahi, sync player mein
                    return true
                }
                return false
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                view?.evaluateJavascript(PICK_JS, null)
            }
        }
        addJavascriptInterface(BrowseBridge { url -> pick(url) }, "Android")
        loadUrl(BROWSE_HOME)
    }
}
