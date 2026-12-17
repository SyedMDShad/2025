package bd.shad.browser

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Patterns
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger

data class MediaItem(val url: String, val name: String, val stream: Boolean, val height: Int = 0, val label: String = "")

/** One open tab. Its WebView is made only when the tab is first shown, so many tabs stay light. */
class Tab(val id: Long, val incognito: Boolean) {
    var webView: WebView? = null
    var pendingUrl: String? = null
    var parent: Long = 0L

    var url by mutableStateOf("")
    var title by mutableStateOf("")
    var home by mutableStateOf(true)          // showing the start page
    var progress by mutableIntStateOf(100)
    var loading by mutableStateOf(false)
    var canBack by mutableStateOf(false)
    var canForward by mutableStateOf(false)
    var desktop by mutableStateOf(false)
    var blocked by mutableIntStateOf(0)
    var favicon by mutableStateOf<ImageBitmap?>(null)
    var thumb by mutableStateOf<ImageBitmap?>(null)
    var fillOffer by mutableStateOf(false)
    var fillDismissed = false
    val media = mutableStateListOf<MediaItem>()
    var playing by mutableStateOf(false)      // video or audio playing now
    var playingVideo = false
    var mediaPos = 0.0
    var mediaDur = 0.0
    var mediaTitle = ""

    @Volatile var pageHost: String = ""
    private val pendingBlocked = AtomicInteger(0)
    var lastUser: String = ""
    var lastUserHost: String = ""
    var lastUserTime: Long = 0L

    val shownUrl: String get() = if (home) "" else url
    val label: String get() = when {
        home || url.isEmpty() -> if (incognito) "Incognito tab" else "New tab"
        title.isNotBlank() -> title
        else -> url
    }

    /** Called from the network thread for each stopped ad; shown on screen in batches. */
    fun countBlocked() {
        if (pendingBlocked.getAndIncrement() == 0) Browser.handler.postDelayed({
            val n = pendingBlocked.getAndSet(0)
            blocked += n
            Browser.prefs.addBlocked(n)
            android.util.Log.i("SyedBrowser", "blocked $n on $pageHost (page total $blocked)")
        }, 400)
    }
}

data class JsAsk(val kind: Int, val host: String, val message: String, val default: String, val result: JsResult)
data class PermAsk(val host: String, val what: String, val onAnswer: (Boolean) -> Unit)
data class DlAsk(val tab: Tab, val url: String, val ua: String, val mime: String, val size: Long, val name: String, val referer: String)
data class SaveAsk(val host: String, val user: String, val pass: String, val update: Boolean)
data class LinkMenu(val tab: Tab, val link: String?, val image: String?)
data class AppAsk(val url: String)

enum class Screen { BROWSER, TABS, BOOKMARKS, HISTORY, DOWNLOADS, LOGINS, SETTINGS }

/** Everything the browser holds while the app runs: tabs, and what is on screen. */
object Browser {
    lateinit var app: Context
    lateinit var prefs: Prefs
    lateinit var db: Db
    val handler = Handler(Looper.getMainLooper())
    lateinit var wrapper: MutableContextWrapper
    var activity: MainActivity? = null
    private var ready = false
    private var nextId = 1L

    val tabs = mutableStateListOf<Tab>()
    var current by mutableStateOf<Tab?>(null)
    var screen by mutableStateOf(Screen.BROWSER)
    var editing by mutableStateOf(false)
    var menu by mutableStateOf(false)
    var mediaSheet by mutableStateOf(false)
    var snack by mutableStateOf("")
    var snackTime = 0L
    var jsAsk by mutableStateOf<JsAsk?>(null)
    var permAsk by mutableStateOf<PermAsk?>(null)
    var dlAsk by mutableStateOf<DlAsk?>(null)
    var saveAsk by mutableStateOf<SaveAsk?>(null)
    var linkMenu by mutableStateOf<LinkMenu?>(null)
    var appAsk by mutableStateOf<AppAsk?>(null)
    var finding by mutableStateOf(false)
    var findCount by mutableIntStateOf(0)
    var findIndex by mutableIntStateOf(0)
    var fullscreen by mutableStateOf<View?>(null)
    var fullscreenCb: WebChromeClient.CustomViewCallback? = null
    var dataVersion by mutableIntStateOf(0)   // bumped when bookmarks / history change
    var tabsIncognito by mutableStateOf(false)
    var foreground = true                      // the app is on screen
    var inPip by mutableStateOf(false)         // shown as a small picture-in-picture window

