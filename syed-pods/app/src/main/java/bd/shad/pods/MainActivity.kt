package bd.shad.pods

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

enum class Tab(val title: String, val icon: ImageVector) {
    HOME("Home", Icons.Filled.Headphones),
    CONTROLS("Controls", Icons.Filled.TouchApp),
    BATTERY("Battery", Icons.Filled.BatteryChargingFull),
    SETTINGS("Settings", Icons.Filled.Settings)
}

val TabSpace = 112.dp

object Perms {
    val bluetooth = arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
    fun has(ctx: Context, p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    fun bluetooth(ctx: Context) = bluetooth.all { has(ctx, it) }
    fun notifications(ctx: Context) = Build.VERSION.SDK_INT < 33 || has(ctx, Manifest.permission.POST_NOTIFICATIONS)
    fun overlay(ctx: Context) = Settings.canDrawOverlays(ctx)
    fun background(ctx: Context) = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

    fun openOverlay(ctx: Context) = runCatching {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName)))
    }

    @android.annotation.SuppressLint("BatteryLife")
    fun openBackground(ctx: Context) = runCatching {
        ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName)))
    }.recoverCatching { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notifier.channels(this)
        val store = Store(this)
        if (store.demo && !PodsHub.state.value.demo) PodsHub.setDemo(this, true)
        restoreInfo(store)
        PodsService.start(this)
        setContent {
            var theme by remember { mutableIntStateOf(store.theme) }
            var style by remember { mutableIntStateOf(store.style) }
            val dark = when (theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
            PodsTheme(dark, style) { App(theme, { theme = it; store.theme = it }, style) { style = it; store.style = it } }
        }
    }

    override fun onResume() { super.onResume(); PodsService.uiVisible = true; PodsService.instance?.onUiVisible(true) }
    override fun onPause() { PodsService.uiVisible = false; PodsService.instance?.onUiVisible(false); super.onPause() }

    private fun restoreInfo(store: Store) {
        val parts = store.lastInfo.split("\u0001")
        if (parts.size == 7 && PodsHub.state.value.info.modelNumber.isBlank() && !store.demo) {
            PodsHub.update { it.copy(info = DeviceInfo(parts[0], parts[1], parts[2], parts[3], parts[4], parts[5], parts[6])) }
        }
    }
}

/** Re-reads permission state whenever the app comes back to the front. */
@Composable
fun rememberResumeTick(): Int {
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    return tick
}

@Composable
fun App(theme: Int, setTheme: (Int) -> Unit, style: Int, setStyle: (Int) -> Unit) {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var finding by rememberSaveable { mutableStateOf(false) }
    val tick = rememberResumeTick()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        PodsService.start(ctx)
        PodsService.instance?.retry()
    }
    val askPerms: () -> Unit = {
        val list = Perms.bluetooth.toMutableList()
        if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS)
        ask.launch(list.toTypedArray())
    }
    LaunchedEffect(tick) { if (Perms.bluetooth(ctx)) PodsService.start(ctx) }
    BackHandler(enabled = tab != Tab.HOME && !finding) { tab = Tab.HOME }
    BackHandler(enabled = finding) { finding = false }

    Backdrop {
        AnimatedContent(tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tab") { t ->
            when (t) {
                Tab.HOME -> HomeScreen(tick, askPerms, { finding = true }) { tab = it }
                Tab.CONTROLS -> ControlsScreen()
                Tab.BATTERY -> BatteryScreen()
                Tab.SETTINGS -> SettingsScreen(tick, theme, setTheme, style, setStyle, askPerms) { finding = true }
            }
        }
        // Soft fades so scrolled content never shows under the clock or behind the tab bar.
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(P.bg.copy(alpha = 0.94f)))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(TabSpace + 30.dp)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, P.bg.copy(alpha = 0.92f), P.bg))))
        TabBar(tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
        if (finding) Box(Modifier.fillMaxSize().background(P.bg)) { FindScreen { finding = false } }
    }
}

@Composable
fun TabBar(current: Tab, modifier: Modifier, onPick: (Tab) -> Unit) {
    val c = P
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
                .background(if (c.dark) c.bg2 else Color(0xFFFFFFFF))
                .border(1.dp, c.edge, RoundedCornerShape(30.dp))
                .padding(6.dp)
        ) {
            Tab.entries.forEach { t ->
                val on = t == current
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                        .background(if (on) c.mint.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable { onPick(t) }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(t.icon, t.title, tint = if (on) c.mint else c.sub, modifier = Modifier.size(22.dp))
                    Text(t.title, color = if (on) c.mint else c.sub, fontSize = 11.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
}

@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .statusBarsPadding().padding(horizontal = 16.dp).padding(bottom = TabSpace + 24.dp),
        content = content
    )
}
