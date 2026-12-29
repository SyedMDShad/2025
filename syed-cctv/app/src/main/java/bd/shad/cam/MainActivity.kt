package bd.shad.cam

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat

/** "Phone cameras" (was the app SYED Cam, 22): a phone as CCTV camera, baby monitor or dashcam. Opened from the CCTV home page. */
class MainActivity : ComponentActivity() {
    /** Set by a notification: open this camera's live view. */
    val openCam = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Prefs.init(this); Data.init(this); Net.init(this)
        Handover.start(this)
        CamService.channels(this)
        openCam.value = intent?.getStringExtra("open_cam")
        ViewerService.sync(this)
        setContent {
            var theme by remember { mutableIntStateOf(Prefs.theme) }
            CamTheme(theme) { App(this, onTheme = { theme = it; Prefs.theme = it }) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("open_cam")?.let { openCam.value = it }
    }

    // the app updates itself only while it is off the screen
    override fun onResume() { super.onResume(); bd.shad.cctv.Nav.visible = true }
    override fun onPause() { bd.shad.cctv.Nav.visible = false; super.onPause() }

    fun keepAwake(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    /** Very low screen light while the camera runs (saves battery, screen stays on). */
    fun dim(on: Boolean) {
        val lp = window.attributes
        lp.screenBrightness = if (on) 0.01f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
    }
}

fun Context.has(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED
