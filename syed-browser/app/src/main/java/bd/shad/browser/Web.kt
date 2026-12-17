package bd.shad.browser

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Message
import android.util.Log
import android.view.View
import android.webkit.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject
import java.io.ByteArrayInputStream

object Web {
    private var mobileUa: String = ""

    @SuppressLint("SetJavaScriptEnabled")
    fun create(tab: Tab): WebView {
        val wv = SyedWebView(Browser.wrapper, tab)
        if (tab.incognito) Incognito.apply(wv)
        val s = wv.settings
        if (mobileUa.isEmpty()) mobileUa = s.userAgentString.replace("; wv)", ")").replace(" Version/4.0", "")
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.loadWithOverviewMode = true
        s.useWideViewPort = true
        s.builtInZoomControls = true
        s.displayZoomControls = false
        s.setSupportZoom(true)
        s.setSupportMultipleWindows(true)
        s.javaScriptCanOpenWindowsAutomatically = true
        s.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        s.allowFileAccess = false
        s.allowContentAccess = false
        s.mediaPlaybackRequiresUserGesture = true
        s.setGeolocationEnabled(true)
        if (tab.incognito && !Incognito.separate) { s.cacheMode = WebSettings.LOAD_NO_CACHE; s.domStorageEnabled = false }
        applyUserAgent(wv, tab.desktop)
        applySettings(wv)
        Incognito.cookies(tab.incognito).apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(wv, Browser.prefs.thirdParty)
        }
        // Keep the page process important even when the screen is off, so background play isn't cut off.
        wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        wv.isScrollbarFadingEnabled = true
        wv.overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        wv.addJavascriptInterface(Bridge(tab), "SyedBridge")
        wv.webViewClient = Client(tab)
        wv.webChromeClient = Chrome(tab)
        wv.setDownloadListener { url, ua, cd, mime, len -> Downloads.ask(tab, url, ua ?: mobileUa, cd, mime, len) }
        wv.setFindListener { active, count, done -> if (done) { Browser.findIndex = active; Browser.findCount = count } }
        wv.setOnLongClickListener { longPress(tab, wv) }
        wv.setOnTouchListener { _, e -> if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN && Browser.current !== tab) Browser.focus(tab); false }
        return wv
    }

    fun applyUserAgent(wv: WebView, desktop: Boolean) {
        val s = wv.settings
        if (desktop) {
            val chrome = Regex("Chrome/[\\d.]+").find(mobileUa)?.value ?: "Chrome/131.0.0.0"
            s.userAgentString = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) $chrome Safari/537.36"
        } else s.userAgentString = mobileUa
        s.loadWithOverviewMode = true
        s.useWideViewPort = true
    }

    fun applySettings(wv: WebView) {
        val s = wv.settings
        s.textZoom = Browser.prefs.textZoom
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            try { WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, Browser.prefs.darkPages) } catch (_: Throwable) {}
        }
    }

    private fun longPress(tab: Tab, wv: WebView): Boolean {
        val r = wv.hitTestResult
        return when (r.type) {
            WebView.HitTestResult.SRC_ANCHOR_TYPE -> { Browser.linkMenu = LinkMenu(tab, r.extra, null); true }
            WebView.HitTestResult.IMAGE_TYPE -> { Browser.linkMenu = LinkMenu(tab, null, r.extra); true }
            WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                val img = r.extra
                val msg = Browser.handler.obtainMessage()
                wv.requestFocusNodeHref(msg)
                val link = msg.data.getString("url")
                Browser.linkMenu = LinkMenu(tab, link?.takeIf { it.isNotEmpty() }, img)
                true
            }
            else -> false
        }
    }

    fun inject(tab: Tab, wv: WebView) {
        wv.evaluateJavascript(Scripts.PAGE, null)
    }

    /** Opens tel:, mailto:, intent: and app links in the right app. */
    fun openExternal(tab: Tab, url: String) {
        val a = Browser.activity ?: return
        try {
            val intent = if (url.startsWith("intent:")) Intent.parseUri(url, Intent.URI_INTENT_SCHEME).apply {
                addCategory(Intent.CATEGORY_BROWSABLE); component = null; selector = null
            } else Intent(Intent.ACTION_VIEW, Uri.parse(url))
            try {
                a.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                val fallback = intent.getStringExtra("browser_fallback_url")
                if (!fallback.isNullOrEmpty() && (fallback.startsWith("http://") || fallback.startsWith("https://"))) {
                    tab.webView?.loadUrl(fallback)
                } else Browser.toast("No app on this phone can open this link")
            }
        } catch (e: Exception) {
            Browser.toast("This link can't be opened")
        }
    }
}

