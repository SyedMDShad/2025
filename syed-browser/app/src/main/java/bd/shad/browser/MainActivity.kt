package bd.shad.browser

import android.app.SearchManager
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.app.PictureInPictureParams
import android.util.Rational
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope

class MainActivity : FragmentActivity() {
    private var fileCb: ValueCallback<Array<Uri>>? = null
    private val fileLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        fileCb?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data))
        fileCb = null
    }
    private var permCb: ((Boolean) -> Unit)? = null
    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { m ->
        permCb?.invoke(m.values.any { it }); permCb = null
    }
    private val roleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { refreshDefault() }
    val update = UpdateState()

    override fun onCreate(savedInstanceState: Bundle?) {
        Browser.init(this)
        val mode = Browser.prefs.themeMode
        setTheme(when (mode) { 1 -> R.style.Theme_Browser_Light; 2 -> R.style.Theme_Browser_Dark; else -> R.style.Theme_Browser })
        super.onCreate(savedInstanceState)
        Browser.activity = this
        Browser.wrapper.baseContext = this
        val dark = when (mode) {
            1 -> false; 2 -> true
            else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        enableEdgeToEdge(
            statusBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        Browser.applyPageSettings()
        refreshDefault()
        if (savedInstanceState == null) update.check(lifecycleScope, false)
        fastestRefresh()
        Fetcher.restore()
        if (savedInstanceState == null) handleIntent(intent)
        setContent { App(this) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        i ?: return
        if (i.getStringExtra("screen") == "downloads") { Browser.screen = Screen.DOWNLOADS; return }
        val text: String? = when (i.action) {
            Intent.ACTION_VIEW -> i.dataString?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            Intent.ACTION_WEB_SEARCH -> i.getStringExtra(SearchManager.QUERY)
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        }
        if (text.isNullOrBlank()) return
        Browser.screen = Screen.BROWSER
        val cur = Browser.current
        if (cur != null && !cur.incognito && cur.home && cur.webView == null) Browser.open(text, cur)
        else { val t = Browser.newTab(); Browser.open(text, t) }
    }

    override fun onPause() {
        super.onPause()
        Browser.save()
        CookieManager.getInstance().flush()
        // Going into picture in picture also pauses the activity; the video must keep playing then.
        if (!isInPictureInPictureMode) { Browser.foreground = false; Browser.syncActive() }
    }

    override fun onResume() {
        super.onResume()
        Browser.activity = this
        Browser.wrapper.baseContext = this
        Browser.foreground = true
        Browser.syncActive()
        refreshDefault()
    }

    override fun onStop() {
        super.onStop()
        Browser.foreground = false
        Browser.syncActive()
    }

    // ---------- picture in picture (small video window over other apps)
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val t = Browser.current ?: return
        if (Browser.prefs.autoPip && t.playing && t.playingVideo && Browser.screen == Screen.BROWSER) startPip(false)
    }

    /** fromMenu: the person asked for it, so explain when there is no video. */
    fun startPip(fromMenu: Boolean) {
        val t = Browser.current
        if (fromMenu && (t == null || !t.playingVideo)) {
            if (t?.playing != true) { Browser.toast("Play a video first, then choose Pop-up player"); return }
        }
        try {
            val b = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9))
            if (Build.VERSION.SDK_INT >= 31) b.setSeamlessResizeEnabled(true)
            enterPictureInPictureMode(b.build())
        } catch (e: Exception) { Browser.toast("Pop-up player isn't available on this phone") }
    }

    override fun onPictureInPictureModeChanged(inPip: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(inPip, newConfig)
        Browser.inPip = inPip
        Browser.current?.webView?.evaluateJavascript(Scripts.pip(inPip), null)
        if (!inPip) Browser.bumpView()
        Browser.foreground = inPip || lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
        Browser.syncActive()
    }

    /** Ask the screen for its fastest refresh rate (120 Hz on the S25 Ultra) so scrolling is smooth. */
    private fun fastestRefresh() {
        try {
            val d = if (Build.VERSION.SDK_INT >= 30) display else @Suppress("DEPRECATION") windowManager.defaultDisplay
            val mode = d?.supportedModes?.filter { it.physicalWidth == d.mode.physicalWidth && it.physicalHeight == d.mode.physicalHeight }
                ?.maxByOrNull { it.refreshRate } ?: return
            window.attributes = window.attributes.apply { preferredDisplayModeId = mode.modeId }
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        if (Browser.activity === this) {
            Browser.activity = null
            Browser.wrapper.baseContext = applicationContext
        }
        Browser.tabs.forEach { t -> t.webView?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) } }
        super.onDestroy()
    }

    fun pickFiles(cb: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams): Boolean {
        fileCb?.onReceiveValue(null)
        fileCb = cb
        return try { fileLauncher.launch(params.createIntent()); true } catch (e: Exception) { fileCb = null; false }
    }

    fun needPermissions(perms: List<String>, cb: (Boolean) -> Unit) {
        if (perms.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }) { cb(true); return }
        permCb = cb
        permLauncher.launch(perms.toTypedArray())
    }

    fun setFullscreen(on: Boolean) {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        if (on) {
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(WindowInsetsCompat.Type.systemBars())
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR
        } else {
            c.show(WindowInsetsCompat.Type.systemBars())
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // ---------- default browser
    var isDefault = androidx.compose.runtime.mutableStateOf(false)
    private fun refreshDefault() {
        isDefault.value = try { getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_BROWSER) } catch (_: Exception) { false }
    }
    fun askDefault() {
        try {
            val rm = getSystemService(RoleManager::class.java)
            if (rm.isRoleAvailable(RoleManager.ROLE_BROWSER) && !rm.isRoleHeld(RoleManager.ROLE_BROWSER)) {
                roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_BROWSER)); return
            }
        } catch (_: Exception) {}
        try { startActivity(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) } catch (_: Exception) {}
    }

    fun changeTheme(mode: Int) {
        Browser.prefs.saveTheme(mode)
        recreate()
    }
}
