package bd.shad.cctv

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import bd.shad.look.Clock
import bd.shad.look.SoftTheme
import bd.shad.look.Style
import bd.shad.look.softBars

class MainActivity : ComponentActivity() {
    val update = UpdateState()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Net.init(this); Store.init(this); Downloads.init(this); Notes.init(this)
        Style.load(this); Clock.load(this)
        softBars()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        if (Store.shareOn.value) ShareService.start(this)
        Updater.schedule(this)
        if (Store.shareOn.value && KeepAlive.missing(this).isNotEmpty()) Nav.askKeepAlive.value = true
        if (Downloads.jobs.any { it.state == "wait" } || (Downloads.uploadsWaiting() && Drive.connected(this))) DownloadService.start(this)
        handle(intent)
        setContent { SoftTheme { App(update) } }
    }

    override fun onStart() { super.onStart(); LinkKeeper.start(this) }
    override fun onResume() { super.onResume(); Nav.visible = true }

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
        if (i?.getBooleanExtra("soundtest", false) == true) Thread { SoundCheck.run(applicationContext) }.start()
        when (i?.getStringExtra("open")) {
            "downloads" -> { Nav.home(); Nav.go(Page.Downloads) }
            "share" -> { Nav.home(); Nav.go(Page.Settings); Nav.go(Page.Share) }
        }
    }
}
