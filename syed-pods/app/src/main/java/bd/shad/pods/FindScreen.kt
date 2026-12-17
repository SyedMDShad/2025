package bd.shad.pods

import androidx.compose.foundation.verticalScroll
import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.pow
import kotlin.math.roundToInt

/** Rough distance in metres from the signal strength. Walls and bodies change it a lot, so it is only a guide. */
fun metres(rssi: Int): Double = 10.0.pow((-59.0 - rssi) / 22.0)

fun closeness(rssi: Int): Pair<String, Float> = when {
    rssi == 0 -> "Searching…" to 0f
    rssi >= -55 -> "Very close" to 1f
    rssi >= -65 -> "Close" to 0.75f
    rssi >= -75 -> "Near" to 0.5f
    rssi >= -85 -> "Far" to 0.28f
    else -> "Very far" to 0.12f
}

@Composable
fun FindScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val s by PodsHub.state.collectAsState()
    DisposableEffect(Unit) {
        PodsService.instance?.setFinding(true)
        onDispose { PodsService.instance?.setFinding(false); Media.stopTone() }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    val fresh = s.demo || now - s.nearbySeen < 12_000

    Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState())
        .statusBarsPadding().padding(horizontal = 16.dp).padding(bottom = 40.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(P.track).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = P.text)
            }
        }
        BigTitle("Find my AirPods", s.deviceName.ifBlank { s.model })

        Pane {
            val (word, heat) = if (fresh) closeness(s.rssi) else "Searching…" to 0f
            Radar(heat, fresh)
            Spacer(Modifier.height(12.dp))
            Text(word, color = P.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            val sub = if (fresh) "About ${metres(s.rssi).let { if (it < 1) "1" else if (it < 10) "%.0f".format(it) else ((it / 5).roundToInt() * 5).toString() }} m away · signal ${s.rssi} dBm"
                else if (s.nearbySeen > 0) "Not heard for ${((now - s.nearbySeen) / 1000).let { if (it < 120) "$it s" else "${it / 60} min" }}. Walk around slowly."
                else "Open the case or take the AirPods out so they start broadcasting."
            Small(sub, Modifier.fillMaxWidth(), color = P.sub, center = true)
            Spacer(Modifier.height(8.dp))
            Small("Walk slowly. The circle grows and turns warm as you get closer. Android has no Apple direction arrow, so this uses signal strength, which walls and bodies weaken.", color = P.faint)
        }
        Spacer(Modifier.height(12.dp))

        Label("Play a sound")
        Pane {
            var playing by remember { mutableIntStateOf(99) }
            val ok = s.connected || s.demo
            Small(if (ok) "Take the AirPods out of your ears first. The sound is loud." else "The sound works only while the AirPods are connected to this phone. If they are in the closed case, open the lid.", color = if (ok) P.sub else P.faint)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(-1 to "Left", 0 to "Both", 1 to "Right").forEach { (side, name) ->
                    if (playing == side) MintButton("■ $name", Modifier.weight(1f)) { Media.stopTone(); playing = 99 }
                    else QuietButton("▶ $name", Modifier.weight(1f)) { if (ok) { Media.tone(ctx, side); playing = side } }
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        Label("Last place seen")
        LastPlace()
    }
}

@Composable
private fun Radar(heat: Float, live: Boolean) {
    val c = P
    val inf = rememberInfiniteTransition(label = "radar")
    val wave by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "wave")
    val h by animateFloatAsState(heat, tween(700), label = "heat")
    val cold = Color(0xFF4AA3FF); val warm = Color(0xFFFFB13D); val hot = Color(0xFFFF5A4E)
    val col = if (h < 0.5f) androidx.compose.ui.graphics.lerp(cold, warm, h * 2) else androidx.compose.ui.graphics.lerp(warm, hot, (h - 0.5f) * 2)
    Canvas(Modifier.fillMaxWidth().height(230.dp)) {
        val ctr = Offset(size.width / 2, size.height / 2)
        val max = size.height / 2 - 6f
        for (i in 1..4) drawCircle(c.edge, max * i / 4, ctr, style = Stroke(2f))
        if (live) {
            drawCircle(col.copy(alpha = (1f - wave) * 0.45f), max * (0.15f + 0.85f * wave), ctr, style = Stroke(5f))
            val r = max * (0.18f + 0.72f * h)
            drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.85f), col.copy(alpha = 0.12f)), ctr, r), r, ctr)
        }
        drawCircle(if (live) Color.White else c.faint, 9f, ctr)
    }
}