    fun init(ctx: Context) {
        if (ready) return
        ready = true
        app = ctx.applicationContext
        prefs = Prefs(app)
        db = Db.get(app)
        wrapper = MutableContextWrapper(app)
        Incognito.wipe()
        blockInServiceWorkers()
        restore()
        // The lists inside the app are fresh from the day it was built, so the first weekly refresh waits a week.
        if (prefs.filtersUpdated == 0L) prefs.saveFiltersUpdated(System.currentTimeMillis())
        Thread {
            AdBlock.load(app)
            if (AdBlock.needsUpdate(prefs)) AdBlock.update(app)
        }.start()
    }

    /** Pages that run a service worker fetch through it; stop ads there too. */
    private fun blockInServiceWorkers() {
        try {
            if (!androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.SERVICE_WORKER_BASIC_USAGE) ||
                !androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.SERVICE_WORKER_SHOULD_INTERCEPT_REQUEST)) return
            androidx.webkit.ServiceWorkerControllerCompat.getInstance().setServiceWorkerClient(object : androidx.webkit.ServiceWorkerClientCompat() {
                override fun shouldInterceptRequest(request: android.webkit.WebResourceRequest): android.webkit.WebResourceResponse? {
                    val host = request.url.host ?: return null
                    if (!prefs.adblock || !AdBlock.blocks(host, "")) return null
                    handler.post { prefs.addBlocked(1) }
                    return android.webkit.WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0)))
                }
            })
        } catch (e: Throwable) { android.util.Log.w("SyedBrowser", "service worker block not set: $e") }
    }

    fun toast(msg: String) { snack = msg; snackTime = System.currentTimeMillis() }

    // ------------------------------------------------------------ tabs
    fun newTab(url: String? = null, incognito: Boolean = false, select: Boolean = true, parent: Tab? = null): Tab {
        val t = Tab(nextId++, incognito)
        t.parent = parent?.id ?: 0L
        val at = if (parent != null) tabs.indexOf(parent) + 1 else tabs.size
        tabs.add(at.coerceIn(0, tabs.size), t)
        if (url != null) { t.pendingUrl = url; t.url = url; t.home = false }
        if (select) select(t)
        save()
        return t
    }

    fun select(t: Tab) {
        current?.let { if (it !== t) capture(it) }
        Win.show(t)
        current = t
        finding = false
        if (!t.home || t.pendingUrl != null) ensureWebView(t)
        syncActive()
    }

    /** A tap inside a split pane or a floating window makes it the one the bars act on. */
    fun focus(t: Tab) {
        if (current === t || t !in tabs) return
        current = t
        finding = false
        editing = false
    }

    /**
     * Pages not on screen are paused, so they don't take speed from the page you are using.
     * A page that is playing keeps going (in the background too, when Background play is on).
     */
    fun syncActive() {
        tabs.forEach { t ->
            val wv = t.webView ?: return@forEach
            val shown = (foreground && Win.shows(t)) || (inPip && t === current)
            val keep = t.playing && (foreground || prefs.bgPlay)
            try { if (shown || keep) wv.onResume() else wv.onPause() } catch (_: Exception) {}
        }
    }

    fun close(t: Tab) {
        val i = tabs.indexOf(t)
        if (i < 0) return
        tabs.removeAt(i)
        Playback.tabClosed(t)
        val handled = Win.remove(t)
        t.webView?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading(); wv.destroy()
        }
        t.webView = null
        if (t.incognito && tabs.none { it.incognito }) handler.postDelayed({ if (tabs.none { it.incognito }) Incognito.wipe() }, 1500)
        if (current === t && handled) {
            current = Win.panes.firstOrNull() ?: tabs.lastOrNull()
            current?.let { if (!it.home || it.pendingUrl != null) ensureWebView(it) }
        } else if (current === t) {
            val parent = tabs.firstOrNull { it.id == t.parent && it.incognito == t.incognito }
            val next = parent ?: tabs.filter { it.incognito == t.incognito }.let { same ->
                if (same.isEmpty()) null else same[minOf(i, same.size - 1).coerceAtLeast(0)]
            } ?: tabs.lastOrNull()
            if (next != null) select(next) else { current = null; newTab() }
        }
        save()
    }

    fun closeAll(incognito: Boolean) {
        tabs.filter { it.incognito == incognito }.forEach { close(it) }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun ensureWebView(t: Tab): WebView {
        t.webView?.let { return it }
        val wv = Web.create(t)
        t.webView = wv
        t.pendingUrl?.let { u -> t.pendingUrl = null; if (u.isNotEmpty()) { t.home = false; wv.loadUrl(u) } }
        return wv
    }

    /** The page process stopped (low memory or a crash inside the page). Make a fresh one and reload. */
    fun rebuild(t: Tab) {
        val old = t.webView ?: return
        (old.parent as? ViewGroup)?.removeView(old)
        try { old.destroy() } catch (_: Exception) {}
        t.webView = null
        t.pendingUrl = t.url
        if (current === t) { ensureWebView(t); toast("The page stopped and was reloaded") }
        bumpView()
    }

    var viewVersion by mutableIntStateOf(0)
    fun bumpView() { viewVersion++ }

    // ------------------------------------------------------------ navigation
    fun toUrl(input: String): String {
        val t = input.trim()
        val lower = t.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("about:") ||
            lower.startsWith("data:") || lower.startsWith("view-source:")) return t
        if (' ' !in t) {
            if (Regex("^(localhost|\\d{1,3}(\\.\\d{1,3}){3})(:\\d+)?(/.*)?$").matches(lower)) return "http://$t"
            if ('.' in t && !t.endsWith('.') && Patterns.WEB_URL.matcher(t).matches()) return "https://$t"
        }
        return prefs.searchUrl(t)
    }

    fun open(input: String, tab: Tab? = current) {
        val t = tab ?: newTab()
        val url = toUrl(input)
        t.home = false
        t.url = url
        val wv = ensureWebView(t)
        wv.loadUrl(url)
        editing = false
        bumpView()
    }

    fun goHome(t: Tab) { t.home = true; finding = false; bumpView() }

    fun back(): Boolean {
        val t = current ?: return false
        if (t.home) {
            val wv = t.webView
            if (wv != null && !wv.url.isNullOrEmpty() && t.url.isNotEmpty()) { t.home = false; bumpView(); return true }
            return false
        }
        val wv = t.webView
        if (wv != null && wv.canGoBack()) { wv.goBack(); return true }
        if (t.parent != 0L && tabs.any { it.id == t.parent }) { close(t); return true }
        if (t.url.isNotEmpty()) { goHome(t); return true }
        return false
    }

    fun setDesktop(t: Tab, on: Boolean) {
        t.desktop = on
        t.webView?.let { Web.applyUserAgent(it, on); it.reload() }
    }

    // ------------------------------------------------------------ session (open tabs come back after restart)
    fun save() {
        val arr = JSONArray()
        var cur = 0
        tabs.filter { !it.incognito }.forEachIndexed { i, t ->
            val u = if (t.home) "" else (t.webView?.url ?: t.pendingUrl ?: t.url)
            arr.put(JSONObject().put("u", u ?: "").put("t", t.title))
            if (t === current) cur = i
        }
        prefs.session = JSONObject().put("tabs", arr).put("cur", cur).toString()
    }

    private fun restore() {
        try {
            val o = JSONObject(prefs.session)
            val arr = o.getJSONArray("tabs")
            for (i in 0 until arr.length()) {
                val j = arr.getJSONObject(i)
                val t = Tab(nextId++, false)
                val u = j.optString("u")
                if (u.isNotEmpty()) { t.pendingUrl = u; t.url = u; t.home = false; t.title = j.optString("t") }
                tabs.add(t)
            }
            if (tabs.isNotEmpty()) current = tabs[o.optInt("cur").coerceIn(0, tabs.size - 1)]
        } catch (_: Exception) {}
        if (tabs.isEmpty()) newTab()
        current?.let { Win.panes.clear(); Win.panes.add(it) }
    }

    /** A small picture of the page for the tab list. */
    fun capture(t: Tab) {
        val wv = t.webView ?: return
        if (t.home || wv.width <= 0 || wv.height <= 0 || wv.parent == null) return
        try {
            val s = 0.35f
            val bmp = Bitmap.createBitmap((wv.width * s).toInt().coerceAtLeast(1), (wv.height * s).toInt().coerceAtLeast(1), Bitmap.Config.RGB_565)
            val c = Canvas(bmp)
            c.scale(s, s)
            c.translate(-wv.scrollX.toFloat(), -wv.scrollY.toFloat())
            wv.draw(c)
            t.thumb = bmp.asImageBitmap()
        } catch (e: Throwable) { Log.w("SyedBrowser", "thumb: $e") }
    }

    fun host(url: String?): String = try { Uri.parse(url ?: "").host?.removePrefix("www.") ?: "" } catch (_: Exception) { "" }

    // ------------------------------------------------------------ page asks
    fun askJs(kind: Int, url: String?, message: String?, default: String?, result: JsResult) {
        if (jsAsk != null) { result.cancel(); return }
        jsAsk = JsAsk(kind, host(url), message ?: "", default ?: "", result)
    }
    fun answerJs(ok: Boolean, text: String = "") {
        val a = jsAsk ?: return
        jsAsk = null
        if (ok) { if (a.result is JsPromptResult) a.result.confirm(text) else a.result.confirm() } else a.result.cancel()
    }

    fun askPermission(t: Tab, req: PermissionRequest) {
        val wanted = req.resources.filter { it == PermissionRequest.RESOURCE_VIDEO_CAPTURE || it == PermissionRequest.RESOURCE_AUDIO_CAPTURE || it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }
        if (wanted.isEmpty()) { req.deny(); return }
        if (wanted.all { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }) { req.grant(wanted.toTypedArray()); return }
        val cam = PermissionRequest.RESOURCE_VIDEO_CAPTURE in wanted
        val mic = PermissionRequest.RESOURCE_AUDIO_CAPTURE in wanted
        val what = when { cam && mic -> "use your camera and microphone"; cam -> "use your camera"; else -> "use your microphone" }
        permAsk = PermAsk(host(req.origin.toString()), what) { yes ->
            if (!yes) req.deny() else {
                val perms = buildList { if (cam) add(android.Manifest.permission.CAMERA); if (mic) add(android.Manifest.permission.RECORD_AUDIO) }
                activity?.needPermissions(perms) { granted -> if (granted) req.grant(wanted.toTypedArray()) else req.deny() } ?: req.deny()
            }
        }
    }

    fun askLocation(origin: String?, cb: GeolocationPermissions.Callback) {
        permAsk = PermAsk(host(origin), "know your location") { yes ->
            if (!yes) cb.invoke(origin, false, false) else
                activity?.needPermissions(listOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)) { g ->
                    cb.invoke(origin, g, false)
                } ?: cb.invoke(origin, false, false)
        }
    }

    fun enterFullscreen(v: View, cb: WebChromeClient.CustomViewCallback) {
        if (fullscreen != null) { cb.onCustomViewHidden(); return }
        fullscreen = v; fullscreenCb = cb
        activity?.setFullscreen(true)
    }
    fun exitFullscreen() {
        val v = fullscreen ?: return
        (v.parent as? ViewGroup)?.removeView(v)
        fullscreen = null
        fullscreenCb?.onCustomViewHidden(); fullscreenCb = null
        activity?.setFullscreen(false)
    }

    fun applyCookieSetting() {
        tabs.forEach { t -> t.webView?.let { Incognito.cookies(t.incognito).setAcceptThirdPartyCookies(it, prefs.thirdParty) } }
    }

    fun applyPageSettings() {
        tabs.forEach { t -> t.webView?.let { Web.applySettings(it) } }
    }
}

/** Incognito tabs use their own separate cookie jar and storage, wiped when the last one closes. */
object Incognito {
    private const val NAME = "syed_incognito"
    val separate: Boolean get() = try { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) } catch (_: Throwable) { false }

    fun apply(wv: WebView) {
        if (separate) try { WebViewCompat.setProfile(wv, NAME) } catch (e: Throwable) { Log.w("SyedBrowser", "profile: $e") }
    }

    fun cookies(incognito: Boolean): CookieManager =
        if (incognito && separate) try { ProfileStore.getInstance().getOrCreateProfile(NAME).cookieManager } catch (_: Throwable) { CookieManager.getInstance() }
        else CookieManager.getInstance()

    fun wipe() {
        if (!separate) return
        try { ProfileStore.getInstance().deleteProfile(NAME) } catch (e: Throwable) { Log.i("SyedBrowser", "incognito wipe later: $e") }
    }
}