private val EMPTY_TYPES = "text/plain"
private fun emptyResponse() = WebResourceResponse(EMPTY_TYPES, "utf-8", ByteArrayInputStream(ByteArray(0)))

class Client(private val tab: Tab) : WebViewClient() {
    @Volatile private var seen = 0

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val url = request.url.toString()
        val scheme = request.url.scheme?.lowercase() ?: return false
        if (scheme in setOf("http", "https", "about", "data", "blob", "javascript", "view-source")) return false
        if (request.hasGesture()) Web.openExternal(tab, url) else Browser.appAsk = AppAsk(url)
        return true
    }

    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
        val u = url ?: ""
        tab.url = u
        tab.pageHost = Browser.host(u)
        tab.home = false
        tab.loading = true
        if (tab.progress >= 100) tab.progress = 5
        tab.blocked = 0
        tab.media.clear()
        Playback.pageChanged(tab)
        tab.fillOffer = false
        tab.fillDismissed = false
        tab.favicon = favicon?.asImageBitmap()
        if (Browser.current === tab) Browser.finding = false
        tab.canBack = view.canGoBack(); tab.canForward = view.canGoForward()
    }

    override fun onPageCommitVisible(view: WebView, url: String?) { Web.inject(tab, view) }

    override fun onPageFinished(view: WebView, url: String?) {
        tab.loading = false
        tab.progress = 100
        tab.canBack = view.canGoBack(); tab.canForward = view.canGoForward()
        view.title?.let { if (it.isNotBlank()) tab.title = it }
        Web.inject(tab, view)
        val u = url ?: return
        if (!tab.incognito && (u.startsWith("http://") || u.startsWith("https://"))) {
            Browser.db.addVisit(u, view.title ?: "")
            Browser.dataVersion++
        }
        Browser.save()
    }

    override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
        if (url != null && !url.startsWith("data:")) { tab.url = url; tab.pageHost = Browser.host(url) }
        tab.canBack = view.canGoBack(); tab.canForward = view.canGoForward()
    }

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        val uri = request.url
        val host = uri.host ?: return null
        if (request.isForMainFrame) return null
        if (seen++ % 40 == 0) Log.i("SyedBrowser", "sub request $seen: $host page=${tab.pageHost} ready=${AdBlock.ready}")
        if (Browser.prefs.adblock && AdBlock.blocks(host, tab.pageHost)) {
            tab.countBlocked()
            return emptyResponse()
        }
        Media.check(tab, uri)
        return null
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        Log.w("SyedBrowser", "page process gone crash=${detail.didCrash()}")
        Browser.handler.post { Browser.rebuild(tab) }
        return true
    }
}

class Chrome(private val tab: Tab) : WebChromeClient() {
    override fun onProgressChanged(view: WebView, newProgress: Int) {
        tab.progress = newProgress
        if (newProgress >= 100) tab.loading = false
    }

    override fun onReceivedTitle(view: WebView, title: String?) {
        if (title.isNullOrBlank()) return
        tab.title = title
        val u = view.url
        if (!tab.incognito && u != null) Browser.db.setTitle(u, title)
    }

    override fun onReceivedIcon(view: WebView, icon: Bitmap?) { tab.favicon = icon?.asImageBitmap() }

