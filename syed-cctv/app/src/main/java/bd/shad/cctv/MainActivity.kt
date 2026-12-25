package bd.shad.cctv

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class Page {
    object Home : Page()
    object Add : Page()
    object Settings : Page()
    object Downloads : Page()
    object Notes : Page()
    object Share : Page()
    object AddRemote : Page()
    data class Live(val serial: String, val ch: Int) : Page()
    data class Playback(val serial: String, val ch: Int) : Page()
    data class Edit(val serial: String) : Page()
}

/** How each recorder can be reached right now. */
data class Reach(val ep: Endpoint?, val busy: Boolean, val tried: Boolean = true)

object Nav {
    /** True while the app is on screen. */
    @Volatile var visible = false
    /** Ask for the background permissions once when the app opens, if something is missing. */
    val askKeepAlive = mutableStateOf(false)
    val stack = mutableStateListOf<Page>(Page.Home)
    val reach = mutableStateMapOf<String, Reach>()
    fun go(p: Page) { stack += p }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex) }
    val camsChecked: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())
}

/** Reads the camera list again once per app start, so cameras added or removed on the recorder show up. */
fun refreshCams(serial: String, ep: Endpoint) {
    val site = Store.site(serial) ?: return
    val cams = runCatching { Conn.dvr(site, ep).channels() }.getOrNull() ?: return
    if (cams == site.cams) return
    val known = site.cams.map { it.ch }.toSet()
    val newEmpty = cams.filter { it.ch !in known && it.noVideo }.map { it.ch }
    Store.updateSite(serial) { it.copy(cams = cams, hidden = (it.hidden + newEmpty).filter { h -> cams.any { c -> c.ch == h } }.toSet()) }
}

class MainActivity : ComponentActivity() {
    val update = UpdateState()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Net.init(this); Store.init(this); Downloads.init(this); Notes.init(this)
        Look.init(this)
        bars()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        if (Store.shareOn.value) ShareService.start(this)
        Updater.schedule(this)
        if (Store.shareOn.value && KeepAlive.missing(this).isNotEmpty()) Nav.askKeepAlive.value = true
        if (Downloads.jobs.any { it.state == "wait" } || (Downloads.uploadsWaiting() && Drive.connected(this))) DownloadService.start(this)
        handle(intent)
        setContent { CctvTheme { App(update) } }
    }

    override fun onResume() { super.onResume(); Nav.visible = true }

    /** Status and navigation bar icons that suit the chosen light or dark look. */
    fun bars() {
        val t = android.graphics.Color.TRANSPARENT
        if (Look.dark) enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(t), androidx.activity.SystemBarStyle.dark(t))
        else enableEdgeToEdge(androidx.activity.SystemBarStyle.light(t, t), androidx.activity.SystemBarStyle.light(t, t))
    }
    override fun onPause() { Nav.visible = false; super.onPause() }

    /** Auto update installs only after you leave the app (installing closes it) and when no download is running. */
    override fun onStop() {
        super.onStop()
        val rel = update.newRelease
        if (rel != null && Store.autoUpdate.value && Updater.canInstall(this) && !Updater.busy()) {
            val app = applicationContext
            Thread { runCatching { if (!Nav.visible) Updater.installQuietly(app, rel) } }.start()
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    private fun handle(i: Intent?) {
        if (i?.getBooleanExtra("selftest", false) == true) Thread { SelfTest.run(applicationContext) }.start()
        when (i?.getStringExtra("open")) {
            "downloads" -> { Nav.home(); Nav.go(Page.Downloads) }
            "share" -> { Nav.home(); Nav.go(Page.Settings); Nav.go(Page.Share) }
        }
    }
}

private var navDepth = 1

@Composable
fun App(update: UpdateState) {
    val scope = rememberCoroutineScope()
    val ctx0 = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { update.check(scope, false) }
    var crash by remember { mutableStateOf(CctvApp.lastCrash(ctx0)) }
    crash?.let { c ->
        AlertDialog(onDismissRequest = { CctvApp.clearCrash(ctx0); crash = null }, containerColor = NightHi,
            title = { Text("CCTV closed last time", color = Ink) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    InfoLine("Send this to the developer so it can be fixed.")
                    Gap(8)
                    Text(c, color = InkSoft, fontSize = 10.sp, lineHeight = 13.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                }
            },
            confirmButton = { TextButton(onClick = {
                runCatching { ctx0.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, c), "Send the error").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                CctvApp.clearCrash(ctx0); crash = null
            }) { Text("Send", color = Lime) } },
            dismissButton = { TextButton(onClick = { CctvApp.clearCrash(ctx0); crash = null }) { Text("Close", color = InkSoft) } })
    }
    if (Nav.askKeepAlive.value) KeepAliveFlow { Nav.askKeepAlive.value = false }
    val page = Nav.stack.last()
    BackHandler(enabled = Nav.stack.size > 1) { Nav.back() }
    Box(Modifier.fillMaxSize().background(BackdropBrush)) {
        AnimatedContent(targetState = page, transitionSpec = {
            val fwd = Nav.stack.size >= navDepth.also { navDepth = Nav.stack.size }
            val spec = androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.9f, stiffness = 500f)
            (androidx.compose.animation.slideInHorizontally(spec) { w -> if (fwd) w / 5 else -w / 5 } + fadeIn(androidx.compose.animation.core.tween(180))) togetherWith
                (androidx.compose.animation.slideOutHorizontally(spec) { w -> if (fwd) -w / 8 else w / 8 } + fadeOut(androidx.compose.animation.core.tween(140)))
        }, label = "page") { p ->
            when (p) {
                Page.Home -> HomeScreen(update)
                Page.Add -> AddScreen()
                Page.Settings -> SettingsScreen(update)
                Page.Downloads -> DownloadsScreen()
                Page.Notes -> NotesScreen()
                Page.Share -> ShareScreen()
                Page.AddRemote -> AddRemoteScreen()
                is Page.Live -> LiveScreen(p.serial, p.ch)
                is Page.Playback -> PlaybackScreen(p.serial, p.ch)
                is Page.Edit -> EditScreen(p.serial)
            }
        }
    }
}

