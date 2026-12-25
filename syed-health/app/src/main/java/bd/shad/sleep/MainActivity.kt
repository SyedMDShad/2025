package bd.shad.sleep

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab(val label: String, val icon: ImageVector) {
    TONIGHT("Tonight", Icons.Filled.Bedtime), HISTORY("History", Icons.Filled.CalendarMonth),
    TRENDS("Trends", Icons.Filled.Insights), SETTINGS("Settings", Icons.Filled.Settings)
}

/** A night whose times are being changed, or a new night typed in by hand (id = 0). */
data class EditTarget(val id: Long, val start: Long, val end: Long)

class AppState(val ctx: Context) {
    val store = Store.get(ctx)
    var welcome by mutableStateOf(!store.setupDone)
    var tab by mutableStateOf(Tab.TONIGHT)
    var openNight by mutableStateOf<Long?>(null)
    var edit by mutableStateOf<EditTarget?>(null)
    var listen by mutableStateOf(store.listen)
    var goalMin by mutableIntStateOf(store.goalMin)
    var sensitivity by mutableIntStateOf(store.sensitivity)
    var mic by mutableStateOf(false)
    var notes by mutableStateOf(false)
    var battery by mutableStateOf(false)
    var stoppedNight by mutableStateOf<Night?>(null) // listening stopped while you slept
    var ending by mutableStateOf(false)
    var clipBytes by mutableLongStateOf(0L)
    val update = UpdateState()
    val player = ClipPlayer()

    fun refresh() {
        mic = Perms.mic(ctx); notes = Perms.notes(ctx); battery = Perms.battery(ctx)
        clipBytes = store.clipBytes()
        val a = store.active
        stoppedNight = if (a != null && a.listened && !SleepService.live.value.running &&
            System.currentTimeMillis() - maxOf(a.heartbeat, a.start) > 150_000) a else null
    }
}

class MainActivity : ComponentActivity() {
    private lateinit var state: AppState
    private var afterPerms: (() -> Unit)? = null
    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        state.refresh(); afterPerms?.invoke(); afterPerms = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Fmt.init(this)
        state = AppState(applicationContext)
        setContent { SleepTheme { Root(state, this) } }
    }

    override fun onResume() {
        super.onResume()
        Fmt.init(this)
        state.refresh()
    }

    override fun onStop() {
        super.onStop()
        state.player.stop()
    }

    /** Asks Android for the microphone and notifications, then runs next. */
    fun askPerms(next: (() -> Unit)? = null) {
        val list = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) list += Manifest.permission.POST_NOTIFICATIONS
        afterPerms = next
        getSharedPreferences("sleep_settings", MODE_PRIVATE).edit().putBoolean("askedPerms", true).apply()
        permLauncher.launch(list.toTypedArray())
    }

    /** False once Android stops showing the permission question (after "Don't allow" twice); then app info opens instead. */
    fun shouldAskAgain(): Boolean {
        val asked = getSharedPreferences("sleep_settings", MODE_PRIVATE).getBoolean("askedPerms", false)
        return !asked || shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO) ||
            (Build.VERSION.SDK_INT >= 33 && shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))
    }

    fun startSleep() {
        val s = state
        if (s.listen && !Perms.mic(this)) {
            askPerms { begin(Perms.mic(this) && s.listen) }
        } else begin(s.listen)
    }

    private fun begin(listen: Boolean) {
        state.player.stop()
        state.store.startNight(listen)
        if (listen) SleepService.start(this)
    }

    fun resumeListening() {
        state.stoppedNight = null
        if (Perms.mic(this)) SleepService.start(this) else askPerms { if (Perms.mic(this)) SleepService.start(this) }
    }
}

@Composable
fun Root(s: AppState, act: MainActivity) {
    val nights by s.store.nights.collectAsStateWithLifecycle()
    val active = nights.firstOrNull { it.active }
    val scope = rememberCoroutineScope()

    fun endSleep(at: Long?, discard: Boolean) {
        val n = active ?: return
        s.ending = true
        scope.launch {
            withContext(Dispatchers.IO) {
                SleepService.stop(act)
                SleepService.waitStopped()
                if (discard) s.store.delete(n.id)
                else s.store.update(n.id) { it.copy(end = at ?: System.currentTimeMillis()) }
            }
            s.ending = false
            s.stoppedNight = null
            s.refresh()
            if (!discard) { s.tab = Tab.TONIGHT; s.openNight = n.id }
        }
    }

    if (s.welcome) {
        WelcomeScreen(s, act)
        return
    }
    if (active != null) {
        SleepTheme(forceDark = true) {
            SleepingScreen(s, active, onEnd = { endSleep(null, false) }, onDiscard = { endSleep(null, true) },
                onEndAt = { endSleep(it, false) }, onResume = { act.resumeListening() })
        }
        return
    }

    BackHandler(enabled = s.openNight != null || s.tab != Tab.TONIGHT) {
        if (s.openNight != null) { s.player.stop(); s.openNight = null } else s.tab = Tab.TONIGHT
    }

    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        AnimatedContent(targetState = s.openNight to s.tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "page") { (nightId, tab) ->
            val night = nightId?.let { id -> nights.firstOrNull { it.id == id } }
            if (night != null) NightScreen(s, night) { s.player.stop(); s.openNight = null }
            else when (tab) {
                Tab.TONIGHT -> TonightScreen(s, nights) { act.startSleep() }
                Tab.HISTORY -> HistoryScreen(s, nights)
                Tab.TRENDS -> TrendsScreen(s, nights)
                Tab.SETTINGS -> SettingsScreen(s, act)
            }
        }
        if (s.openNight == null) {
            TabBar(s.tab, Modifier.align(Alignment.BottomCenter)) { s.tab = it }
        }
        s.edit?.let { e -> EditTimesDialog(s, e) }
    }
}

@Composable
fun TabBar(current: Tab, modifier: Modifier = Modifier, onPick: (Tab) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Row(
        modifier.navigationBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp).fillMaxWidth()
            .shadow(if (isDark()) 0.dp else 18.dp, shape, ambientColor = Color(0x33A0581A), spotColor = Color(0x33A0581A))
            .clip(shape).background(if (isDark()) Color(0xFF221A13).copy(alpha = 0.94f) else Color(0xFFFFFCF6).copy(alpha = 0.95f))
            .border(1.dp, Glass.edge(), shape).padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Tab.entries.forEach { t ->
            val sel = t == current
            val pill = RoundedCornerShape(24.dp)
            Column(
                Modifier.weight(1f).clip(pill)
                    .background(if (sel) MaterialTheme.colorScheme.primary.copy(alpha = if (isDark()) 0.16f else 0.12f) else Color.Transparent)
                    .clickable { onPick(t) }.padding(vertical = 8.dp).semantics { contentDescription = t.label },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(t.icon, null, Modifier.size(22.dp),
                    tint = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
                Text(t.label, fontSize = 11.sp, maxLines = 1,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Space at the bottom of each tab so the last card clears the floating tab bar. */
@Composable
fun TabBarSpace() = Spacer(Modifier.navigationBarsPadding().height(100.dp))
