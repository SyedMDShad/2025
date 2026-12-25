package bd.shad.live

import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

enum class Screen { Tabs, TvPlayer, RadioNow, TvCountries, RadioCountries, SportsAlerts }

class MainActivity : ComponentActivity() {
    private val inPip = mutableStateOf(false)
    private var onPlayer = false

    /** Everything the Sports tab keeps while the app is open (bd/shad/sports). */
    lateinit var sports: bd.shad.sports.AppState
    /** Tab a notification asked for, or -1. */
    val wantTab = mutableIntStateOf(-1)
    private val notePerm = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
        sports.refresh(); bd.shad.sports.Planner.plan(applicationContext)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent); readIntent(intent)
    }

    private fun readIntent(i: android.content.Intent?) {
        if (i?.getStringExtra("open") == "sports") { sports.free = false; sports.tab = bd.shad.sports.Tab.HOME; wantTab.intValue = TAB_SPORTS; i.removeExtra("open") }
    }

    override fun onResume() {
        super.onResume()
        sports.refresh()
    }

    private fun startSports() {
        bd.shad.sports.Store.init(applicationContext)
        bd.shad.sports.Notifier.channels(applicationContext)
        sports = bd.shad.sports.AppState(applicationContext)
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            bd.shad.sports.Handover.run(applicationContext)
            runCatching { bd.shad.sports.Planner.plan(applicationContext) }
        }
    }

    fun askNotes() {
        val perm = android.Manifest.permission.POST_NOTIFICATIONS
        val p = getSharedPreferences("sports", MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33 && !(p.getBoolean("asked_notes", false) && !shouldShowRequestPermissionRationale(perm))) {
            p.edit().putBoolean("asked_notes", true).apply()
            notePerm.launch(perm)
        } else runCatching {
            startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName))
        }
    }

    fun openExactSettings() {
        if (Build.VERSION.SDK_INT >= 31) runCatching {
            startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:$packageName")))
        }
    }

    @android.annotation.SuppressLint("BatteryLife")
    fun askBattery() {
        runCatching {
            startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:$packageName")))
        }.onFailure { runCatching { startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Store.init(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        startSports()
        readIntent(intent)
        PlayerHub.connect(this)
        lifecycleScope.launch {
            Catalog.load(this@MainActivity)
            Catalog.refresh(this@MainActivity, force = false)
        }
        setContent {
            LiveTheme {
                App(this, inPip.value)
            }
        }
    }

    /** Called by the TV player screen: lets the video float in a small window when the user leaves the app. */
    fun setPlayerShown(shown: Boolean) {
        onPlayer = shown
        updatePip()
    }

    fun updatePip() {
        val auto = onPlayer && PlayerHub.isTv && Store.settings.autoPip
        runCatching { setPictureInPictureParams(pipParams(auto)) }
    }

    private fun pipParams(auto: Boolean): PictureInPictureParams {
        val w = PlayerHub.videoW.coerceAtLeast(1)
        val h = PlayerHub.videoH.coerceAtLeast(1)
        // Android only allows shapes between 1:2.39 and 2.39:1.
        val ratio = (w.toFloat() / h).coerceIn(0.42f, 2.38f)
        val b = PictureInPictureParams.Builder().setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
        if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(auto).setSeamlessResizeEnabled(true)
        return b.build()
    }

    fun enterPip(): Boolean = runCatching { enterPictureInPictureMode(pipParams(onPlayer && Store.settings.autoPip)) }.getOrDefault(false)

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < 31 && onPlayer && PlayerHub.isTv && PlayerHub.isPlaying && Store.settings.autoPip) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip.value = isInPictureInPictureMode
        android.util.Log.i(TAG, "pip=$isInPictureInPictureMode")
    }

    override fun onStop() {
        super.onStop()
        // TV stops when the app is left (and when the small window is closed), unless the user wants TV sound to go on.
        if (!isInPictureInPictureMode && PlayerHub.isTv && !Store.settings.tvInBackground) PlayerHub.pause()
    }

    /** Leaves a sideways picture that came from turning the phone: back to upright until the player is closed. */
    fun exitLandscape() {
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
        WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
    }

    fun setFullscreen(on: Boolean) {
        requestedOrientation = if (on) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val c = WindowCompat.getInsetsController(window, window.decorView)
        if (on) {
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(WindowInsetsCompat.Type.systemBars())
        } else c.show(WindowInsetsCompat.Type.systemBars())
    }
}

