package com.shad.photosearch

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** The app: three pages behind one floating bar, and everything else opens over them. */
open class MainActivity : Host() {
    /** the camera button beside the bar */
    private var shot: View? = null
    private lateinit var tabs: List<Screen>; private var bar: FloatBar? = null; private var look = ""; private var now = 0
    override fun home(): Screen { tabs = listOf(PhotosTab(this), AlbumsTab(this), ToolsTab(this)); return Tabs() }
    /** the first page of the stack: shows one of the three */
    private inner class Tabs : Screen {
        val box = FrameLayout(this@MainActivity); override val view: View = box; val cur get() = tabs[now]; override val title get() = cur.title; override val bigHead get() = cur.bigHead; override val headPaint get() = cur.headPaint
        override fun start() { if (cur.view.parent !== box) { box.removeAllViews(); (cur.view.parent as? ViewGroup)?.removeView(cur.view); box.addView(cur.view, FrameLayout.LayoutParams(-1, -1)) }; cur.start() }
        override fun stop() = cur.stop(); override fun onBack() = cur.onBack(); override fun head(box: LinearLayout) = cur.head(box) }
    private fun tab(i: Int) { val t = stack[0].second as Tabs; if (i == now) { (t.cur as? PhotosTab)?.grid?.top(); return }; t.stop(); now = i; t.start(); headline(); t.cur.view.apply { alpha = 0f; animate().alpha(1f).setDuration(160).start() }; changed() }
    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); look = AppTheme.look?.key ?: ""; keep = stays(b); now = (if (!keep) 0 else b?.getInt("tab") ?: Api.sp.getInt("was_tab", 0)).coerceIn(0, 2); super.onCreate(b); if (b == null) bd.shad.movein.MoveIn.atStart(this); Lib.watch(this)
        val labels = listOf("image" to "Photos", "folder" to "Albums", "wand" to "Tools"); val f = FloatBar(this, labels, now, frame) { tab(it) }; bar = f
        root.addView(f, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)); shot = FrameLayout(this).apply { background = Ui.fillBg(context, 99); elevation = Ui.dp(context, 10).toFloat(); contentDescription = "Camera"; isFocusable = true; Ui.pressable(this); addView(IconView(context, "camera", Ui.onFill, 27), FrameLayout.LayoutParams(Ui.dp(context, 27), Ui.dp(context, 27), Gravity.CENTER)); setOnClickListener { startActivity(Intent(context, CameraActivity::class.java)) } }; root.addView(shot, FrameLayout.LayoutParams(Ui.dp(this, 60), Ui.dp(this, 60), Gravity.BOTTOM or Gravity.END)); insets(); changed()
        if (Opt.bool("go_look", false)) { Opt.set("go_look", false); open("Settings", SettingsPage(this)); open("Appearance", LookPage(this)) }
        else { val again = if (!keep) null else b?.getStringArrayList("pages") ?: ArrayList((Api.sp.getString("was_pages", "") ?: "").split("\n").filter { it.isNotEmpty() })
            again?.forEach { t -> again(t)?.let { if (it is AlbumPage && it.spot == Api.sp.getString("pg_key", "")) it.back = Api.sp.getLong("pg_id", 0) to Api.sp.getInt("pg_top", 0); open(it.title, it) } }
            // a picture was open when Android closed the app: the same one opens again
            if (b == null && keep && Viewing.kept() != null) startActivity(Intent(this, ViewerActivity::class.java).putExtra("again", true)) }
        if (!Lib.allowed(this)) askPictures(); if (b == null) from(intent) }
    /** a touch on one of the notifications leads to its page */
    private fun from(i: Intent?) { if (i == null) return; if (i.getBooleanExtra("near", false)) { i.removeExtra("near"); if (page?.tag != "near") open("Send and receive", SharePage(this)) } else if (i.getBooleanExtra("sens", false)) { i.removeExtra("sens"); if (stack.none { it.second is SensPage }) Sens.open(this) } else if (i.getBooleanExtra("music", false)) { i.removeExtra("music"); if (page !is MusicPage) MusicPage.open(this); if (Safe.allowed()) SongActivity.open(this) } }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i); from(i) }
    /**
     * The app opens at the top of the Photos page. It opens where the owner was only when Android had closed it while they were for a short time
     * in another app, or after any closing if they turned that on in Settings; never the first time after an update.
     */
    private fun stays(b: Bundle?): Boolean { val sp = Api.sp; val away = System.currentTimeMillis() - sp.getLong("was_at", 0); if (away < 0 || sp.getLong("was_ver", 0) != packageManager.getPackageInfo(packageName, 0).longVersionCode) return false
        return if (b != null && away < SHORT) true else Opt.bool("stay_closed", false) && away < 12 * 3_600_000L && (b != null || intent?.action == Intent.ACTION_MAIN) }
    /** the page opens where the owner was */
    var keep = false; private set
    companion object { /** so long another app may be used before this one begins at the top again */ const val SHORT = 30 * 60_000L }
    override fun onStart() { super.onStart(); if (App.long) { App.long = false; if (depth == 1 && now == 0 && !choosing()) photos.grid.home() } }
    val photos get() = tabs[0] as PhotosTab
    override fun onPause() { super.onPause(); Api.sp.edit().putLong("was_at", System.currentTimeMillis()).putLong("was_ver", packageManager.getPackageInfo(packageName, 0).longVersionCode).putInt("was_tab", now).putString("was_pages", stack.drop(1).takeWhile { it.second.tag.startsWith("album:") && (it.second as? Hidden)?.secret != true }.joinToString("\n") { it.second.tag }).apply() }
    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); o.putInt("tab", now); o.putStringArrayList("pages", ArrayList(stack.drop(1).map { it.second.tag }.takeWhile { it.isNotEmpty() })) }
    /** Android builds the window again when the wallpaper or the language changes; the same pages open again */
    private fun again(t: String): Screen? = when { t == "settings" -> SettingsPage(this); t == "look" -> LookPage(this); t == "face" -> FacePage(this); t == "wall" -> WallPage(this); t == "bin" -> BinPage(this); t == "recent" -> RecentPage(this); t == "clean" -> CleanPage(this); t == "home" -> HomePage(this); t == "notes" -> NotesPage(this); t == "files" -> FilesPage(this); t == "people" -> PeoplePage(this); t == "search" -> SearchPage(this); t == "near" -> SharePage(this); t == "power" -> PowerPage(this); t == "capture" -> CapturePage(this); t == "spot" -> SpotPage(this); t == "player" -> OnlinePage(this); t == "drive" -> DrivePage(this); t == "day" -> DayPage(this); t == "space" -> SpacePage(this); t == "usb" -> if (Safe.allowed()) UsbPage(this) else null; t == "hush" -> HushPage(this); t == "music" -> if (Safe.allowed()) MusicPage(this) else null; t == "paper" -> PaperPage(this); t.startsWith("album:") -> t.substring(6).let { r -> val i = r.indexOf(':', if (r.startsWith("g:") || r.startsWith("p:")) 2 else 0); if (r.startsWith("p:") && !People.loaded) People.show(this); if (i < 0) null else AlbumPage(this, r.substring(0, i), r.substring(i + 1)) }; else -> null }
    override fun insets() { val f = bar ?: return; (f.layoutParams as? FrameLayout.LayoutParams)?.let { val m = Ui.dp(this, 22); it.setMargins(m, 0, m + Ui.dp(this, 74), bottomInset + Ui.dp(this, 12)); f.layoutParams = it }; (shot?.layoutParams as? FrameLayout.LayoutParams)?.let { it.setMargins(0, 0, Ui.dp(this, 20), bottomInset + Ui.dp(this, 12)); shot!!.layoutParams = it } }
    /** the bar shows only on the three pages, and not while pictures are being chosen */
    override fun changed() { val f = bar ?: return; val show = depth == 1 && !choosing(); f.visibility = if (show) View.VISIBLE else View.GONE; shot?.visibility = f.visibility
        // private pages stay out of the list of recent apps and out of screenshots
        val hide = Lock.app || stack.any { it.second is Hidden && (it.second as Hidden).secret }; if (hide) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    private fun choosing() = ((stack[0].second as Tabs).cur as? Chooser)?.choosing == true
    fun askPictures() = askPerms(android.Manifest.permission.READ_MEDIA_IMAGES, android.Manifest.permission.READ_MEDIA_VIDEO, android.Manifest.permission.READ_EXTERNAL_STORAGE) { Lib.load(this, true); read(); if (!Safe.allowed()) Act.ready(this) {} }
    /** new pictures only, while the app is open; the slow part waits for the charger */
    private fun read() { val app = applicationContext; Indexer.stoppedByUser = false; Indexer.start(this, Indexer.OPEN) { ScanJob.plan(app) }; SensJob.plan(app) }
    override fun onResume() { super.onResume(); Fresh.back(this); Fresh.quietly(this); Lib.load(this); if (Lib.allowed(this)) read(); if ((AppTheme.look?.key ?: "") != look) recreate() }
    override fun onStop() { super.onStop(); Indexer.stop(Indexer.OPEN) }
    override fun leave() { if (now != 0) { bar?.select(0); tab(0) } else { moveTaskToBack(true); photos.grid.home() } }
    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); restyle(this); if ((AppTheme.look?.key ?: "") != look) recreate() }
    fun view(l: List<Media>, i: Int, kind: Int = Viewing.NORMAL, from: View? = null, spot: String? = null) { Viewing.spot = if (Viewing.show) null else spot; Viewing.big = (page as? Tabs)?.let { (it.cur as? GridPage)?.bySize } ?: (page as? GridPage)?.bySize ?: false; Viewing.list = l; Viewing.kind = kind; Viewing.last = null; Viewing.secret = (page as? Hidden)?.secret == true; startActivity(Intent(this, ViewerActivity::class.java).putExtra("index", i), from?.let { android.app.ActivityOptions.makeScaleUpAnimation(it, 0, 0, it.width, it.height).toBundle() }) }
}

/** the real window; .MainActivity in the manifest is only its name for the home screen */
class HomeActivity : MainActivity()
