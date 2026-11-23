package com.voiceludo.app.ui.voiceparty.youtube

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject

// ============================================================================
// YouTube IFrame Player API ek chhoti HTML page ke andar WebView mein chalti hai.
//  - controls=0 : YouTube ka apna UI nahi; play/pause/seek hamare Compose buttons se.
//  - navigation band: koi link, redirect ya naya tab nahi khulega.
//  - JS -> Kotlin: Android.onYtEvent(json)   ev = ready | state | tick | error
//  - Kotlin -> JS: ytLoad(id,pos,auto) / ytApply(pos,play) / ytStop() / ytGetTime()
// ============================================================================

// YouTube ab embedded player par app ki pehchaan (API client identity) maangta hai: mobile app ke liye Referer/origin
// "https://<app ka package name>" hona chahiye, warna player kaala rehta hai (error 152/153). Isliye base URL
// app ka package id hai (com.voiceludo.app). Pehle https://www.youtube.com tha, us par 152 aa raha tha.
internal const val YT_BASE_URL = "https://com.voiceludo.app"

private const val YT_PAGE_HTML = """
<!DOCTYPE html>
<html><head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1">
<style>
  html, body { margin:0; padding:0; background:#000; width:100%; height:100%; overflow:hidden; }
  #player { position:absolute; top:0; left:0; width:100%; height:100%; }
</style>
</head>
<body>
<div id="player"></div>
<script src="https://www.youtube.com/iframe_api"></script>
<script>
  var player = null, ready = false, queue = [];

  function send(o) { try { Android.onYtEvent(JSON.stringify(o)); } catch (e) {} }

  function onYouTubeIframeAPIReady() {
    player = new YT.Player('player', {
      width: '100%', height: '100%',
      playerVars: { controls: 0, disablekb: 1, fs: 0, rel: 0, modestbranding: 1,
                    iv_load_policy: 3, playsinline: 1, origin: location.origin },
      events: {
        onReady: function () { ready = true; send({ ev: 'ready' }); flush(); },
        onStateChange: function (e) {
          send({ ev: 'state', state: e.data, time: player.getCurrentTime(), duration: player.getDuration() });
        },
        onError: function (e) { send({ ev: 'error', code: e.data }); }
      }
    });
    setInterval(function () {
      if (ready) send({ ev: 'tick', t: player.getCurrentTime(), d: player.getDuration() });
    }, 1000);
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
</body></html>
"""

private class YtBridge(private val onMsg: (JSONObject) -> Unit) {
    // Yeh callback WebView ke background thread par aata hai; caller main thread par post karta hai.
    @JavascriptInterface
    fun onYtEvent(json: String) {
        runCatching { onMsg(JSONObject(json)) }
    }
}

@SuppressLint("SetJavaScriptEnabled")
internal fun createYouTubeWebView(
    context: Context,
    onMsg: (JSONObject) -> Unit,
    onPageReady: () -> Unit = {}
): WebView =
    WebView(context).apply {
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
        webChromeClient = WebChromeClient()
        webViewClient = object : WebViewClient() {
            // Sirf TOP-level navigation band (user is WebView se kahin aur nahi ja sakta).
            // Iframe ke andar ke redirects band karne se player kaala reh jata tha, isliye wo allow.
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean =
                request?.isForMainFrame != false

            // Page ke JS functions (ytLoad / ytApply ...) ab define ho chuke hain.
            // Isse pehle aayi commands controller queue karta hai (remote user ke liye zaroori).
            override fun onPageFinished(view: WebView?, url: String?) {
                onPageReady()
            }
        }
        addJavascriptInterface(YtBridge(onMsg), "Android")
        loadDataWithBaseURL(YT_BASE_URL, YT_PAGE_HTML, "text/html", "utf-8", null)
    }