@Composable
private fun LastPlace() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val spot = remember(tick) { Locator.last(ctx) }
    val allowed = remember(tick) { Locator.allowed(ctx) }
    val always = remember(tick) { Locator.always(ctx) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        Locator.capture(ctx, if (PodsHub.state.value.connected) "connected" else "nearby"); tick++
    }
    val askAlways = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val s by PodsHub.state.collectAsState()
    LaunchedEffect(allowed, s.connected, s.nearby) {
        if (allowed && (s.connected || s.nearby)) { Locator.capture(ctx, if (s.connected) "connected" else "nearby"); delay(4000); tick++ }
    }
    Pane {
        if (!allowed) {
            Small("SYED Pods saves your phone's location whenever the AirPods are with it, so you can see where you last had them.")
            Spacer(Modifier.height(10.dp))
            MintButton("Allow location", Modifier.fillMaxWidth()) {
                ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
            return@Pane
        }
        if (spot == null) {
            Small("No place saved yet. It is saved when the AirPods connect, disconnect, and every few minutes while they are near.")
        } else {
            MapTile(spot)
            Spacer(Modifier.height(10.dp))
            val mins = (System.currentTimeMillis() - spot.time) / 60_000
            val ago = if (mins < 1) "just now" else if (mins < 60) "$mins min ago" else if (mins < 1440) "${mins / 60} h ago" else "${mins / 1440} days ago"
            val how = when (spot.kind) { "disconnected" -> "when they disconnected"; "connected" -> "while connected"; else -> "while nearby" }
            Text("Seen $ago, $how", color = P.text, fontWeight = FontWeight.SemiBold)
            Small(java.text.SimpleDateFormat("d MMM, h:mm a", java.util.Locale.US).format(java.util.Date(spot.time)) +
                " · within about ${spot.acc.roundToInt().coerceAtLeast(5)} m", color = P.sub)
            Spacer(Modifier.height(10.dp))
            QuietButton("Open in Maps", Modifier.fillMaxWidth()) {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${spot.lat},${spot.lon}?q=${spot.lat},${spot.lon}(AirPods)"))) }
            }
        }
        if (!always && Build.VERSION.SDK_INT >= 29) {
            Spacer(Modifier.height(10.dp))
            Small("To save the place while the app is closed, set location to “Allow all the time”.", color = P.faint)
            Spacer(Modifier.height(6.dp))
            QuietButton("Allow all the time", Modifier.fillMaxWidth()) { askAlways.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) }
        }
    }
}

@Composable
private fun MapTile(spot: Spot) {
    val (fx, fy) = remember(spot) { Locator.tileXY(spot.lat, spot.lon) }
    val tx = fx.toInt(); val ty = fy.toInt()
    val bmps = remember(spot) { mutableStateMapOf<Pair<Int, Int>, Bitmap>() }
    LaunchedEffect(spot) {
        for (dx in -1..1) for (dy in -1..1) Locator.tile(tx + dx, ty + dy)?.let { bmps[dx to dy] = it }
    }
    val dens = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(18.dp)).background(P.track)) {
        val tilePx = with(dens) { 256.dp.toPx() }
        val wPx = with(dens) { maxWidth.toPx() }; val hPx = with(dens) { maxHeight.toPx() }
        // Place tiles so the saved point sits in the middle of the box.
        val ox = wPx / 2 - ((fx - tx) * tilePx).toFloat()
        val oy = hPx / 2 - ((fy - ty) * tilePx).toFloat()
        bmps.forEach { (k, b) ->
            Image(b.asImageBitmap(), null, contentScale = ContentScale.FillBounds,
                modifier = Modifier.offset { IntOffset((ox + k.first * tilePx).roundToInt(), (oy + k.second * tilePx).roundToInt()) }.size(256.dp))
        }
        if (bmps.isEmpty()) Small("Loading map…", Modifier.align(Alignment.Center), color = P.faint)
        Icon(Icons.Filled.LocationOn, null, tint = Color(0xFFFF5A4E), modifier = Modifier.align(Alignment.Center).offset(y = (-16).dp).size(36.dp))
        Text("© OpenStreetMap", fontSize = 9.sp, color = Color(0xFF333333), modifier = Modifier.align(Alignment.BottomEnd)
            .background(Color(0xCCFFFFFF)).padding(horizontal = 4.dp, vertical = 1.dp))
    }
}
