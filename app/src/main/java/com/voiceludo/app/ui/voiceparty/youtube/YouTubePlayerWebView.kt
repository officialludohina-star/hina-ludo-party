package com.voiceludo.app.ui.voiceparty.youtube

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.view.View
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
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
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
//
// "frame=344x0" (awaz aati hai, tasveer kaali) ka ilaaj:
//  0) iframe/html/body ki size ab percent (100%) par nahi chhodi: Kotlin WebView ki asli pixel size ytInit(w,h) / ytResize(w,h)
//     mein bhejta hai aur JS (applySize) iframe + html + body ko explicit px deta hai. Pehle viewport-height 0 resolve hone par
//     iframe 0 height ka reh jata tha (body overflow:hidden se video clip) -> debug line mein frame=<w>x0.
//
// "AWAZ AATI HAI PAR VIDEO KAALI" ka ilaaj (player chal raha hai, sirf tasveer nahi banti):
//  4) Kai phones par VP9/AV1 ka hardware decoder kharab hota hai: YouTube wahi codec chunta hai, awaz theek chalti hai
//     (audio alag codec) par video frame kabhi nahi banta. YouTube ka player cross-origin iframe mein hai, isliye
//     page ki JS wahan nahi pahunchti. Is liye WebViewCompat.addDocumentStartJavaScript se youtube.com ke har frame mein
//     (document shuru hone se pehle) VP9/AV1 ko "supported nahi" bata dete hain -> YouTube H.264 (avc1) bhejta hai,
//     jo har phone par chalta hai. (Sirf is chhote player par asar; 4K/60fps VP9 ki zaroorat nahi.)
//  5) Page mein iframe ka size CSS se 100% rehta hai; resize par / video chalte hi agar iframe chhota (<100px) mile to
//     wapis 100% kar dete hain. Video shuru hote hi WebView ko ek dafa dobara layout + invalidate (repaint) bhi karate hain.
// ============================================================================

private const val TAG = "YTWeb"

// Player ke liye kam az kam itne pixel (width aur height dono)
internal const val YT_MIN_PLAYER_PX = 200

// YouTube embedded player app ki pehchaan (Referer/origin) maangta hai: mobile app ke liye "https://<package name>".
internal fun ytBaseUrl(context: Context): String = "https://" + context.packageName

