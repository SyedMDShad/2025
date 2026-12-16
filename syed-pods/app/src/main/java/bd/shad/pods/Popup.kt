package bd.shad.pods

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** The card that slides up when you open the AirPods case near the phone. */
object Popup {
    private var view: ComposeView? = null
    private var owner: Owner? = null
    private val main = Handler(Looper.getMainLooper())

    private class Owner : LifecycleOwner, SavedStateRegistryOwner {
        private val reg = LifecycleRegistry(this)
        private val ssc = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = reg
        override val savedStateRegistry: SavedStateRegistry get() = ssc.savedStateRegistry
        fun up() { ssc.performRestore(null); reg.currentState = Lifecycle.State.RESUMED }
        fun down() { reg.currentState = Lifecycle.State.DESTROYED }
    }

    fun allowed(ctx: Context) = Settings.canDrawOverlays(ctx)

    /** Returns false when the phone does not allow floating windows. */
    fun show(ctx: Context): Boolean {
        if (!allowed(ctx)) return false
        main.post { runCatching { open(ctx.applicationContext) }.onFailure { PodsHub.note("Popup failed: ${it.javaClass.simpleName}") } }
        return true
    }

    private fun open(ctx: Context) {
        close()
        val wm = ctx.getSystemService(WindowManager::class.java)
        val o = Owner().also { it.up() }
        val dark = when (Store(ctx).theme) { 1 -> false; 2 -> true
            else -> (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES }
        val v = ComposeView(ctx).apply {
            setViewTreeLifecycleOwner(o)
            setViewTreeSavedStateRegistryOwner(o)
            setContent {
                PodsTheme(dark) {
                    var shown by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { shown = true }
                    AnimatedVisibility(shown, enter = slideInVertically { it } + fadeIn()) {
                        PopupCard(onOpen = {
                            close()
                            ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }, onClose = { close() })
                    }
                }
            }
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.BOTTOM }
        wm.addView(v, lp)
        view = v; owner = o
        main.postDelayed({ if (view === v) close() }, 10_000)
    }

    fun close() {
        val v = view ?: return
        view = null
        runCatching { v.context.getSystemService(WindowManager::class.java).removeView(v) }
        owner?.down(); owner = null
    }
}

@Composable
fun PopupCard(onOpen: () -> Unit, onClose: () -> Unit) {
    val s by PodsHub.state.collectAsState()
    val c = P
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(34.dp))
                .background(if (c.dark) Color(0xF2091A15) else Color(0xF7FFFFFF))
                .border(1.dp, c.edge, RoundedCornerShape(34.dp))
                .clickable(onClick = onOpen)
                .padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(s.deviceName.ifBlank { s.model }, color = c.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(if (s.connected) "Connected" else "Case open", color = c.sub, fontSize = 13.sp)
            Spacer(Modifier.height(16.dp))
            BatteryTrio(s, 52.dp)
            Spacer(Modifier.height(18.dp))
            MintButton("Done", Modifier.fillMaxWidth(), onClick = onClose)
        }
    }
}
