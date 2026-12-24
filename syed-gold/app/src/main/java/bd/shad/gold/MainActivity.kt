package bd.shad.gold

import android.Manifest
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Paid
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Repo.init(this)
        Alerts.channel(this)
        Alerts.schedule(this)
        setContent {
            var theme by remember { mutableIntStateOf(Prefs.theme) }
            // The clock and battery of the phone stay readable when the app's theme is not the phone's.
            val dark = when (theme) { 1 -> false; 2 -> true; else -> androidx.compose.foundation.isSystemInDarkTheme() }
            LaunchedEffect(dark) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (dark) androidx.activity.SystemBarStyle.dark(clear) else androidx.activity.SystemBarStyle.light(clear, clear)
                enableEdgeToEdge(bars, bars)
            }
            GoldTheme(theme) { App(onTheme = { theme = it; Prefs.theme = it }) }
        }
    }
}

enum class Tab(val label: String, val icon: ImageVector) {
    RATES("Rates", Icons.Filled.Paid), CHART("Chart", Icons.Filled.ShowChart), CALC("Calculator", Icons.Filled.Calculate),
    JEWEL("Jewellery", Icons.Filled.Diamond), SETTINGS("Settings", Icons.Filled.Settings)
}

/** A page opened on top of the tabs. */
sealed class Page {
    data class EditJewel(val id: String?) : Page()
    data object AlertsPage : Page()
}

@Composable
fun App(onTheme: (Int) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var page by remember { mutableStateOf<Page?>(null) }
    val update = remember { UpdateState() }

    val notifyAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun refresh() {
        scope.launch {
            val out = Repo.refresh()
            Alerts.afterRefresh(ctx, out)
        }
    }
    LaunchedEffect(Unit) {
        if (!Prefs.askedNotify && Build.VERSION.SDK_INT >= 33 && !Alerts.canNotify(ctx)) {
            Prefs.askedNotify = true
            notifyAsk.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (Repo.due()) refresh()
        update.check(scope, manual = false)
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME && Repo.due()) refresh()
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
                    is Page.EditJewel -> JewelEditScreen(p.id, onDone = { page = null })
                    Page.AlertsPage -> AlertsScreen(onBack = { page = null })
                    null -> when (Tab.entries[t]) {
                        Tab.RATES -> RatesScreen(onRefresh = ::refresh, onOpenCalc = { tab = Tab.CALC.ordinal })
                        Tab.CHART -> ChartScreen()
                        Tab.CALC -> CalcScreen()
                        Tab.JEWEL -> JewelListScreen(onEdit = { page = Page.EditJewel(it) })
                        Tab.SETTINGS -> SettingsScreen(update, onTheme = onTheme, onAlerts = { page = Page.AlertsPage })
                    }
                }
            }
        }
        if (page == null) {
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp)) {
                TabBar(tab) { tab = it }
            }
        }
    }
}

@Composable
fun TabBar(selected: Int, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Row(
        Modifier.padding(horizontal = 14.dp).fillMaxWidth()
            .shadow(if (isDark()) 0.dp else 18.dp, shape, ambientColor = Color(0x449A7418), spotColor = Color(0x449A7418))
            .clip(shape).background(if (isDark()) Color(0xF01A1710) else Color(0xF2FFFDF7)).border(1.dp, Glass.edge(), shape)
            .padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Tab.entries.forEachIndexed { i, t ->
            val sel = i == selected
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                    .background(if (sel) SolidColor(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)) else SolidColor(Color.Transparent))
                    .clickable { onSelect(i) }.padding(vertical = 7.dp).semantics { contentDescription = t.label },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(t.icon, null, tint = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                Text(t.label, fontSize = 10.5.sp, maxLines = 1,
                    color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Space at the bottom of each tab so the last card is not hidden behind the tab bar. */
@Composable
fun TabBarSpace() = Spacer(Modifier.height(110.dp))