/** Keeps [Nav.reach] fresh for every recorder while the home screen is open. */
@Composable
fun ReachWatcher() {
    val ctx = LocalContext.current
    val sites = Store.sites.map { it.serial }
    LaunchedEffect(sites) {
        for (s in sites) launch {
            while (true) {
                val cur = Nav.reach[s]
                val e = cur?.ep
                if (e == null) {
                    Nav.reach[s] = Reach(null, true, cur?.tried ?: false)
                    val ep = withContext(Dispatchers.IO) { runCatching { Conn.resolve(ctx, s) }.getOrNull() }
                    Nav.reach[s] = Reach(ep, false)
                    if (ep != null && Nav.camsChecked.add(s)) launch(Dispatchers.IO) { refreshCams(s, ep) }
                    delay(if (ep == null) 30_000 else 60_000)
                } else {
                    // Check the way still works.
                    val ok = withContext(Dispatchers.IO) {
                        if (e.remote) Remote.endpoint(ctx, s) != null
                        else runCatching { e.factory.createSocket().use { it.connect(java.net.InetSocketAddress(e.host, e.http), 2500) }; true }.getOrDefault(false)
                    }
                    if (!ok) { Conn.forget(s); Nav.reach[s] = Reach(null, false) } else delay(60_000)
                }
            }
        }
    }
}

@Composable
fun HomeScreen(update: UpdateState) {
    ReachWatcher()
    val running = Downloads.jobs.count { it.state == "wait" || it.state == "run" || it.state == "convert" }
    Column(Modifier.fillMaxSize()) {
        TopBar("CCTV", sub = if (Store.sites.isEmpty()) "Your recorders, live" else "${Store.sites.size} recorder${if (Store.sites.size > 1) "s" else ""}" +
            if (running > 0) " · $running downloading" else "") {
            Box {
                val waiting = Notes.pending().size
                RoundIcon(Icons.Rounded.Bookmark, "Saved times", { Nav.go(Page.Notes) }, tint = if (waiting > 0) Amber else Ink)
                if (waiting > 0) Box(Modifier.size(18.dp).clip(CircleShape).background(Amber).align(Alignment.TopEnd), contentAlignment = Alignment.Center) {
                    Text("$waiting", color = Night, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            RoundIcon(Icons.Rounded.CloudDownload, "Downloads", { Nav.go(Page.Downloads) }, tint = if (running > 0) Lime else Ink)
            Box {
                RoundIcon(Icons.Rounded.Settings, "Settings", { Nav.go(Page.Settings) })
                if (update.newRelease != null) Box(Modifier.size(10.dp).clip(CircleShape).background(LiveRed).align(Alignment.TopEnd))
            }
        }
        if (Store.sites.isEmpty()) { EmptyHome(); return@Column }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 100.dp)) {
            for (site in Store.sites.toList()) {
                item(key = "h" + site.serial) { SiteHeader(site) }
                val r = Nav.reach[site.serial]
                val ep = r?.ep
                if (ep == null) {
                    item(key = "o" + site.serial) { OfflineCard(site, r) }
                } else {
                    val rows = site.shownCams().chunked(2)
                    items(rows, key = { row -> site.serial + "_" + row.first().ch + "_" + ep.remote }) { row ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (c in row) CamTile(site, ep, c, Modifier.weight(1f))
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            item(key = "add") {
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Add recorder", Modifier.weight(1f), Icons.Rounded.Add) { Nav.go(Page.Add) }
                }
                Gap(14)
                PhoneCams()
            }
        }
    }
}

/** Opens the part that was the app SYED Cam: a phone as a camera, and watching such phones (bd/shad/cam). */
@Composable
private fun PhoneCams() {
    val ctx = LocalContext.current
    Glass(Modifier.fillMaxWidth(), pad = 8) {
        RowItem(Icons.Rounded.PhoneAndroid, "Phone cameras", "Use a spare phone as a CCTV camera, baby monitor or dashcam, and watch it here", tint = Cyan,
            onClick = { ctx.startActivity(Intent(ctx, bd.shad.cam.MainActivity::class.java)) })
    }
}

@Composable
private fun EmptyHome() {
    Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.Center) {
        Glass(Modifier.fillMaxWidth(), pad = 22) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(SignalBrush), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Wifi, null, tint = Night, modifier = Modifier.size(30.dp))
            }
            Gap(16)
            Text("Add your recorder", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Gap(6)
            InfoLine("At the recorder's place, join its Wi-Fi and the app finds it by itself. From far away, add it through the phone that shares it.")
            Gap(18)
            SignalButton("Find on this Wi-Fi", Modifier.fillMaxWidth(), icon = Icons.Rounded.Wifi) { Nav.go(Page.Add) }
            Gap(10)
            GhostButton("Add from a sharing phone", Modifier.fillMaxWidth(), Icons.Rounded.Link) { Nav.go(Page.AddRemote) }
        }
        Gap(14)
        PhoneCams()
    }
}

