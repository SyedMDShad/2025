package bd.shad.flash

import android.Manifest
import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Torch.init(this)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            && !Torch.prefs.getBoolean("asked_notif", false)) {
            Torch.prefs.edit().putBoolean("asked_notif", true).apply()
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent {
            val ctx = LocalContext.current
            val p = Look.pal(ctx)
            LaunchedEffect(p.dark) {
                val bar = if (p.dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(bar, bar)
            }
            var page by rememberSaveable { mutableIntStateOf(0) }
            BackHandler(page != 0) { page = 0 }
            val bg by animateColorAsState(p.bg, tween(350), label = "bg")
            Box(Modifier.fillMaxSize().background(bg)) {
                AnimatedContent(page, label = "page", transitionSpec = {
                    if (targetState > initialState) (slideInHorizontally(tween(320)) { it / 3 } + fadeIn(tween(260))) togetherWith (slideOutHorizontally(tween(320)) { -it / 4 } + fadeOut(tween(200)))
                    else (slideInHorizontally(tween(320)) { -it / 3 } + fadeIn(tween(260))) togetherWith (slideOutHorizontally(tween(320)) { it / 4 } + fadeOut(tween(200)))
                }) { pg ->
                    if (pg == 0) Home(p) { page = 1 } else SettingsPage(p) { page = 0 }
                }
            }
        }
    }
}

@Composable
private fun Header(p: Pal, title: String, action: String, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = p.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
        Chip(p, action, false, side = 16) { click() }
    }
}