    override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
        if (Browser.prefs.popups && !isUserGesture) {
            tab.countBlocked()
            Browser.toast("Pop-up blocked")
            return false
        }
        val t = Browser.newTab(null, tab.incognito, select = true, parent = tab)
        t.home = false
        val wv = Browser.ensureWebView(t)
        (resultMsg.obj as WebView.WebViewTransport).webView = wv
        resultMsg.sendToTarget()
        Browser.bumpView()
        return true
    }

    override fun onCloseWindow(window: WebView) {
        Browser.tabs.firstOrNull { it.webView === window }?.let { Browser.close(it) }
    }

    override fun onShowFileChooser(view: WebView, cb: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
        val a = Browser.activity ?: return false
        return a.pickFiles(cb, params)
    }

    override fun onPermissionRequest(request: PermissionRequest) { Browser.askPermission(tab, request) }
    override fun onPermissionRequestCanceled(request: PermissionRequest) { Browser.permAsk = null }
    override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback) {
        if (tab.incognito) { callback.invoke(origin, false, false); return }
        Browser.askLocation(origin, callback)
    }
    override fun onGeolocationPermissionsHidePrompt() { Browser.permAsk = null }

    override fun onShowCustomView(view: View, callback: CustomViewCallback) { Browser.enterFullscreen(view, callback) }
    override fun onHideCustomView() { Browser.exitFullscreen() }

    override fun onJsAlert(view: WebView, url: String?, message: String?, result: JsResult): Boolean {
        Browser.askJs(0, url, message, null, result); return true
    }
    override fun onJsConfirm(view: WebView, url: String?, message: String?, result: JsResult): Boolean {
        Browser.askJs(1, url, message, null, result); return true
    }
    override fun onJsPrompt(view: WebView, url: String?, message: String?, defaultValue: String?, result: JsPromptResult): Boolean {
        Browser.askJs(2, url, message, defaultValue, result); return true
    }
    override fun onJsBeforeUnload(view: WebView, url: String?, message: String?, result: JsResult): Boolean {
        result.confirm(); return true
    }

    override fun getDefaultVideoPoster(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
}

/** The page script talks to the app through these. Nothing here can reach your files or passwords. */
class Bridge(private val tab: Tab) {
    private fun post(r: () -> Unit) { Browser.handler.post(r) }

    @JavascriptInterface fun adOn(): Boolean = Browser.prefs.adblock && !AdBlock.siteAllowed(tab.pageHost)
    @JavascriptInterface fun login(user: String?, pass: String?) { post { Logins.offerSave(tab, user ?: "", pass ?: "") } }
    @JavascriptInterface fun user(v: String?) {
        val value = v?.trim() ?: return
        if (value.isEmpty() || value.length > 200) return
        post { tab.lastUser = value; tab.lastUserHost = tab.pageHost; tab.lastUserTime = System.currentTimeMillis() }
    }
    @JavascriptInterface fun hasPassword() { post { Logins.pageHasPassword(tab) } }
    @JavascriptInterface fun media(url: String?, height: Double, label: String?) {
        if (url != null) post { Media.add(tab, url, height.toInt(), label ?: "") }
    }
    @JavascriptInterface fun playState(playing: Boolean, video: Boolean, pos: Double, dur: Double, title: String?) {
        post { Playback.state(tab, playing, video, pos, dur, title ?: "") }
    }
    @JavascriptInterface fun bgOn(): Boolean = Browser.prefs.bgPlay
    @JavascriptInterface fun blobStart(id: String, name: String, mime: String, size: Double) { Downloads.blobStart(id, name, mime, size.toLong()) }
    @JavascriptInterface fun blobChunk(id: String, b64: String) { Downloads.blobChunk(id, b64) }
    @JavascriptInterface fun blobEnd(id: String) { Downloads.blobEnd(id) }
    @JavascriptInterface fun blobFail(id: String) { Downloads.blobFail(id) }
}

object Media {
    private val FILES = setOf("mp4", "webm", "m4v", "mov", "mkv", "3gp", "mp3", "m4a", "aac", "ogg", "oga", "opus", "wav", "flac")
    private val STREAMS = setOf("m3u8", "mpd")
    private val QUALITY = Regex("(?<![0-9])(4320|2160|1440|1080|720|540|480|360|240|144)[pP]?(?![0-9])")

    /** YouTube streams are protected, so they are never offered for download. */
    fun protectedHost(host: String): Boolean {
        val h = host.lowercase()
        return h == "youtube.com" || h.endsWith(".youtube.com") || h.endsWith("googlevideo.com") || h.endsWith("ytimg.com") ||
            h.endsWith("youtube-nocookie.com") || h == "youtu.be"
    }

    fun guessHeight(s: String): Int {
        val l = s.lowercase()
        if ("4k" in l || "uhd" in l) return 2160
        return QUALITY.findAll(s).maxOfOrNull { it.groupValues[1].toInt() } ?: 0
    }

