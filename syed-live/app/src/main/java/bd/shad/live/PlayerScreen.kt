package bd.shad.live

import android.content.res.Configuration
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

/** The video picture itself. */
@OptIn(UnstableApi::class)
@Composable
fun VideoSurface(modifier: Modifier = Modifier, zoom: Boolean = false) {
    val controller = PlayerHub.controller
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                setKeepContentOnPlayerReset(false)
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                keepScreenOn = true
            }
        },
        update = { v ->
            if (v.player !== controller) v.player = controller
            v.resizeMode = if (zoom) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
        },
        onRelease = { it.player = null },
        modifier = modifier.background(Color.Black)
    )
}

@Composable
fun PipVideo() {
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        VideoSurface(Modifier.fillMaxSize())
        if (PlayerHub.buffering) CircularProgressIndicator(color = Cyan, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
    }
}

@Composable
fun TvPlayerScreen(act: MainActivity, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val playing = PlayerHub.now as? Playing.Tv
    var full by rememberSaveable { mutableStateOf(false) }
    var zoom by rememberSaveable { mutableStateOf(false) }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val big = full || landscape

    DisposableEffect(Unit) {
        act.setPlayerShown(true)
        onDispose { act.setPlayerShown(false); act.setFullscreen(false) }
    }
    LaunchedEffect(full) { act.setFullscreen(full) }
    LaunchedEffect(PlayerHub.isPlaying, PlayerHub.videoW, PlayerHub.videoH) { act.updatePip() }
    androidx.activity.compose.BackHandler(enabled = full) { full = false }

    if (playing == null) {
        // Playback was stopped (for example from the notification): go back to the list.
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val c = playing.channel
    val zapList = remember(c.country, Catalog.channels, Store.settings.showOffline) {
        Catalog.channels.filter { it.country == c.country && visible(it) }.ifEmpty { listOf(c) }
    }
    fun zap(step: Int) {
        val i = zapList.indexOfFirst { it.id == c.id }
        val next = zapList[((if (i < 0) 0 else i) + step).mod(zapList.size)]
        PlayerHub.playChannel(ctx, next)
    }

    if (big) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            VideoBox(c, Modifier.fillMaxSize(), zoom, big = true,
                onBack = { if (full) full = false else onBack() }, onFull = { if (full) full = false else act.exitLandscape() },
                onZoom = { zoom = !zoom }, onPip = { act.enterPip() }, onZap = ::zap)
        }
        return
    }

    Column(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (isDark()) 0.25f else 0f))) {
        Box(Modifier.fillMaxWidth().background(Color.Black).statusBarsPadding()) {
            VideoBox(c, Modifier.fillMaxWidth().aspectRatio(16f / 9f), zoom, big = false,
                onBack = onBack, onFull = { full = true }, onZoom = { zoom = !zoom }, onPip = { act.enterPip() }, onZap = ::zap)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 30.dp)) {
            item {
                GlassCard(strong = true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Logo(c.logo, c.name, size = 54.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface)
                            val co = Catalog.country(c.country)
                            Text(listOfNotNull(co?.let { it.flag + " " + it.name }, c.categories.firstOrNull()?.let { Catalog.categoryName(it) })
                                .joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StarButton(Store.isFav(c), { Store.toggleFav(c) },
                            if (Store.isFav(c)) "Remove ${c.name} from favourites" else "Add ${c.name} to favourites")
                    }
                    if (c.streams.size > 1) {
                        Spacer(Modifier.height(14.dp))
                        SmallNote("If the picture stops, try another stream of this channel.")
                        Spacer(Modifier.height(8.dp))
                        ChipRow(c.streams.mapIndexed { i, s ->
                            i.toString() to ("Stream ${i + 1}" + if (s.quality.isNotBlank()) " · ${s.quality}" else "")
                        }, playing.streamIndex.toString()) { PlayerHub.playChannel(ctx, c, it.toInt()) }
                    }
                }
                SectionLabel("More from ${Catalog.countryName(c.country).ifBlank { "this country" }}")
            }
            val more = zapList.filter { it.id != c.id }.take(80)
            itemsIndexed(more, key = { _, it -> it.id }) { i, m -> ChannelRow(m, i == 0, i == more.lastIndex) { PlayerHub.playChannel(ctx, m) } }
        }
    }
}

@Composable
private fun VideoBox(c: Channel, modifier: Modifier, zoom: Boolean, big: Boolean, onBack: () -> Unit, onFull: () -> Unit,
                     onZoom: () -> Unit, onPip: () -> Unit, onZap: (Int) -> Unit) {
    val ctx = LocalContext.current
    var controls by remember { mutableStateOf(true) }
    var touch by remember { mutableIntStateOf(0) }
    LaunchedEffect(controls, touch, PlayerHub.isPlaying) {
        if (controls && PlayerHub.isPlaying) { delay(3500); controls = false }
    }
    Box(modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { controls = !controls; touch++ }) {
        VideoSurface(Modifier.fillMaxSize(), zoom)
        if (PlayerHub.buffering && PlayerHub.error.isEmpty()) {
            CircularProgressIndicator(color = Cyan, strokeWidth = 3.dp, modifier = Modifier.align(Alignment.Center).size(46.dp))
        }
        if (PlayerHub.error.isNotEmpty()) {
            Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.WifiTetheringError, null, tint = Color.White, modifier = Modifier.size(40.dp))
                Spacer(Modifier.height(8.dp))
                Text(PlayerHub.error, color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OverlayPill("Try again") { PlayerHub.retry(ctx) }
                    OverlayPill("Next channel") { onZap(1) }
                }
            }
        }
        AnimatedVisibility(controls && PlayerHub.error.isEmpty(), enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent,
                Color.Transparent, Color.Black.copy(alpha = 0.6f))))) {
                Row(Modifier.fillMaxWidth().padding(if (big) 18.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircleIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack, size = 40.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(c.name, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    LiveBadge()
                }
                Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (big) 40.dp else 26.dp)) {
                    CircleIcon(Icons.Filled.SkipPrevious, "Previous channel", { onZap(-1); touch++ }, size = 46.dp)
                    CircleIcon(if (PlayerHub.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        if (PlayerHub.isPlaying) "Pause" else "Play", { PlayerHub.toggle(); touch++ }, size = 62.dp,
                        bg = Cyan.copy(alpha = 0.9f), tint = InkOnAccent)
                    CircleIcon(Icons.Filled.SkipNext, "Next channel", { onZap(1); touch++ }, size = 46.dp)
                }
                Row(Modifier.align(Alignment.BottomEnd).padding(if (big) 18.dp else 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircleIcon(if (zoom) Icons.Filled.FitScreen else Icons.Filled.AspectRatio, if (zoom) "Fit picture" else "Fill screen",
                        { onZoom(); touch++ }, size = 40.dp)
                    CircleIcon(Icons.Filled.PictureInPictureAlt, "Small window", onPip, size = 40.dp)
                    CircleIcon(if (big) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen, if (big) "Exit full screen" else "Full screen",
                        { onFull(); touch++ }, size = 40.dp)
                }
            }
        }
    }
}

@Composable
private fun OverlayPill(text: String, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f)).clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(text, color = Color.White, fontWeight = FontWeight.SemiBold)
    }
}
