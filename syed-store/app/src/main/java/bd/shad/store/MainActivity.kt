package bd.shad.store

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val startTab = mutableIntStateOf(0)
    private val calm = android.os.Handler(android.os.Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Prefs.init(this)
        // Every app comes through the Store, so it must always be able to repair itself: see Safe.
        if (Safe.needed()) { Safe.show(this); return }
        Safe.starting()
        Repo.init(this)
        Installer.init(this)
        Checker.channel(this)
        Checker.schedule(this)
        startTab.intValue = intent?.getIntExtra("tab", 0) ?: 0
        setContent {
            var theme by remember { mutableIntStateOf(Prefs.theme) }
            StoreTheme(theme) { App(startTab, onTheme = { theme = it; Prefs.theme = it }) }
        }
    }

    override fun onStart() { super.onStart(); calm.postDelayed({ if (!Safe.on) Safe.fine() }, 6000) }
    override fun onStop() { super.onStop(); calm.removeCallbacksAndMessages(null); if (!Safe.on) Safe.fine() }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasExtra("tab")) startTab.intValue = intent.getIntExtra("tab", 0)
    }
}

enum class Tab(val label: String, val icon: ImageVector) {
    APPS("Apps", Icons.Filled.Apps), UPDATES("Updates", Icons.Filled.SystemUpdate), SETTINGS("Settings", Icons.Filled.Settings)
}

sealed class Page {
    data class Detail(val id: String) : Page()
    data object HistoryPage : Page()
}

@Composable
fun App(startTab: MutableIntState, onTheme: (Int) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(startTab.intValue) }
    var page by remember { mutableStateOf<Page?>(null) }
    LaunchedEffect(startTab.intValue) { tab = startTab.intValue }

    val notifyAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun refresh() {
        scope.launch {
            Repo.refresh()
            Installer.tidy()
            Installer.quietNow()
        }
    }
    LaunchedEffect(Unit) {
        if (!Prefs.askedNotify && Build.VERSION.SDK_INT >= 33 && !Checker.canNotify(ctx)) {
            Prefs.askedNotify = true
            notifyAsk.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        refresh()
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                Installer.onResumed()
                Repo.scanInstalled()
                if (!Repo.refreshing && System.currentTimeMillis() - Repo.checkedAt > 10 * 60_000L) refresh()
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    BackHandler(enabled = page != null || tab != 0) { if (page != null) page = null else tab = 0 }

    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        AnimatedContent(targetState = page to tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { (p, t) ->
            Box(Modifier.fillMaxSize().systemBarsPadding()) {
                when (p) {
                    is Page.Detail -> DetailScreen(p.id, onBack = { page = null })
                    Page.HistoryPage -> HistoryScreen(onBack = { page = null })
                    null -> when (Tab.entries[t]) {
                        Tab.APPS -> AppsScreen(onOpen = { page = Page.Detail(it) }, onRefresh = ::refresh, onUpdates = { tab = 1 })
                        Tab.UPDATES -> UpdatesScreen(onOpen = { page = Page.Detail(it) }, onRefresh = ::refresh)
                        Tab.SETTINGS -> SettingsScreen(onTheme = onTheme, onHistory = { page = Page.HistoryPage }, onOpen = { page = Page.Detail(it) })
                    }
                }
            }
        }
        if (page == null) {
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp)) {
                TabBar(tab, Repo.updates().size) { tab = it }
            }
        }
    }
}

@Composable
fun TabBar(selected: Int, updates: Int, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Row(
        Modifier.padding(horizontal = 40.dp).fillMaxWidth()
            .shadow(if (isDark()) 0.dp else 18.dp, shape, ambientColor = Color(0x447E22CE), spotColor = Color(0x447E22CE))
            .clip(shape).background(if (isDark()) Color(0xF01B1226) else Color(0xF2FFFCFF)).border(1.dp, Glass.edge(), shape)
            .padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Tab.entries.forEachIndexed { i, t ->
            val sel = i == selected
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                    .background(if (sel) SolidColor(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)) else SolidColor(Color.Transparent))
                    .clickable { onSelect(i) }.padding(vertical = 7.dp).semantics { contentDescription = t.label },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box {
                    Icon(t.icon, null, tint = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(23.dp))
                    if (t == Tab.UPDATES && updates > 0) {
                        Box(Modifier.align(Alignment.TopEnd).offset(x = 9.dp, y = (-5).dp).clip(CircleShape).background(Coral)
                            .padding(horizontal = 5.dp, vertical = 1.dp)) {
                            Text("$updates", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(t.label, fontSize = 11.sp, maxLines = 1,
                    color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun TabBarSpace() = Spacer(Modifier.height(110.dp))