    fun check(tab: Tab, uri: Uri) {
        val path = uri.path?.lowercase() ?: return
        val ext = path.substringAfterLast('.', "")
        if (ext in FILES || ext in STREAMS) { val u = uri.toString(); Browser.handler.post { add(tab, u) } }
    }

    fun add(tab: Tab, url: String, height: Int = 0, label: String = "") {
        if (!(url.startsWith("http://") || url.startsWith("https://"))) return
        val uri = Uri.parse(url)
        if (protectedHost(uri.host ?: "") || protectedHost(tab.pageHost)) return
        val h = maxOf(height, guessHeight(label), guessHeight(url))
        val i = tab.media.indexOfFirst { it.url == url }
        if (i >= 0) {
            val old = tab.media[i]
            if (h > old.height || (label.isNotBlank() && old.label.isBlank())) tab.media[i] = old.copy(height = maxOf(h, old.height), label = label.ifBlank { old.label })
            sortMedia(tab)
            return
        }
        if (tab.media.size >= 60) return
        val last = uri.lastPathSegment ?: "media"
        val ext = last.substringAfterLast('.', "").lowercase()
        tab.media.add(MediaItem(url, last.take(80), ext in STREAMS, h, label.take(40)))
        sortMedia(tab)
    }

    private fun sortMedia(tab: Tab) {
        val sorted = tab.media.sortedWith(compareBy<MediaItem> { it.stream }.thenByDescending { it.height })
        if (sorted != tab.media.toList()) { tab.media.clear(); tab.media.addAll(sorted) }
    }
}

object Logins {
    fun offerSave(tab: Tab, user: String, pass: String) {
        if (tab.incognito || !Browser.prefs.savePasswords || pass.isEmpty() || pass.length > 500) return
        val host = tab.pageHost
        if (host.isEmpty() || Browser.db.neverSave(host)) return
        var u = user.trim()
        if (u.isEmpty() && tab.lastUserHost == host && System.currentTimeMillis() - tab.lastUserTime < 10 * 60_000) u = tab.lastUser
        val existing = Browser.db.logins(host).firstOrNull { it.user == u }
        if (existing != null && Vault.decrypt(existing.secret) == pass) return
        Browser.saveAsk = SaveAsk(host, u, pass, existing != null)
    }

    fun save(a: SaveAsk) {
        Browser.db.saveLogin(a.host, a.user, Vault.encrypt(a.pass))
        Browser.toast(if (a.update) "Password updated" else "Password saved")
    }

    fun pageHasPassword(tab: Tab) {
        if (tab.fillDismissed || tab.fillOffer) return
        if (tab.pageHost.isNotEmpty() && Browser.db.hasLogins(tab.pageHost)) tab.fillOffer = true
    }

    fun fill(tab: Tab, login: Login) {
        val a = Browser.activity ?: return
        Vault.unlock(a, "Fill your login on ${login.host}") {
            val p = Vault.decrypt(login.secret)
            if (p == null) { Browser.toast("This password can't be read on this phone"); return@unlock }
            tab.webView?.evaluateJavascript(Scripts.fill(login.user, p), null)
            tab.fillOffer = false
            tab.fillDismissed = true
        }
    }
}