@Composable
private fun SiteHeader(site: Site) {
    val r = Nav.reach[site.serial]
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(site.name, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${site.model} · ${site.serial}", color = InkDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        when {
            r == null || (r.busy && r.ep == null) -> Chip("Connecting", Amber)
            r.ep == null -> Chip("Offline", InkDim)
            r.ep.remote -> Chip("Remote", Cyan)
            else -> Chip("On this Wi-Fi", Lime)
        }
    }
}

@Composable
private fun OfflineCard(site: Site, r: Reach?) {
    val ctx = LocalContext.current
    Glass(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        if (r == null || r.busy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), color = Lime, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                InfoLine("Looking for ${site.name}…")
            }
        } else {
            val err = Remote.lastError[site.serial]
            InfoLine(when {
                Store.links.isEmpty() -> "Not on this recorder's Wi-Fi. To watch from far away, pair the phone that shares it (Settings, Remote access)."
                err != null -> err
                else -> "Can't reach it right now. The sharing phone may be off or away from the Wi-Fi."
            })
            Gap(12)
            val scope = rememberCoroutineScope()
            GhostButton("Try again", Modifier.fillMaxWidth(), Icons.Rounded.Refresh) {
                Conn.forget(site.serial)
                Nav.reach[site.serial] = Reach(null, true)
                scope.launch {
                    val ep = withContext(Dispatchers.IO) { runCatching { Conn.resolve(ctx, site.serial) }.getOrNull() }
                    Nav.reach[site.serial] = Reach(ep, false)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CamTile(site: Site, ep: Endpoint, cam: Cam, modifier: Modifier) {
    val snaps = rememberSnaps(site, ep, cam.ch, if (ep.remote) 4000 else 1500)
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    val ok = snaps.bmp != null
    Column(modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape).background(Color(0xFF0B0F1A))
            .combinedClickable(onClick = { Nav.go(Page.Live(site.serial, cam.ch)) }, onLongClick = { menu = true })) {
            SnapView(snaps, Modifier.fillMaxSize())
            if (!ok && snaps.error != null) {
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.VideocamOff, null, tint = InkSoft, modifier = Modifier.size(22.dp))
                    Text(snaps.error ?: "", color = InkSoft, fontSize = 11.sp)
                }
            } else if (!ok) {
                CircularProgressIndicator(Modifier.size(22.dp).align(Alignment.Center), color = Lime, strokeWidth = 2.dp)
            }
            Row(Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(50))
                .background(Color(0x99000000)).padding(horizontal = 7.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(if (ok && snaps.error == null) LiveRed else InkDim))
                Spacer(Modifier.width(4.dp))
                Text("LIVE", color = Ink, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB0000000)))).padding(horizontal = 9.dp, vertical = 6.dp)) {
                Text(site.camName(cam.ch), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    if (menu) CamMenu(site, cam.ch) { menu = false }
}

private fun Modifier.matchParentSizeFix(): Modifier = this.fillMaxSize()

@Composable
fun CamMenu(site: Site, ch: Int, onClose: () -> Unit) {
    var name by remember { mutableStateOf(site.camName(ch)) }
    AlertDialog(onDismissRequest = onClose, containerColor = NightHi,
        title = { Text("Camera ${ch}", color = Ink) },
        text = { Column { Field(name, { name = it }, "Name") } },
        confirmButton = { TextButton(onClick = {
            Store.updateSite(site.serial) { it.copy(names = it.names + (ch to name.trim().ifEmpty { "Camera $ch" })) }; onClose()
        }) { Text("Save", color = Lime) } },
        dismissButton = { TextButton(onClick = {
            Store.updateSite(site.serial) { it.copy(hidden = it.hidden + ch) }; onClose()
        }) { Text("Hide camera", color = InkSoft) } })
}

/** Shared bottom padding for pages. */
val PagePad = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp)

@Composable
fun PageColumn(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().navigationBarsPadding()) { content() }
}
