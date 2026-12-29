package bd.shad.steps

import android.Manifest
import android.app.Activity
import bd.shad.map.Newer
import bd.shad.map.tools.ToolHost
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import bd.shad.map.tools.MainBar
import com.shad.syed.core.*

/** true while the steps page is open */
object App { @Volatile var open = false }

class StepsActivity : ToolHost() {
    override val appTitle = "Steps"
    override val main = true
    private lateinit var tabs: MainBar
    override fun home(): Screen = StepsPage(this)
    override fun bar(): View = MainBar(this).also { t -> tabs = t; t.set(MainBar.STEPS, false, false); t.pick = { i -> if (i != MainBar.STEPS) MainBar.go(this, i) else if (page is StepsPage) (page!!.view as? android.widget.ScrollView)?.smoothScrollTo(0, 0) else popAll() } }
    override fun barHeight() = tabs.tall
    override fun barUnder(px: Int) = tabs.under(px)
    override fun onCreate(b: Bundle?) { super.onCreate(b); Clock.set(this)
        // the map has a process of its own: start it quietly once this page is seen, so that the first touch on Map does not wait for it
        window.decorView.post { bg { Thread.sleep(700); try { contentResolver.acquireContentProviderClient("$packageName.files")?.close() } catch (_: Exception) { } } } }
    /** the map may lie under this page, so leaving only puts the app away */
    override fun leave() { moveTaskToBack(true) }
    override fun onResume() { App.open = true; CountService.start(this); Count.listen(true); super.onResume(); signal(); Newer.look(this, false) { signal() } }
    /** a newer app is out: the colour in the settings button goes up and down, and More gets its dot */
    fun signal() { val n = Newer.read(this) != null; rightSignal(n); tabs.set(MainBar.STEPS, false, n) }
    override fun onPause() { App.open = false; super.onPause(); Count.save(); Count.quiet() }
    /** from the notification or a box on the home screen: the first page */
    override fun handleIntent(i: Intent?) { if (i?.hasExtra("today") == true) popAll() }
    override fun settingsExtra(box: LinearLayout) = SettingsPages.into(this, box)
    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) { super.onRequestPermissionsResult(c, p, r); if (Count.allowed()) { CountService.start(this); Count.listen(true) }; page?.start() }
    fun askPermissions() {
        val l = ArrayList<String>(); if (Build.VERSION.SDK_INT >= 29 && !Count.allowed()) l += Manifest.permission.ACTIVITY_RECOGNITION; if (Build.VERSION.SDK_INT >= 33 && !Ask.notes(this)) l += Manifest.permission.POST_NOTIFICATIONS
        if (l.isEmpty()) return
        // after two refusals Android no longer shows the question: open the app's page in the phone's settings then
        val k = Api.sp.getInt("st_asked", 0); if (k >= 2 && !Count.allowed() && Build.VERSION.SDK_INT >= 29 && !shouldShowRequestPermissionRationale(Manifest.permission.ACTIVITY_RECOGNITION)) { startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName"))); return }
        Api.sp.edit().putInt("st_asked", k + 1).apply(); requestPermissions(l.toTypedArray(), 43)
    }
    // saving a file to a place the owner picks
    private var toSave: ((java.io.OutputStream) -> Unit)? = null
    fun saveAs(name: String, mime: String, write: (java.io.OutputStream) -> Unit) { toSave = write
        try { @Suppress("DEPRECATION") startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE, name), 911) } catch (_: Exception) { toast("This phone has no file picker") } }
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(code: Int, res: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(code, res, data)
        if (code == 911) { val w = toSave; toSave = null; val u = data?.data; if (res == Activity.RESULT_OK && u != null && w != null) bg { val ok = try { contentResolver.openOutputStream(u, "w")!!.use { w(it) }; true } catch (_: Exception) { false }; ui { toast(if (ok) "Saved" else "Could not save the file") } } }
    }
}

object Ask { fun notes(c: Context) = Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED }

