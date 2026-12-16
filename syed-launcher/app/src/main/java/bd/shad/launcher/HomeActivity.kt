package bd.shad.launcher

import android.app.Activity
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.geometry.Rect

/**
 * The Home Screen. It only becomes the phone's Home app when the user picks it
 * (Settings › Apps › Default apps › Home app); it never takes over by itself.
 */
class HomeActivity : ComponentActivity(), HomeHost {
    private val ui = HomeUi()
    private var resumed = false

    // A widget being added: its new id, what it is, which page, and (when re-adding) the item it replaces.
    private var pendingId = -1
    private var pendingInfo: AppWidgetProviderInfo? = null
    private var pendingPage = 0
    private var pendingReplace: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        L.init(this)
        savedInstanceState?.let {
            pendingId = it.getInt("pendingId", -1)
            pendingPage = it.getInt("pendingPage", 0)
            pendingReplace = it.getString("pendingReplace")
            if (pendingId >= 0) pendingInfo = runCatching { WidgetTools.manager(this).getAppWidgetInfo(pendingId) }.getOrNull()
        }
        // Back on the first Home page does nothing (a Home Screen can't be closed).
        onBackPressedDispatcher.addCallback(this) { }
        setContent {
            LauncherTheme(L.prefs.themeMode) { HomeScreen(ui, this) }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("pendingId", pendingId); outState.putInt("pendingPage", pendingPage)
        outState.putString("pendingReplace", pendingReplace)
    }

    override fun onStart() {
        super.onStart()
        runCatching { L.widgetHost.startListening() }.onFailure { Log.w(TAG, "widget host start", it) }
    }

    override fun onStop() {
        super.onStop()
        runCatching { L.widgetHost.stopListening() }
    }

    override fun onResume() { super.onResume(); resumed = true; L.apps.reload(changed = true) }
    override fun onPause() { super.onPause(); resumed = false; ui.menu = null }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            if (resumed) ui.homePress++ else { ui.closeAll(); if (ui.edit) exitEdit(ui) }
        }
    }

    // ---- HomeHost ----

    override fun launch(app: AppInfo, bounds: Rect?) {
        val r = bounds?.let { android.graphics.Rect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt()) }
        L.apps.launch(app, window.decorView, r)
    }

    override fun openClock() {
        runCatching { startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
            .onFailure { Toast.makeText(this, "No clock app found", Toast.LENGTH_SHORT).show() }
    }

    override fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    override fun pickWallpaper() {
        startActivity(Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_PAGE, "wallpaper"))
    }

    @Suppress("WrongConstant")
    override fun expandNotifications() {
        val ok = runCatching {
            val sb = getSystemService("statusbar")
            sb.javaClass.getMethod("expandNotificationsPanel").invoke(sb)
        }.isSuccess
        if (!ok) ui.search = true
    }

    override fun setWallpaperOffset(x: Float) {
        val token = window?.decorView?.windowToken ?: return
        runCatching {
            val wm = WallpaperManager.getInstance(this)
            val n = (L.layout?.pages?.size ?: 1).coerceAtLeast(1)
            wm.setWallpaperOffsetSteps(if (n > 1) 1f / (n - 1) else 1f, 1f)
            wm.setWallpaperOffsets(token, x, 0.5f)
        }
    }

    override fun setBlur(on: Boolean) {
        if (Build.VERSION.SDK_INT < 31) return
        runCatching {
            if (on && windowManager.isCrossWindowBlurEnabled) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.also { it.blurBehindRadius = 70 }
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            }
        }
    }

    override fun restoreWidget(item: WidgetItem) {
        val info = WidgetTools.findProvider(this, item.provider, item.userSerial)
        if (info == null) {
            Toast.makeText(this, "That widget's app is not installed", Toast.LENGTH_SHORT).show()
            return
        }
        val page = L.layout?.let { Ops.pageOf(it, item.id) } ?: 0
        startAdd(info, page.coerceAtLeast(0), item.id)
    }

    override fun addWidget(info: AppWidgetProviderInfo?, page: Int) {
        if (info == null) {
            // Built-in SYED Clock.
            val cols = L.prefs.cols
            L.update { Ops.addToPage(it, page, ClockItem(newId()), cols.coerceAtMost(4), 2, L.prefs.cols, L.prefs.rows) }
            return
        }
        startAdd(info, page, null)
    }

    private fun startAdd(info: AppWidgetProviderInfo, page: Int, replace: String?) {
        val id = runCatching { L.widgetHost.allocateAppWidgetId() }.getOrElse {
            Toast.makeText(this, "Could not add the widget", Toast.LENGTH_SHORT).show(); return
        }
        pendingId = id; pendingInfo = info; pendingPage = page; pendingReplace = replace
        val bound = runCatching { WidgetTools.manager(this).bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null) }.getOrDefault(false)
        if (bound) configureOrPlace()
        else {
            // Android asks the user once to let SYED Launcher show this app's widgets.
            val i = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
            @Suppress("DEPRECATION")
            runCatching { startActivityForResult(i, REQ_BIND) }.onFailure { cancelPending() }
        }
    }

    private fun configureOrPlace() {
        val info = pendingInfo ?: return cancelPending()
        val needsConfig = info.configure != null &&
            !(Build.VERSION.SDK_INT >= 28 && (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) != 0)
        if (needsConfig) {
            val ok = runCatching { L.widgetHost.startAppWidgetConfigureActivityForResult(this, pendingId, 0, REQ_CONFIG, null) }.isSuccess
            if (ok) return
        }
        place()
    }

    private fun place() {
        val info = pendingInfo ?: return cancelPending()
        val id = pendingId
        val serial = L.apps.serialOf(info.profile)
        val replace = pendingReplace
        val (w, h) = WidgetTools.spanFor(this, info, L.prefs.cols, L.prefs.rows, ui.cellWdp, ui.cellHdp)
        L.update { l ->
            val old = replace?.let { Ops.find(l, it) as? WidgetItem }
            if (old != null) Ops.replaceItem(l, old.copy(widgetId = id, provider = info.provider.flattenToString(), userSerial = serial))
            else Ops.addToPage(l, pendingPage, WidgetItem(newId(), id, info.provider.flattenToString(), serial), w, h, L.prefs.cols, L.prefs.rows)
        }
        pendingId = -1; pendingInfo = null; pendingReplace = null
        L.cleanupWidgetIds()
    }

    private fun cancelPending() {
        if (pendingId >= 0) runCatching { L.widgetHost.deleteAppWidgetId(pendingId) }
        pendingId = -1; pendingInfo = null; pendingReplace = null
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQ_BIND -> if (resultCode == Activity.RESULT_OK) configureOrPlace() else cancelPending()
            REQ_CONFIG -> if (resultCode == Activity.RESULT_OK) place() else cancelPending()
        }
    }

    companion object {
        const val REQ_BIND = 41
        const val REQ_CONFIG = 42
    }
}