object Scripts {
    /** Runs on every page: tidy ad gaps, notice login forms and media. Runs once per page. */
    val PAGE = """
(function(){
 if (window.__syed) return; window.__syed = 1;
 var B = window.SyedBridge; if (!B) return;
 var yt = /(^|\\.)youtube\\.com${'$'}/.test(location.hostname);
 try {
  if (B.adOn()) {
   var st = document.createElement('style');
   st.textContent = 'ins.adsbygoogle,div[id^="div-gpt-ad"],div[id^="google_ads_iframe"],iframe[src*="doubleclick.net"],iframe[src*="googlesyndication.com"],iframe[id^="google_ads_iframe"],div[data-google-query-id]{display:none!important}'
    + (yt ? 'ytd-ad-slot-renderer,ytm-ad-slot-renderer,ad-slot-renderer,ytm-promoted-sparkles-web-renderer,ytd-promoted-sparkles-web-renderer,ytm-promoted-video-renderer,ytm-companion-ad-renderer,ytd-in-feed-ad-layout-renderer,ytm-in-feed-ad-layout-renderer,ytd-banner-promo-renderer,ytd-statement-banner-renderer,#player-ads,#masthead-ad,.ytp-ad-overlay-container,.ytp-ad-overlay-slot,ytm-paid-content-overlay-renderer,ytd-merch-shelf-renderer{display:none!important}' : '');
   (document.head || document.documentElement).appendChild(st);
   if (yt && window.top === window) {
    setInterval(function(){
     var ad = document.querySelector('.ad-showing,.ad-interrupting');
     if (!ad) return;
     var v = document.querySelector('video');
     if (v) { v.muted = true; if (isFinite(v.duration) && v.duration > 0) v.currentTime = v.duration; }
     var s = document.querySelector('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button,.ytm-skip-ad-button,button.ytp-ad-skip-button-container');
     if (s) s.click();
    }, 400);
    document.addEventListener('playing', function(e){
     var v = e.target; if (v && v.tagName === 'VIDEO' && !document.querySelector('.ad-showing') && v.muted && v.__syedMuted) { v.muted = false; v.__syedMuted = 0; }
    }, true);
   }
  }
 } catch (e) {}
 if (window.top !== window) return;
 try {
  if (B.bgOn()) {
   Object.defineProperty(document, 'hidden', { configurable: true, get: function(){ return false; } });
   Object.defineProperty(document, 'visibilityState', { configurable: true, get: function(){ return 'visible'; } });
  }
 } catch (e) {}
 function grab(scope){
  scope = scope || document;
  var pws = [].slice.call(scope.querySelectorAll('input[type=password]')).filter(function(e){ return e.value; });
  if (!pws.length) {
   var u = scope.querySelector('input[type=email],input[autocomplete=username],input[name*=user i],input[name*=email i],input[id*=user i],input[id*=email i]');
   if (u && u.value) B.user(u.value);
   return;
  }
  var pw = pws[0];
  var ins = [].slice.call(scope.querySelectorAll('input'));
  var idx = ins.indexOf(pw), user = '';
  for (var i = idx - 1; i >= 0; i--) {
   var t = (ins[i].type || 'text').toLowerCase();
   if ((t == 'text' || t == 'email' || t == 'tel') && ins[i].value) { user = ins[i].value; break; }
  }
  if (!user) { var u2 = document.querySelector('input[autocomplete=username],input[type=email]'); if (u2) user = u2.value || ''; }
  B.login(user, pw.value);
 }
 document.addEventListener('submit', function(e){ grab(e.target); }, true);
 document.addEventListener('click', function(e){
  var b = e.target && e.target.closest ? e.target.closest('button,input[type=submit],input[type=button],[role=button]') : null;
  if (!b) return;
  var f = b.form || b.closest('form');
  grab(f || document);
 }, true);
 document.addEventListener('keydown', function(e){
  if (e.key === 'Enter' && e.target && e.target.tagName === 'INPUT') grab(e.target.form || document);
 }, true);
 function abs(u){ try { return new URL(u, location.href).href; } catch (e) { return ''; } }
 function q(s){ var m = /(4320|2160|1440|1080|720|540|480|360|240|144)/.exec(s || ''); return m ? +m[1] : 0; }
 var told = false;
 function look(){
  if (!told && document.querySelector('input[type=password]')) { told = true; B.hasPassword(); }
  [].slice.call(document.querySelectorAll('video,audio')).forEach(function(m){
   var s = m.currentSrc || m.src; if (s && /^https?:/.test(s)) B.media(s, m.videoHeight || 0, '');
   [].slice.call(m.querySelectorAll('source')).forEach(function(so){
    var u = abs(so.getAttribute('src')); if (!/^https?:/.test(u)) return;
    var l = so.getAttribute('label') || so.getAttribute('size') || so.getAttribute('res') || so.getAttribute('data-res') || so.getAttribute('data-quality') || so.getAttribute('title') || '';
    B.media(u, q(l), l);
   });
  });
  var n = 0;
  [].slice.call(document.querySelectorAll('a[href]')).some(function(a){
   var u = a.href || ''; if (!/^https?:/.test(u) || !/\\.(mp4|webm|m4v|mov|mkv|mp3|m4a)(\\?|#|${'$'})/i.test(u)) return false;
   var l = (a.textContent || '').trim().slice(0, 40); B.media(u, q(l) || q(u), l); return ++n > 40;
  });
 }
 look();
 var timer = 0;
 try {
  var mo = new MutationObserver(function(){ if (timer) return; timer = setTimeout(function(){ timer = 0; look(); }, 1200); });
  mo.observe(document.documentElement, {childList: true, subtree: true});
  setTimeout(function(){ mo.disconnect(); }, 15000);
 } catch (e) {}
 function report(e){
  var m = e.target; if (!m || !m.tagName) return;
  if (e.type === 'play' || e.type === 'playing') window.__syedMedia = m;
  if (window.__syedMedia && window.__syedMedia !== m) return;
  var on = !m.paused && !m.ended;
  B.playState(on, m.tagName === 'VIDEO', m.currentTime || 0, isFinite(m.duration) ? m.duration : 0, document.title || '');
  if (e.type === 'play') look();
 }
 ['play','playing','pause','ended','seeked'].forEach(function(t){ document.addEventListener(t, report, true); });
})();
""".trimIndent()

