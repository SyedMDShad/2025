package bd.shad.voice

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.skin.Skin
import bd.shad.skin.press
import bd.shad.skin.raised
import bd.shad.skin.sunk

class MainActivity : ComponentActivity() {
    private var app: AppState? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Clips.load(this)
        val state = AppState(this).also { app = it }
        takeShared(intent)
        setContent {
            val dark = when (state.theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
            VoiceTheme(dark) { Root(state) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeShared(intent)
    }

    /** Text shared from another app (Share > SYED Voice) goes straight into the text box. */
    private fun takeShared(i: Intent?) {
        if (i?.action == Intent.ACTION_SEND) i.getStringExtra(Intent.EXTRA_TEXT)?.let { app?.putText(it) }
    }

    override fun onStop() {
        super.onStop()
        if (isFinishing) Player.stop()
    }
}

@Composable
fun Root(app: AppState) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = tab != 0) { tab = 0 }
    Backdrop {
        Box(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
            when (tab) {
                0 -> SpeakScreen(app) { tab = 2 }
                1 -> HistoryScreen(app) { tab = 0 }
                else -> SettingsScreen(app)
            }
        }
        TabBar(tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
    }
}

@Composable
fun TabBar(tab: Int, modifier: Modifier, onTab: (Int) -> Unit) {
    val c = V
    val items = listOf(Triple("Speak", Icons.Rounded.GraphicEq, 0), Triple("History", Icons.Rounded.History, 1), Triple("Settings", Icons.Rounded.Tune, 2))
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 10.dp)) {
        val s = Skin.now
        Row(
            if (s != null) Modifier.fillMaxWidth().height(64.dp).raised(s, 32.dp, 6.dp).padding(4.dp).sunk(s, 28.dp, 3.dp).padding(2.dp) else
            Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(32.dp))
                .background(if (c.dark) c.bg2.copy(alpha = 0.96f) else c.bg.copy(alpha = 0.97f))
                .border(1.dp, c.edge, RoundedCornerShape(32.dp)).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { (label, icon, i) -> TabItem(label, icon, tab == i, Modifier.weight(1f)) { onTab(i) } }
        }
    }
}

@Composable
private fun TabItem(label: String, icon: ImageVector, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = V
    val s = Skin.now
    val ink = if (on && s != null) c.cyan else if (on) c.onAccent else c.sub
    Row(
        if (s != null) modifier.fillMaxHeight().then(if (on) Modifier.raised(s, 28.dp, 2.5.dp) else Modifier).press(act = onClick) else
        modifier.fillMaxHeight().clip(RoundedCornerShape(26.dp))
            .background(if (on) accentBrush(c) else androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.Transparent)))
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = ink, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
    }
}
