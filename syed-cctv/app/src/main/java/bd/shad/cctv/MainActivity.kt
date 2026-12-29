package bd.shad.cctv

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    val update = UpdateState()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Net.init(this); Store.init(this); Downloads.init(this); Notes.init(this)
        Look.init(this)
        bars()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        if (Store.shareOn.value) ShareService.start(this)
        Updater.schedule(this)
        if (Store.shareOn.value && KeepAlive.missing(this).isNotEmpty()) Nav.askKeepAlive.value = true
        if (Downloads.jobs.any { it.state == "wait" } || (Downloads.uploadsWaiting() && Drive.connected(this))) DownloadService.start(this)
        handle(intent)
        setContent { CctvTheme { App(update) } }
    }

    override fun onStart() { super.onStart(); LinkKeeper.start(this) }
    override fun onResume() { super.onResume(); Nav.visible = true }

    /** Status and navigation bar icons that suit the chosen light or dark look. */
    fun bars() {
        val t = android.graphics.Color.TRANSPARENT
        if (Look.dark) enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(t), androidx.activity.SystemBarStyle.dark(t))
        else enableEdgeToEdge(androidx.activity.SystemBarStyle.light(t, t), androidx.activity.SystemBarStyle.light(t, t))
    }
    override fun onPause() { Nav.visible = false; super.onPause() }

    /** Auto update installs only after you leave the app (installing closes it) and when no download is running. */
    override fun onStop() {
        super.onStop()
        LinkKeeper.stop()
        val rel = update.newRelease
        if (rel != null && Store.autoUpdate.value && Updater.canInstall(this) && !Updater.busy()) {
            val app = applicationContext
            Thread { runCatching { if (!Nav.visible) Updater.installQuietly(app, rel) } }.start()
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    private fun handle(i: Intent?) {
        if (i?.getBooleanExtra("selftest", false) == true) Thread { SelfTest.run(applicationContext) }.start()
        when (i?.getStringExtra("open")) {
            "downloads" -> { Nav.home(); Nav.go(Page.Downloads) }
            "share" -> { Nav.home(); Nav.go(Page.Settings); Nav.go(Page.Share) }
        }
    }
}