@Composable
fun Home(p: Pal, openSettings: () -> Unit) {
    val ctx = LocalContext.current
    val lit by Flash.lit.collectAsStateWithLifecycle()
    val level by Torch.level.collectAsStateWithLifecycle()
    val mode by Flash.mode.collectAsStateWithLifecycle()
    val offAt by Flash.offAt.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var timer by remember { mutableIntStateOf(Flash.timerMin) }
    var hz by remember { mutableIntStateOf(Flash.strobeHz) }
    LaunchedEffect(offAt) { while (offAt > 0) { now = SystemClock.elapsedRealtime(); delay(500) } }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).systemBarsPadding().padding(horizontal = 18.dp)
    ) {
        Header(p, "Flashlight", "Settings", openSettings)

        if (Look.style == Look.DASH) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat(p, "Brightness", "${Torch.percent(level)}%", Modifier.weight(1f))
                Stat(p, "Mode", mode.title, Modifier.weight(1f))
                Stat(p, "Auto off", if (timer == 0) "Off" else "$timer min", Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
        }

        Card(p) {
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                PowerButton(p, lit) {
                    if (lit) Flash.off(ctx) else Flash.on(ctx, mode)
                }
            }
            val left = if (offAt > 0) ((offAt - now + 999) / 1000).coerceAtLeast(0L) else -1L
            Text(
                when {
                    !Torch.hasFlash -> "No flashlight found on this phone."
                    lit && left >= 0 -> "On. Turns off in ${left / 60}:${"%02d".format(left % 60)}"
                    lit -> "On. Tap to turn off"
                    else -> "Tap to turn on"
                },
                color = p.muted, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(12.dp))

        Card(p, "BRIGHTNESS") {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${Torch.percent(level)}%", color = p.text, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Text(if (Torch.maxLevel > 1) "Level $level of ${Torch.maxLevel}" else "Single level", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 7.dp))
            }
            if (Torch.maxLevel > 1) {
                var drag by remember(level) { mutableFloatStateOf(level.toFloat()) }
                FlashSlider(p, drag, 1f..Torch.maxLevel.toFloat(), if (Torch.maxLevel in 3..20) Torch.maxLevel - 2 else 0) {
                    drag = it; val l = Math.round(it); if (l != Torch.level.value) Torch.setLevel(l)
                }
                val presets = listOf("Low" to 1, "Half" to (Torch.maxLevel + 1) / 2, "High" to (Torch.maxLevel * 3 + 3) / 4, "Max" to Torch.maxLevel).distinctBy { it.second }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { (n, l) -> Chip(p, n, level == l, Modifier.weight(1f)) { Torch.setLevel(l) } }
                }
            } else {
                Text("This phone lets apps use the torch at one brightness only. Screen light below can be dimmed.", color = p.muted, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(12.dp))

        Card(p, "MODE") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mode.entries.forEach { m -> Chip(p, m.title, mode == m, Modifier.weight(1f)) { Flash.pick(ctx, m) } }
            }
            AnimatedVisibility(mode == Mode.STROBE) {
                Column {
                    Spacer(Modifier.height(10.dp))
                    Text("Strobe speed: $hz flashes a second", color = p.muted, fontSize = 13.sp)
                    FlashSlider(p, hz.toFloat(), 1f..15f, 13) { hz = Math.round(it); Flash.setStrobe(hz) }
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        Card(p, "AUTO OFF") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 1, 5, 10, 30).forEach { m -> Chip(p, if (m == 0) "Off" else "${m}m", timer == m, Modifier.weight(1f)) { timer = m; Flash.setTimer(m) } }
            }
        }
        Spacer(Modifier.height(12.dp))

        Card(p, "SCREEN LIGHT") {
            Text("Lights the whole screen in a soft colour. Good for close, wide light like reading or finding things nearby.", color = p.muted, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            BigButton(p, "Open screen light") { ctx.startActivity(Intent(ctx, ScreenLightActivity::class.java)) }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun Stat(p: Pal, name: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(p.small.dp)).background(p.card).padding(12.dp)) {
        Text(name, color = p.muted, fontSize = 12.sp, maxLines = 1)
        Text(value, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun PowerButton(p: Pal, lit: Boolean, click: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "press")
    val glow by animateFloatAsState(if (lit) 1f else 0f, tween(450), label = "glow")
    val pulse = rememberInfiniteTransition(label = "pulse")
    val beat by pulse.animateFloat(0.92f, 1.06f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "beat")
    val face by animateColorAsState(if (lit) p.fill else p.track, tween(350), label = "face")
    val ink by animateColorAsState(if (lit) p.onFill else p.text, tween(350), label = "ink")
    val warm = Color(0xFFFFE9A8)
    Box(Modifier.size(230.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().scale(if (lit) beat else 1f)) {
            drawCircle(Brush.radialGradient(listOf(warm.copy(alpha = 0.55f * glow), Color.Transparent)), radius = size.minDimension / 2)
        }
        Box(
            Modifier.size(170.dp).scale(s).clip(CircleShape).background(face).clickable(src, null) { click() },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(64.dp)) {
                val w = size.width; val h = size.height
                val path = Path().apply {
                    moveTo(w * 0.22f, h * 0.06f); lineTo(w * 0.78f, h * 0.06f); lineTo(w * 0.78f, h * 0.24f); lineTo(w * 0.64f, h * 0.42f)
                    lineTo(w * 0.64f, h * 0.94f); lineTo(w * 0.36f, h * 0.94f); lineTo(w * 0.36f, h * 0.42f); lineTo(w * 0.22f, h * 0.24f); close()
                }
                drawPath(path, ink)
                drawLine(face, Offset(w * 0.5f, h * 0.52f), Offset(w * 0.5f, h * 0.70f), strokeWidth = w * 0.09f)
            }
        }
    }
}

@Composable
fun SettingsPage(p: Pal, back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val up = remember { UpdateState() }
    var keep by remember { mutableStateOf(Torch.keepLevel) }
    LaunchedEffect(Unit) { up.check(scope, false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).systemBarsPadding().padding(horizontal = 18.dp)) {
        Header(p, "Settings", "Done", back)

        Card(p, "STYLE") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Look.styles.forEachIndexed { i, n -> Chip(p, n, Look.style == i, Modifier.weight(1f)) { Look.set(s = i) } }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Look.modes.forEachIndexed { i, n -> Chip(p, n, Look.mode == i, Modifier.weight(1f)) { Look.set(m = i) } }
            }
        }
        Spacer(Modifier.height(12.dp))

        Card(p, "FLASHLIGHT") {
            SwitchRow(p, "Keep my brightness", "If the torch comes on dim while this app's light is on, it goes back to your level.", keep) {
                keep = it; Torch.prefs.edit().putBoolean("keep_level", it).apply()
            }
            Text(if (Torch.maxLevel > 1) "Your phone allows ${Torch.maxLevel} torch levels." else "Your phone allows one torch level for apps.", color = p.muted, fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))

        Card(p, "SIDE BUTTON DOUBLE PRESS") {
            Text("Make a double press of the side button switch the light on and off:", color = p.text, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            listOf(
                "Open the phone's Settings.",
                "Tap Advanced features, then Side button (or Side key).",
                "Tap Double press and turn it on.",
                "Pick SYED Torch as the app to open.",
            ).forEachIndexed { i, s -> Text("${i + 1}. $s", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 2.dp)) }
            Spacer(Modifier.height(6.dp))
            Text("SYED Torch turns the light on at your level, or off, and closes at once.", color = p.muted, fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))

        Card(p, "WIDGET AND PANEL BUTTON") {
            BigButton(p, "Add the big widget") { pin(ctx, FlashWidget::class.java) }
            Spacer(Modifier.height(8.dp))
            BigButton(p, "Add the small round widget", primary = false) { pin(ctx, FlashWidgetSmall::class.java) }
            Spacer(Modifier.height(8.dp))
            BigButton(p, "Add SYED Torch to the quick panel", primary = false) {
                if (Build.VERSION.SDK_INT >= 33) runCatching {
                    ctx.getSystemService(StatusBarManager::class.java).requestAddTileService(
                        ComponentName(ctx, FlashTile::class.java), "SYED Torch", Icon.createWithResource(ctx, R.drawable.ic_tile), ctx.mainExecutor) { }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("You can also pull down the panel, tap the pencil and drag SYED Torch in. Long press it to open this app.", color = p.muted, fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))

        Card(p, "UPDATES") {
            val rel = up.newRelease
            Text(if (rel != null) "Version 1.0.${rel.build} is ready." else "Version ${BuildConfig.VERSION_NAME}", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (up.msg.isNotEmpty()) Text(up.msg, color = p.muted, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            when {
                up.progress >= 0f -> Text("Downloading ${(up.progress * 100).toInt()}%", color = p.muted, fontSize = 14.sp)
                rel != null -> BigButton(p, "Update now") { up.install(ctx, scope) }
                else -> BigButton(p, if (up.busy) "Checking..." else "Check for update", primary = false) { up.check(scope, true) }
            }
            Text("Your settings stay after every update.", color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text("Developed by Syed MD Shad\nShad.Linux@Gmail.Com\n+8801756684429", color = p.muted, fontSize = 12.sp, textAlign = TextAlign.Center, lineHeight = 18.sp, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(28.dp))
    }
}

private fun pin(ctx: android.content.Context, cls: Class<*>) {
    val m = AppWidgetManager.getInstance(ctx)
    if (m.isRequestPinAppWidgetSupported) m.requestPinAppWidget(ComponentName(ctx, cls), null, null)
}
