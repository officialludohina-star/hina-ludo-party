package com.voiceludo.app.ui.voiceparty.youtube

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.os.Build
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import org.json.JSONObject

// ============================================================================
// YouTube IFrame Player API ek chhoti HTML page ke andar WebView mein chalti hai.
//  - controls=0 : YouTube ka apna UI nahi; play/pause/seek hamare Compose buttons se (sirf owner/admin).
//  - navigation band: koi link, redirect ya naya tab nahi khulega.
//  - JS -> Kotlin: Android.onYtEvent(json)   ev = api | ready | state | tick | error | blocked | jserror | apifail
//  - Kotlin -> JS: ytInit() / ytLoad(id,pos,auto) / ytApply(pos,play) / ytStop() / ytResize() / ytGetTime()
//
// KAALI SCREEN ka ilaaj:
//  1) Player (YT.Player) ab TABHI banta hai jab WebView ki asli size mil jaye (ytInit(), onSizeChanged se).
//     Pehle yeh page load hote hi ban jata tha, jab WebView 1dp / 0 size ka hota tha -> YouTube ka player
//     (kam az kam 200x200 chahiye) kaala reh jata tha. Size badalne par ytResize() player ko dobara layout karata hai.
//  2) Har stage ki khabar Kotlin ko jati hai (api/ready/error/network/renderer crash) aur screen par saaf likha aata hai;
//     controller 12 sec mein player ready na ho to page ek baar khud reload karta hai.
//  3) Debug build mein chrome://inspect se WebView dekh sakte hain; Logcat tag "YTWeb".
// ============================================================================

private const val TAG = "YTWeb"

// Player ke liye kam az kam itne pixel (width aur height dono)
internal const val YT_MIN_PLAYER_PX = 200

// YouTube embedded player app ki pehchaan (Referer/origin) maangta hai: mobile app ke liye "https://<package name>".
internal fun ytBaseUrl(context: Context): String = "https://" + context.packageName

private const val YT_PAGE_HTML = """
<!DOCTYPE html>
<html><head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1">
<meta name="referrer" content="strict-origin-when-cross-origin">
<style>
  html, body { margin:0; padding:0; background:#000; width:100%; height:100%; overflow:hidden; }
  #player { position:absolute; top:0; left:0; width:100%; height:100%; }
</style>
<script>
  function send(o) { try { Android.onYtEvent(JSON.stringify(o)); } catch (e) {} }
  window.onerror = function (m, s, l) { send({ ev: 'jserror', msg: String(m) + ' @' + l }); };

  var player = null, ready = false, apiReady = false, wantInit = false, queue = [];

  // Player sirf tab banta hai jab (a) YouTube API aa chuki ho AUR (b) Kotlin ne ytInit() bola ho (WebView ki size theek hone par)
  function tryCreate() {
    if (player || !apiReady || !wantInit) return;
    player = new YT.Player('player', {
      width: '100%', height: '100%',
      playerVars: { controls: 0, disablekb: 1, fs: 0, rel: 0, modestbranding: 1, iv_load_policy: 3,
                    playsinline: 1, enablejsapi: 1, origin: location.origin },
      events: {
        onReady: function () { ready = true; send({ ev: 'ready' }); flush(); },
        onStateChange: function (e) {
          send({ ev: 'state', state: e.data, time: player.getCurrentTime(), duration: player.getDuration() });
        },
        onError: function (e) { send({ ev: 'error', code: e.data }); },
        onAutoplayBlocked: function () { send({ ev: 'blocked' }); }
      }
    });
    setInterval(function () {
      if (ready) send({ ev: 'tick', t: player.getCurrentTime(), d: player.getDuration() });
    }, 1000);
  }

  function onYouTubeIframeAPIReady() { apiReady = true; send({ ev: 'api' }); tryCreate(); }
  function ytInit() { wantInit = true; tryCreate(); }
  function ytResize() {
    try { if (player && player.setSize) player.setSize(window.innerWidth, window.innerHeight); } catch (e) {}
  }

  // Player ready hone se pehle aayi commands queue mein rehti hain, phir kramwar chalti hain
  function run(c) {
    if (c.t === 'load') {
      if (c.auto) player.loadVideoById({ videoId: c.id, startSeconds: c.pos });
      else        player.cueVideoById({ videoId: c.id, startSeconds: c.pos });
    } else if (c.t === 'apply') {
      if (c.pos >= 0) player.seekTo(c.pos, true);
      if (c.play) player.playVideo(); else player.pauseVideo();
    } else if (c.t === 'stop') {
      player.stopVideo();
    }
  }
  function flush() { while (ready && queue.length) run(queue.shift()); }
  function cmd(c) { queue.push(c); flush(); }

  function ytLoad(id, pos, auto) { cmd({ t: 'load', id: id, pos: pos, auto: !!auto }); }
  function ytApply(pos, play)    { cmd({ t: 'apply', pos: pos, play: !!play }); }
  function ytStop()              { cmd({ t: 'stop' }); }
  function ytGetTime()           { return ready ? player.getCurrentTime() : 0; }
</script>
</head>
<body>
<div id="player"></div>
<script src="https://www.youtube.com/iframe_api" onerror="send({ev:'apifail'})"></script>
</body></html>
"""