// youtube.com ke har frame mein, document shuru hone se pehle chalti hai. VP9/VP8/AV1 ko "supported nahi" batati hai.
private const val H264_ONLY_JS = """
(function () {
  try {
    // BACKGROUND PLAYBACK: app background / screen off / room Keep par page "hidden" na lage, taake YouTube khud pause na kare
    try {
      Object.defineProperty(document, 'hidden', { get: function () { return false; }, configurable: true });
      Object.defineProperty(document, 'visibilityState', { get: function () { return 'visible'; }, configurable: true });
      document.addEventListener('visibilitychange', function (e) { e.stopImmediatePropagation(); }, true);
    } catch (e0) {}
    var bad = /vp0?9|vp0?8|av01|av1/i;
    var ms = window.MediaSource || window.WebKitMediaSource;
    if (ms && ms.isTypeSupported) {
      var orig = ms.isTypeSupported.bind(ms);
      ms.isTypeSupported = function (t) { return bad.test(String(t)) ? false : orig(t); };
    }
    var proto = window.HTMLMediaElement && HTMLMediaElement.prototype;
    if (proto && proto.canPlayType) {
      var oc = proto.canPlayType;
      proto.canPlayType = function (t) { return bad.test(String(t)) ? '' : oc.call(this, t); };
    }
  } catch (e) {}
  // AUDIO LANGUAGE (dubbed audio, jaise Turkish drama ki Hindi awaz): IFrame API audio tracks nahi deti, is liye
  // YouTube ke frame ke andar (yahi script wahan chalti hai) asal player (#movie_player) se list / badlav, aur
  // hamare page ko postMessage se jawab. Sirf apne parent page (hamari app) ki baat sunte hain.
  try {
    var vlInfo = function (t) {
      var nm = '', id = '';
      try {
        if (t && typeof t.getLanguageInfo === 'function') {
          var li = t.getLanguageInfo();
          if (li) { nm = (li.getName && li.getName()) || li.name || ''; id = (li.getId && li.getId()) || li.id || ''; }
        }
      } catch (e1) {}
      if (!nm && t && typeof t === 'object') {
        for (var k in t) {
          var v = null;
          try { v = t[k]; } catch (e2) {}
          if (v && typeof v === 'object' && typeof v.name === 'string' && v.name) { nm = v.name; if (!id && v.id) id = String(v.id); break; }
        }
      }
      if (!nm && t && typeof t.name === 'string') nm = t.name;
      if (!id && t && t.id) id = String(t.id);
      return { name: String(nm || ''), id: String(id || '') };
    };
    var vlPlayer = function () { return document.getElementById('movie_player') || document.querySelector('.html5-video-player'); };
    var vlList = function () {
      var out = { __vlAudioList: true, ok: false, audio: [], cur: -1 };
      var p = vlPlayer();
      if (!p || typeof p.getAvailableAudioTracks !== 'function') return out;
      out.ok = true;
      var ts = [];
      try { ts = p.getAvailableAudioTracks() || []; } catch (e3) {}
      var ci = null;
      try { if (typeof p.getAudioTrack === 'function') { var c = p.getAudioTrack(); if (c) ci = vlInfo(c); } } catch (e4) {}
      for (var i = 0; i < ts.length; i++) {
        var inf = vlInfo(ts[i]);
        out.audio.push({ idx: i, name: inf.name || ('Audio ' + (i + 1)), id: inf.id });
        if (ci && ((ci.id && ci.id === inf.id) || (!ci.id && ci.name && ci.name === inf.name))) out.cur = i;
      }
      return out;
    };
    window.addEventListener('message', function (e) {
      var d = e.data;
      if (!d || typeof d !== 'object' || !d.__vlAudio || e.source !== window.parent || window.parent === window) return;
      var reply = function () { try { window.parent.postMessage(vlList(), '*'); } catch (e5) {} };
      if (d.__vlAudio === 'set') {
        try {
          var p = vlPlayer();
          var ts = (p && p.getAvailableAudioTracks) ? (p.getAvailableAudioTracks() || []) : [];
          var t = ts[d.idx];
          if (t && typeof p.setAudioTrack === 'function') p.setAudioTrack(t);
        } catch (e6) {}
        setTimeout(reply, 700);
      } else {
        reply();
      }
    });
  } catch (e7) {}
})();
"""
private val H264_ORIGINS = setOf("https://www.youtube.com", "https://www.youtube-nocookie.com")