    /** Makes the playing video fill the page while the app is a small picture-in-picture window. */
    fun pip(on: Boolean): String = """
(function(on){
 var s = document.getElementById('__syed_pip');
 var old = document.querySelector('[data-syed-pip]');
 if (!on) { if (s) s.remove(); if (old) old.removeAttribute('data-syed-pip'); return; }
 var m = window.__syedMedia || document.querySelector('video');
 if (!m || m.tagName !== 'VIDEO') return;
 m.setAttribute('data-syed-pip', '1');
 if (!s) { s = document.createElement('style'); s.id = '__syed_pip'; document.documentElement.appendChild(s); }
 s.textContent = 'video[data-syed-pip]{position:fixed!important;left:0!important;top:0!important;width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;z-index:2147483647!important;background:#000!important;object-fit:contain!important;transform:none!important;margin:0!important}';
 if (m.paused) m.play();
})($on);
""".trimIndent()

    fun fill(user: String, pass: String): String = """
(function(u, p){
 function set(el, v){
  var d = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value');
  d.set.call(el, v);
  el.dispatchEvent(new Event('input', {bubbles: true}));
  el.dispatchEvent(new Event('change', {bubbles: true}));
 }
 function vis(e){ return !!(e && (e.offsetWidth || e.offsetHeight || e.getClientRects().length)); }
 var all = [].slice.call(document.querySelectorAll('input[type=password]'));
 var pw = all.filter(vis)[0] || all[0];
 var ins = [].slice.call(document.querySelectorAll('input')), ue = null;
 if (pw) {
  for (var i = ins.indexOf(pw) - 1; i >= 0; i--) {
   var t = (ins[i].type || 'text').toLowerCase();
   if ((t == 'text' || t == 'email' || t == 'tel') && vis(ins[i])) { ue = ins[i]; break; }
  }
 }
 if (!ue) ue = document.querySelector('input[autocomplete=username],input[type=email]');
 if (ue && u) set(ue, u);
 if (pw) set(pw, p);
})(${JSONObject.quote(user)}, ${JSONObject.quote(pass)});
""".trimIndent()

    fun blob(url: String, name: String, mime: String, id: String): String = """
(function(){
 var B = window.SyedBridge, id = ${JSONObject.quote(id)};
 var x = new XMLHttpRequest();
 x.open('GET', ${JSONObject.quote(url)}, true);
 x.responseType = 'blob';
 x.onload = function(){
  var b = x.response, CH = 786432, off = 0;
  B.blobStart(id, ${JSONObject.quote(name)}, b.type || ${JSONObject.quote(mime)}, b.size);
  function next(){
   if (off >= b.size) { B.blobEnd(id); return; }
   var r = new FileReader();
   r.onload = function(){ var s = r.result; B.blobChunk(id, s.substring(s.indexOf(',') + 1)); off += CH; next(); };
   r.onerror = function(){ B.blobFail(id); };
   r.readAsDataURL(b.slice(off, off + CH));
  }
  next();
 };
 x.onerror = function(){ B.blobFail(id); };
 x.send();
})();
""".trimIndent()
}
