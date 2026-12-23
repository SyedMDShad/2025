@file:OptIn(ExperimentalSharedTransitionApi::class)
package bd.shad.store

import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons.Filled as Fill
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch

/** Page asked for from outside: a notification. Counts up, so the same one can be asked for again. */
class Ask(val tab: Int, val n: Int)

class MainActivity : ComponentActivity() {
    private val ask = mutableStateOf<Ask?>(null)
    private val calm = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        // Every app comes through the Store, so it must always be able to repair itself. When the normal screen did not
        // live for a few seconds twice in a row, a plain screen opens that can do one thing: get a newer Store.
        if (Safe.needed()) { Safe.show(this); return }
        Safe.starting()
        Repo.init(this)
        Installer.init(this)
        Checker.channel(this)
        Checker.schedule(this)
        if (savedInstanceState == null) take(intent)
        val dark = when (Prefs.theme) { 1 -> false; 2 -> true; else -> resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES }
        window.setBackgroundDrawable(ColorDrawable(Looks.of(this, Prefs.look, dark).bg1))
        setContent { Root(ask) { dark -> bars(dark) } }
        calm.postDelayed({ Safe.fine() }, 6000)
    }

    private fun bars(dark: Boolean) {
        val s = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)
        enableEdgeToEdge(s, s)
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
    }

    private fun take(i: Intent?) { if (i != null && i.hasExtra("tab")) ask.value = Ask(i.getIntExtra("tab", 0), (ask.value?.n ?: 0) + 1) }

    override fun onStop() { super.onStop(); if (!Safe.on) Safe.fine() }   // leaving by hand is no crash
    override fun onDestroy() { calm.removeCallbacksAndMessages(null); super.onDestroy() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); take(intent) }
}

@Composable
fun Root(ask: State<Ask?>, live: Boolean = true, start: String = "", bars: (Boolean) -> Unit) {
    val ap = remember { Appearance() }
    val ctx = LocalContext.current
    val want = when (ap.mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val l = remember(ap.id, want) { Looks.of(ctx, ap.id, want) }
    LaunchedEffect(l.dark) { bars(l.dark) }
    val base = if (l.dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(base.copy(primary = l.accent.c, surface = l.solid.c, onSurface = l.text.c, background = l.bg1.c, surfaceContainerHigh = l.solid.c, onSurfaceVariant = l.muted.c)) {
        CompositionLocalProvider(LocalLook provides l, LocalStyle provides ap.style) { App(ask, ap, live, start) }
    }
}

@Composable
private fun App(ask: State<Ask?>, ap: Appearance, live: Boolean, start: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val open = rememberSaveable(saver = listSaver({ it.toList() }, { it.toMutableStateList() })) { mutableStateListOf<String>().apply { if (start.isNotEmpty()) add(start) } }
    val list = remember { ListState() }
    var board by remember { mutableStateOf(Board.read(Prefs.board)) }
    LaunchedEffect(ask.value?.n) { ask.value?.let { open.clear(); tab = if (it.tab == 1) 2 else 0 } }

    fun refresh() { if (live) scope.launch { Repo.refresh(); Installer.tidy(); Installer.quietNow() } }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (live && !Prefs.askedNotify && Build.VERSION.SDK_INT >= 33 && !Checker.canNotify(ctx)) { Prefs.askedNotify = true; notify.launch(Manifest.permission.POST_NOTIFICATIONS) }
        refresh()
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME && live) {
            Installer.onResumed(); Repo.scanInstalled()
            if (!Repo.refreshing && System.currentTimeMillis() - Repo.checkedAt > 10 * 60_000L) refresh()
        } }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    fun back() { focus.clearFocus(); if (open.isNotEmpty()) open.removeAt(open.lastIndex) else tab = 0 }
    fun push(s: String) { focus.clearFocus(); if (open.lastOrNull() != s) open.add(s) }
    BackHandler(open.isNotEmpty() || tab != 0) { back() }
    val go = remember { Go(app = { id, from -> push("app:$id:$from") }, list = { s, c -> list.show = s; list.cat = c; list.query = ""; open.clear(); tab = 1 },
        updates = { open.clear(); tab = 2 }, open = { push(it) }, refresh = { refresh() }) }
    val keep = rememberSaveableStateHolder()
    val now = open.lastOrNull() ?: "tab$tab"

    Box(Modifier.fillMaxSize()) {
        Backdrop()
        SharedTransitionLayout(Modifier.fillMaxSize()) {
            AnimatedContent(now, Modifier.fillMaxSize(), transitionSpec = {
                val deeper = !targetState.startsWith("tab")
                (fadeIn(tween(220, 40)) + scaleIn(spring(0.85f, 380f), if (deeper) 0.94f else 0.98f)) togetherWith fadeOut(tween(140))
            }, label = "page") { at ->
                CompositionLocalProvider(LocalShared provides this@SharedTransitionLayout, LocalVis provides this@AnimatedContent) {
                    keep.SaveableStateProvider(at) {
                        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
                            if (at.startsWith("tab")) {
                                PageTop("SYED Store") { RoundBtn(Fill.Tune, "Settings") { push("settings") } }
                                when (at) { "tab1" -> AppsPage(list, go); "tab2" -> UpdatesPage(go); else -> HomePage(board, go) }
                            } else when {
                                at.startsWith("app:") -> at.split(":").let { DetailPage(it[1], it.getOrElse(2) { "" }, ::back) }
                                at == "history" -> HistoryPage(::back)
                                at == "look" -> LookPage(ap, ::back)
                                at == "board" -> BoardPage(board, { board = it; Prefs.board = Board.write(it) }, ::back)
                                else -> SettingsPage(ap, go, ::back)
                            }
                        }
                    }
                }
            }
        }
        AnimatedVisibility(open.isEmpty(), Modifier.align(Alignment.BottomCenter), slideInVertically(spring(0.8f, 380f)) { it } + fadeIn(), slideOutVertically { it } + fadeOut()) {
            FloatBar(listOf(Triple(Fill.Home, "Home", 0), Triple(Fill.Apps, "Apps", 0), Triple(Fill.SystemUpdate, "Updates", Repo.updates().size)), tab,
                Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) { focus.clearFocus(); tab = it }
        }
    }
}