private fun installH264Preference(wv: WebView) {
    try {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(wv, H264_ONLY_JS, H264_ORIGINS)
        } else {
            Log.w(TAG, "WebView is purana hai: H.264 preference nahi lag saki (Android System WebView update karein)")
        }
    } catch (e: Exception) {
        Log.w(TAG, "H.264 preference error: ${e.message}")
    }
}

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
  var boxW = 0, boxH = 0;   // WebView ki asli size, CSS px mein (Kotlin se aati hai)

  function setBox(w, h) {
    var d = window.devicePixelRatio || 1;
    if (w > 0 && h > 0) { boxW = Math.round(w / d); boxH = Math.round(h / d); }
  }
  // iframe + html + body ko explicit px: percent/viewport par bharosa nahi (viewport height 0 aa sakti hai)
  function applySize() {
    if (boxW <= 0 || boxH <= 0) return;
    var px = 'width:' + boxW + 'px;height:' + boxH + 'px;';
    document.documentElement.style.cssText = 'margin:0;padding:0;overflow:hidden;background:#000;' + px;
    document.body.style.cssText = 'margin:0;padding:0;overflow:hidden;background:#000;position:relative;' + px;
    var el = null;
    try { el = player && player.getIframe(); } catch (e) {}
    if (!el) el = document.getElementById('player');
    if (el) {
      el.setAttribute('width', boxW); el.setAttribute('height', boxH);
      el.style.cssText = 'position:absolute;top:0;left:0;border:0;' + px;
    }
  }

  // Player sirf tab banta hai jab (a) YouTube API aa chuki ho AUR (b) Kotlin ne ytInit() bola ho (WebView ki size theek hone par)
  function tryCreate() {
    if (player || !apiReady || !wantInit) return;
    player = new YT.Player('player', {
      width: boxW > 0 ? boxW : '100%', height: boxH > 0 ? boxH : '100%',
      playerVars: { controls: 0, disablekb: 1, fs: 0, rel: 0, modestbranding: 1, iv_load_policy: 3,
                    playsinline: 1, enablejsapi: 1, origin: location.origin },
      events: {
        onReady: function () { ready = true; send({ ev: 'ready' }); flush(); },
        onStateChange: function (e) {
          if (e.data === 1) healIframe();
          var r = iframeRect();
          send({ ev: 'state', state: e.data, time: player.getCurrentTime(), duration: player.getDuration(),
                 w: r.w, h: r.h, q: quality(), vw: window.innerWidth, vh: window.innerHeight });
        },
        onError: function (e) { send({ ev: 'error', code: e.data }); },
        onAutoplayBlocked: function () { send({ ev: 'blocked' }); }
      }
    });
    applySize();
    setInterval(function () {
      if (ready) send({ ev: 'tick', t: player.getCurrentTime(), d: player.getDuration() });
    }, 1000);
  }

  function onYouTubeIframeAPIReady() { apiReady = true; send({ ev: 'api' }); tryCreate(); }
  function ytInit(w, h) { setBox(w, h); wantInit = true; applySize(); tryCreate(); }

  // Iframe ka size sirf CSS (#player 100%) se chale. Chhota mile to wapis theek.
  function iframeRect() {
    try { var r = player.getIframe().getBoundingClientRect(); return { w: Math.round(r.width), h: Math.round(r.height) }; }
    catch (e) { return { w: -1, h: -1 }; }
  }
  function healIframe() {
    if (boxW > 0 && boxH > 0) { applySize(); return; }
    try {
      var f = player.getIframe(), r = f.getBoundingClientRect();
      if (r.width < 100 || r.height < 100) {
        f.removeAttribute('width'); f.removeAttribute('height');
        f.style.cssText = 'position:absolute;top:0;left:0;width:100%;height:100%;border:0;';
      }
    } catch (e) {}
  }
  function ytResize(w, h) { setBox(w, h); healIframe(); }
  window.addEventListener('resize', function () { if (player) healIframe(); });
  function quality() { try { return player.getPlaybackQuality(); } catch (e) { return ''; } }

  // Player ready hone se pehle aayi commands queue mein rehti hain, phir kramwar chalti hain
  function run(c) {
    if (c.t === 'load') {
      frameAudio = null; autoTried = false;    // nayi video: purani audio list nahi (pasand ki language yaad rehti hai)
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

  // ---- Subtitles + audio language (sirf is phone ki apni screen; room mein kuch sync nahi hota) ----
  var prefCap = '', audioList = [];
  // YouTube frame ke andar wali script (H264_ONLY_JS) se audio tracks: frameAudio = aakhri jawab, prefAudio = chuni hui language ka naam
  var frameAudio = null, prefAudio = '', lastTracks = null, useFrameAudio = false, autoTried = false;
  function askFrame(kind, idx) {
    try { var f = player && player.getIframe(); if (f && f.contentWindow) f.contentWindow.postMessage({ __vlAudio: kind, idx: idx }, '*'); } catch (e) {}
  }
  window.addEventListener('message', function (e) {
    var d = e.data;
    if (!d || typeof d !== 'object' || !d.__vlAudioList) return;
    frameAudio = d.ok ? d : null;
    // pichli video mein chuni hui language (jaise Hindi) is video mein bhi ho to khud lagao
    if (frameAudio && prefAudio && !autoTried && frameAudio.audio.length > 1) {
      for (var i = 0; i < frameAudio.audio.length; i++) {
        if (frameAudio.audio[i].name === prefAudio && i !== frameAudio.cur) { autoTried = true; askFrame('set', i); return; }
      }
    }
    if (frameAudio && frameAudio.audio.length > 1) {
      useFrameAudio = true;
      var o = lastTracks ? JSON.parse(JSON.stringify(lastTracks)) : { ev: 'tracks', caps: [], cap: '' };
      o.audio = frameAudio.audio; o.audioCur = frameAudio.cur; o.audioApi = true;
      send(o);
    }
  });
  function ytTracks() {
    if (!ready || !player) return;
    var out = { ev: 'tracks', caps: [], cap: '', audio: [], audioCur: -1 };
    try {
      player.loadModule('captions');
      var tl = player.getOption('captions', 'tracklist') || [];
      for (var i = 0; i < tl.length; i++) {
        var t = tl[i];
        if (!t || !t.languageCode) continue;
        out.caps.push({ code: String(t.languageCode), name: String(t.displayName || t.languageName || t.languageCode) });
      }
      var cur = player.getOption('captions', 'track');
      out.cap = (cur && cur.languageCode) ? String(cur.languageCode) : '';
      var has = false;
      for (var j = 0; j < out.caps.length; j++) { if (out.caps[j].code === prefCap) has = true; }
      if (prefCap && has && out.cap !== prefCap) {          // pichli video mein chuni hui language is video mein ho to wahi lagao
        player.setOption('captions', 'track', { languageCode: prefCap });
        out.cap = prefCap;
      } else if (!prefCap && out.cap) {                      // user ne subtitle nahi maange: band rakho
        player.setOption('captions', 'track', {});
        out.cap = '';
      }
    } catch (e) {}
    try {
      // Audio language (dubbed / multi-language audio): YouTube jab video mein ye deta hai tab hi list aati hai.
      // Alag-alag player builds mein function ka naam / shape thora alag hota hai, isliye sab try karte hain.
      var lf = null, fnames = ['getAvailableAudioTracks', 'getAudioTracks'];
      for (var f = 0; f < fnames.length && !lf; f++) { if (typeof player[fnames[f]] === 'function') lf = fnames[f]; }
      if (lf) {
        var raw = player[lf]() || [];
        audioList = (raw && raw.length !== undefined) ? raw : [];
        var ac = null;
        try { if (typeof player.getAudioTrack === 'function') ac = player.getAudioTrack(); } catch (e2) {}
        var acId = ac && (ac.id !== undefined ? ac.id : ac);
        for (var k = 0; k < audioList.length; k++) {
          var a = audioList[k];
          var aid = (a && typeof a === 'object') ? a.id : a;
          out.audio.push({ idx: k, name: audioName(a, k) });
          if (acId !== null && acId !== undefined && aid !== undefined && String(aid) === String(acId)) out.audioCur = k;
        }
        out.audioApi = true;
      }
    } catch (e) {}
    // IFrame API se 2+ languages nahi mileen to YouTube frame ke andar se (asal player) — jawab message listener mein aata hai
    if (out.audio.length < 2) {
      useFrameAudio = false;
      if (frameAudio && frameAudio.audio.length > 1) {
        out.audio = frameAudio.audio; out.audioCur = frameAudio.cur; out.audioApi = true; useFrameAudio = true;
      }
      askFrame('list');
    }
    lastTracks = { ev: 'tracks', caps: out.caps, cap: out.cap };
    send(out);
  }
  // Audio track ka naam: pehle jo naam mile, warna id (jaise "hi.4") se language ka naam banao
  function audioName(a, k) {
    var nm = '';
    if (a && typeof a === 'object') {
      nm = a.displayName || a.languageName || a.label || a.title || a.name || '';
      if (!nm) {
        var id = String(a.id || '');
        var code = (a.languageCode || id.split(/[.\-_]/)[0] || '').toLowerCase();
        try { if (code && typeof Intl !== 'undefined' && Intl.DisplayNames) nm = new Intl.DisplayNames(['en'], { type: 'language' }).of(code) || ''; } catch (e) {}
        if (!nm) nm = id;
      }
    } else if (a) { nm = String(a); }
    return nm || ('Audio ' + (k + 1));
  }
  function ytSetCaption(code) {
    if (!ready || !player) return;
    prefCap = code || '';
    try {
      player.loadModule('captions');
      if (prefCap) player.setOption('captions', 'track', { languageCode: prefCap });
      else player.setOption('captions', 'track', {});
    } catch (e) {}
  }
  function ytSetAudio(i) {
    if (useFrameAudio && frameAudio) {
      var a = frameAudio.audio[i];
      if (a) { prefAudio = a.name; askFrame('set', i); }
      return;
    }
    try {
      var t = audioList[i];
      if (t === undefined || !player) return;
      if (typeof player.setAudioTrack === 'function') player.setAudioTrack(t);
    } catch (e) {}
  }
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

    // BACKGROUND PLAYBACK: app home / app-switch / screen off par window GONE/INVISIBLE hoti hai aur WebView video+awaz rok deta hai.
    // Yahan wo signal WebView tak jane hi nahi dete -> YouTube room mein chalta rehta hai (VoiceService foreground service process zinda rakhti hai).
    override fun onWindowVisibilityChanged(visibility: Int) {
        if (visibility == View.GONE || visibility == View.INVISIBLE) return
        super.onWindowVisibilityChanged(visibility)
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
            // Kuch WebView versions video poster na milne par video ka surface nahi banate
            override fun getDefaultVideoPoster(): Bitmap? = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)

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
        installH264Preference(this)      // page load se PEHLE
        loadYouTubePage(this)
    }
}