private class YtBridge(private val onMsg: (JSONObject) -> Unit) {
    // Yeh callback WebView ke background thread par aata hai; caller main thread par post karta hai.
    @JavascriptInterface
    fun onYtEvent(json: String) {
        runCatching { onMsg(JSONObject(json)) }
    }
}

// WebView ki asli size milte hi (onSizeChanged) controller ko batata hai — player isi ke baad banta hai.
private class YtWebView(context: Context, private val onSized: (Int, Int) -> Unit) : WebView(context) {
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        onSized(w, h)
    }
}

internal fun loadYouTubePage(wv: WebView) {
    wv.loadDataWithBaseURL(ytBaseUrl(wv.context), YT_PAGE_HTML, "text/html", "utf-8", null)
}

private fun isYouTubeCritical(url: String): Boolean =
    url.contains("iframe_api") || url.contains("/embed/") || url.contains("www-widgetapi")

/**
 * @param onMsg      JS se aaya event (ev=api/ready/state/tick/error/blocked/jserror/apifail)
 * @param onPageReady page ke JS functions define ho chuke hain
 * @param onSized    WebView ki size (pixels) badli
 * @param onDiag     (message, fatal) — network / HTTP / renderer ki khabar; fatal=true to screen par dikhane layak
 */
@SuppressLint("SetJavaScriptEnabled")
internal fun createYouTubeWebView(
    context: Context,
    onMsg: (JSONObject) -> Unit,
    onPageReady: () -> Unit = {},
    onSized: (Int, Int) -> Unit = { _, _ -> },
    onDiag: (String, Boolean) -> Unit = { _, _ -> }
): WebView {
    if ((context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
        WebView.setWebContentsDebuggingEnabled(true)   // chrome://inspect
    }
    return YtWebView(context, onSized).apply {
        setBackgroundColor(Color.BLACK)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false   // room mein remote play ko autoplay allow
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.setSupportMultipleWindows(false)
        settings.javaScriptCanOpenWindowsAutomatically = false
        // YouTube iframe (consent / cookies) ke liye third-party cookies allow
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

        webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage?): Boolean {
                if (m != null) Log.d(TAG, "console: ${m.message()} (${m.sourceId()}:${m.lineNumber()})")
                return true
            }
        }
        webViewClient = object : WebViewClient() {
            // Sirf TOP-level navigation band (user is WebView se kahin aur nahi ja sakta).
            // Iframe ke andar ke redirects band karne se player kaala reh jata tha, isliye wo allow.
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean =
                request?.isForMainFrame != false

            // Page ke JS functions (ytInit / ytLoad / ytApply ...) ab define ho chuke hain.
            override fun onPageFinished(view: WebView?, url: String?) {
                onPageReady()
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                val url = request?.url?.toString().orEmpty()
                val fatal = request?.isForMainFrame == true || isYouTubeCritical(url)
                val why = error?.description?.toString().orEmpty()
                Log.w(TAG, "load error: $url -> $why")
                if (fatal) onDiag("Cannot reach YouTube ($why). Check your internet connection.", true)
            }

            override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
                val url = request?.url?.toString().orEmpty()
                val code = errorResponse?.statusCode ?: 0
                Log.w(TAG, "http $code: $url")
                if (request?.isForMainFrame == true || url.contains("/embed/")) {
                    onDiag("YouTube returned HTTP $code for the player.", true)
                }
            }

            // WebView ka renderer process mar jaye to app crash na ho; video band ho jati hai.
            @RequiresApi(Build.VERSION_CODES.O)
            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                Log.e(TAG, "renderer gone (crashed=${detail?.didCrash()})")
                onDiag("The video engine stopped. Leave the room and enter again.", true)
                return true
            }
        }
        addJavascriptInterface(YtBridge(onMsg), "Android")
        loadYouTubePage(this)
    }
}