@Composable
fun App(act: MainActivity, inPip: Boolean) {
    val stack = remember { mutableStateListOf(Screen.Tabs) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val top = stack.last()
    LaunchedEffect(act.wantTab.intValue) {
        if (act.wantTab.intValue >= 0) { tab = act.wantTab.intValue; while (stack.size > 1) stack.removeAt(stack.lastIndex); act.wantTab.intValue = -1 }
    }
    fun open(s: Screen) { if (stack.last() != s) stack.add(s) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    if (inPip) {
        // Only the video in the small floating window.
        PipVideo()
        return
    }

    BackHandler(enabled = stack.size > 1) { back() }

    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        AnimatedContent(top, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { s ->
            when (s) {
                Screen.Tabs -> Tabs(act, tab, { tab = it }, open = ::open)
                Screen.SportsAlerts -> bd.shad.sports.SportsTheme { bd.shad.sports.SportsAlertsScreen(act.sports, act, ::back) }
                Screen.TvPlayer -> TvPlayerScreen(act, onBack = ::back)
                Screen.RadioNow -> RadioNowScreen(onBack = ::back)
                Screen.TvCountries -> CountryPickerScreen(
                    title = "TV countries", items = Catalog.countries.map { Triple(it.code, it.flag, it.name) },
                    counts = remember(Catalog.channels) { Catalog.channels.groupingBy { it.country }.eachCount() },
                    onPick = { Store.update { st -> st.copy(tvCountry = it) }; back() }, onBack = ::back
                )
                Screen.RadioCountries -> RadioCountryPicker(onPick = { Store.update { st -> st.copy(radioCountry = it) }; back() }, onBack = ::back)
            }
        }
    }
}

const val TAB_SPORTS = 1

@Composable
fun Tabs(act: MainActivity, tab: Int, onTab: (Int) -> Unit, open: (Screen) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> TvTab(onPlay = { c -> PlayerHub.playChannel(ctx, c); open(Screen.TvPlayer) }, open = open)
                TAB_SPORTS -> bd.shad.sports.SportsTab(act.sports, act) {
                    FreeSportsPage { c -> PlayerHub.playChannel(ctx, c); open(Screen.TvPlayer) }
                }
                2 -> RadioTab(onPlay = { s -> PlayerHub.playStation(ctx, s); open(Screen.RadioNow) }, open = open)
                3 -> FavouritesTab(
                    onTv = { c -> PlayerHub.playChannel(ctx, c); open(Screen.TvPlayer) },
                    onRadio = { s -> PlayerHub.playStation(ctx, s); open(Screen.RadioNow) })
                else -> SettingsTab(onSports = { open(Screen.SportsAlerts) })
            }
        }
        MiniPlayer(onOpen = { open(if (PlayerHub.isTv) Screen.TvPlayer else Screen.RadioNow) })
        TabBar(tab, onTab)
    }
}

@Composable
fun MiniPlayer(onOpen: () -> Unit) {
    val n = PlayerHub.now ?: return
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val (name, logo, sub) = when (n) {
        is Playing.Tv -> Triple(n.channel.name, n.channel.logo, "Live TV")
        is Playing.Radio -> Triple(n.station.name, n.station.favicon, n.station.subtitle.ifBlank { "Radio" })
    }
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.padding(horizontal = 14.dp).padding(bottom = 8.dp).fillMaxWidth()
            .shadow(if (isDark()) 0.dp else 10.dp, shape, ambientColor = Turquoise, spotColor = Turquoise)
            .clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape)
            .clickable(onClick = onOpen).padding(8.dp)
            .semantics { contentDescription = "Now playing $name" },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Logo(logo, name, size = 42.dp, radius = if (n is Playing.Radio) 21.dp else 12.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface)
            Text(if (PlayerHub.error.isNotEmpty()) "Not streaming" else if (PlayerHub.buffering) "Loading…" else sub,
                style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = {
            if (PlayerHub.error.isNotEmpty()) PlayerHub.retry(ctx) else PlayerHub.toggle()
        }, modifier = Modifier.semantics { contentDescription = if (PlayerHub.isPlaying) "Pause" else "Play" }) {
            Icon(if (PlayerHub.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = MaterialTheme.colorScheme.primary)
        }
        IconButton(onClick = { PlayerHub.stop() }, modifier = Modifier.semantics { contentDescription = "Stop" }) {
            Icon(Icons.Filled.Close, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun TabBar(tab: Int, onTab: (Int) -> Unit) {
    val items = listOf(
        Triple("TV", Icons.Filled.LiveTv, Icons.Outlined.LiveTv),
        Triple("Sports", Icons.Filled.SportsSoccer, Icons.Outlined.SportsSoccer),
        Triple("Radio", Icons.Filled.Radio, Icons.Outlined.Radio),
        Triple("Favourites", Icons.Filled.Star, Icons.Outlined.StarOutline),
        Triple("Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
    )
    val shape = RoundedCornerShape(28.dp)
    Row(
        Modifier.navigationBarsPadding().padding(start = 14.dp, end = 14.dp, bottom = 10.dp).fillMaxWidth().height(66.dp)
            .shadow(if (isDark()) 0.dp else 16.dp, shape, ambientColor = Turquoise, spotColor = Turquoise)
            .clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { i, (label, on, off) ->
            TabItem(label, if (i == tab) on else off, i == tab, Modifier.weight(1f)) { onTab(i) }
        }
    }
}

@Composable
private fun TabItem(label: String, icon: ImageVector, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.fillMaxHeight().padding(vertical = 6.dp).clip(RoundedCornerShape(20.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.13f) else Color.Transparent)
            .clickable(onClick = onClick).semantics { contentDescription = "$label tab" },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp))
        Text(label, fontSize = 11.sp, maxLines = 1, softWrap = false, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun CircleIcon(icon: ImageVector, desc: String, onClick: () -> Unit, size: androidx.compose.ui.unit.Dp = 44.dp,
               bg: Color = Color.Black.copy(alpha = 0.35f), tint: Color = Color.White) {
    Box(Modifier.size(size).clip(CircleShape).background(bg).clickable(onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.55f))
    }
}
