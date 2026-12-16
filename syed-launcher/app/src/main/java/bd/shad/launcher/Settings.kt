package bd.shad.launcher

import android.app.WallpaperManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import kotlin.math.roundToInt

/** SYED Launcher's own icon in the app drawer: settings, wallpaper, backup and update. */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        L.init(this)
        val start = intent.getStringExtra(EXTRA_PAGE) ?: "main"
        setContent {
            LauncherTheme(L.prefs.themeMode) {
                Box(Modifier.fillMaxSize()) {
                    PearlBackground()
                    SettingsRoot(start) { finish() }
                }
            }
        }
    }

    companion object { const val EXTRA_PAGE = "page" }
}

@Composable
private fun SettingsRoot(start: String, onExit: () -> Unit) {
    var stack by remember { mutableStateOf(if (start == "main") listOf("main") else listOf("main", start)) }
    val page = stack.last()
    fun open(p: String) { stack = stack + p }
    fun back() { if (stack.size > 1) stack = stack.dropLast(1) else onExit() }
    BackHandler { back() }
    val update = remember { UpdateState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { update.check(scope, manual = false) }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
    ) {
        when (page) {
            "layout" -> LayoutPage(::back)
            "icons" -> IconsPage(::back)
            "wallpaper" -> WallpaperPage(::back)
            "hidden" -> HiddenPage(::back)
            "gestures" -> GesturesPage(::back)
            "backup" -> BackupPage(::back)
            else -> MainPage(update, ::open)
        }
        Spacer(Modifier.height(40.dp))
    }
}

private fun isDefaultHome(ctx: Context): Boolean {
    val rm = ctx.getSystemService(RoleManager::class.java)
    if (rm != null && runCatching { rm.isRoleAvailable(RoleManager.ROLE_HOME) }.getOrDefault(false))
        return runCatching { rm.isRoleHeld(RoleManager.ROLE_HOME) }.getOrDefault(false)
    val r = ctx.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
    return r?.activityInfo?.packageName == ctx.packageName
}

private fun currentHomeName(ctx: Context): String {
    val pm = ctx.packageManager
    val r = pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
    val pkg = r?.activityInfo?.packageName ?: return "your phone's Home app"
    if (pkg == "android") return "not chosen yet"
    return runCatching { r.loadLabel(pm).toString() }.getOrDefault(pkg)
}

@Composable
private fun MainPage(update: UpdateState, open: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var isHome by remember { mutableStateOf(isDefaultHome(ctx)) }
    var homeName by remember { mutableStateOf(currentHomeName(ctx)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { isHome = isDefaultHome(ctx); homeName = currentHomeName(ctx) } }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val askRole = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isHome = isDefaultHome(ctx); homeName = currentHomeName(ctx)
    }

    LargeTitle("Settings", "SYED Launcher")

    GlassCard(strong = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(if (isHome) Icons.Filled.CheckCircle else Icons.Filled.Home)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(if (isHome) "SYED Launcher is your Home app" else "Not your Home app yet", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                SmallNote(if (isHome) "Press the Home button any time to come back here." else "Your Home app now: $homeName. SYED Launcher never switches by itself.")
            }
        }
        Spacer(Modifier.height(14.dp))
        if (!isHome) {
            PrimaryButton("Make SYED Launcher my Home app", {
                val rm = ctx.getSystemService(RoleManager::class.java)
                val ok = runCatching {
                    if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) { askRole.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME)); true } else false
                }.getOrDefault(false)
                if (!ok) openHomeSettings(ctx)
            }, Modifier.fillMaxWidth(), icon = Icons.Filled.Home)
            Spacer(Modifier.height(10.dp))
            GhostButton("Try the Home Screen first", { ctx.startActivity(Intent(ctx, HomeActivity::class.java)) }, Modifier.fillMaxWidth(), icon = Icons.Filled.Visibility)
        } else {
            GhostButton("Open Home app settings", { openHomeSettings(ctx) }, Modifier.fillMaxWidth(), icon = Icons.Filled.Settings)
        }
        Spacer(Modifier.height(12.dp))
        SmallNote("To switch back any time: phone Settings › Apps › Choose default apps › Home app, then pick One UI Home (or your old Home app).")
    }

    SectionLabel("Home Screen")
    GlassCard {
        SettingRow(Icons.Filled.GridView, "Layout", "${L.prefs.cols} × ${L.prefs.rows} grid, dock of ${L.prefs.dockSize}", onClick = { open("layout") })
        SoftDivider()
        SettingRow(Icons.Filled.AutoAwesome, "App icons", IconStyleNames.getOrElse(L.prefs.iconStyle) { "Glass" } + if (L.prefs.iconPack.isNotBlank()) " + icon pack" else "", onClick = { open("icons") })
        SoftDivider()
        SettingRow(Icons.Filled.Wallpaper, "Wallpaper", "Photos, built-in, or your phone's picker", onClick = { open("wallpaper") })
        SoftDivider()
        SettingRow(Icons.Filled.Swipe, "Gestures and look", if (L.prefs.swipeDown == 1) "Swipe down opens notifications" else "Swipe down opens search", onClick = { open("gestures") })
        SoftDivider()
        SettingRow(Icons.Filled.VisibilityOff, "Hidden apps", if (L.prefs.hidden.isEmpty()) "None" else "${L.prefs.hidden.size} hidden", onClick = { open("hidden") })
        SoftDivider()
        SettingRow(Icons.Filled.Restore, "Backup and restore", "Your layout is also saved every day", onClick = { open("backup") })
    }

    SectionLabel("App update")
    GlassCard {
        SettingRow(Icons.Filled.SystemUpdate, "SYED Launcher", "Version ${BuildConfig.VERSION_NAME}")
        Spacer(Modifier.height(6.dp))
        val nr = update.newRelease
        when {
            update.progress >= 0f -> {
                LinearProgressIndicator(progress = { update.progress }, modifier = Modifier.fillMaxWidth(), color = Steel)
                SmallNote("Downloading… ${(update.progress * 100).toInt()}%", Modifier.padding(top = 6.dp))
            }
            nr != null -> PrimaryButton("Install version 1.0.${nr.build}", { update.install(ctx, scope) }, Modifier.fillMaxWidth(), icon = Icons.Filled.Download)
            else -> GhostButton(if (update.busy) "Checking…" else "Check for update", { update.check(scope, manual = true) }, Modifier.fillMaxWidth(), icon = Icons.Filled.Refresh)
        }
        if (update.msg.isNotBlank()) SmallNote(update.msg, Modifier.padding(top = 8.dp))
        SmallNote("Updates install over this version. Your Home Screen, folders and settings stay.", Modifier.padding(top = 8.dp))
    }

    Spacer(Modifier.height(26.dp))
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Developed by Syed MD Shad", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
        Text("Shad.Linux@Gmail.Com", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("+8801756684429", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun openHomeSettings(ctx: Context) {
    val ok = runCatching { ctx.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }.isSuccess
    if (!ok) runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
        .onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_SETTINGS)) } }
}

@Composable
private fun LayoutPage(back: () -> Unit) {
    val p = L.prefs
    PageHeader("Layout", "Grid, icon size and dock", back)
    fun setGrid(c: Int, r: Int) {
        p.setGrid(c, r)
        L.layout?.let { L.replaceLayout(Ops.reflow(it, c, r)) }
    }
    GlassCard {
        Text("Columns", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        val cols = listOf(4, 5, 6)
        Segmented(cols.map { "$it" }, cols.indexOf(p.cols).coerceAtLeast(0), { setGrid(cols[it], p.rows) })
        Spacer(Modifier.height(16.dp))
        Text("Rows", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        val rows = listOf(5, 6, 7)
        Segmented(rows.map { "$it" }, rows.indexOf(p.rows).coerceAtLeast(0), { setGrid(p.cols, rows[it]) })
        SmallNote("Anything that no longer fits moves to the next free spot or a new page.", Modifier.padding(top = 10.dp))
    }
    Spacer(Modifier.height(14.dp))
    GlassCard {
        Text("Icon size  ${(p.iconScale * 100).roundToInt()}%", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Slider(p.iconScale, { p.setIconScale((it * 20).roundToInt() / 20f) }, valueRange = 0.75f..1.25f, steps = 9,
            colors = SliderDefaults.colors(thumbColor = Steel, activeTrackColor = Color(0xFF8E7FD0)))
        SoftDivider()
        SettingRow(Icons.Filled.TextFields, "Show app names", trailing = { GlassSwitch(p.showLabels) { p.setShowLabels(it) } })
        SoftDivider()
        SettingRow(Icons.Filled.AddToHomeScreen, "Add new apps to Home Screen", "Off: new apps only go to the App Library",
            trailing = { GlassSwitch(p.addNewApps) { p.setAddNewApps(it) } })
    }
    Spacer(Modifier.height(14.dp))
    GlassCard {
        Text("Dock", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        val sizes = listOf(4, 5)
        Segmented(sizes.map { "$it apps" }, sizes.indexOf(p.dockSize).coerceAtLeast(0), { i ->
            val n = sizes[i]
            p.setDockSize(n)
            L.update { l ->
                if (l.dock.size <= n) l else {
                    var out = l.copy(dock = l.dock.take(n))
                    l.dock.drop(n).forEach { item -> out = Ops.addToPage(out, 0, item, 1, 1, p.cols, p.rows) }
                    out
                }
            }
        })
    }
}

@Composable
private fun IconsPage(back: () -> Unit) {
    val ctx = LocalContext.current
    val p = L.prefs
    PageHeader("App icons", "One look for every app", back)
    val sample = remember { suggestions(L.apps.apps, 4) }
    GlassCard {
        IconStyleNames.forEachIndexed { i, name ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(if (p.iconStyle == i) Color(0xFF8E7FD0).copy(alpha = 0.16f) else Color.Transparent)
                    .clickable { p.setIconStyle(i); L.icons.invalidate() }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    SmallNote(IconStyleNotes.getOrElse(i) { "" })
                }
                if (p.iconStyle == i) Icon(Icons.Filled.CheckCircle, null, tint = Color(0xFF8E7FD0))
            }
            if (i < IconStyleNames.size - 1) Spacer(Modifier.height(4.dp))
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(TitaniumBrush).padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                sample.forEach { AppIcon(it, 54.dp) }
            }
        }
    }
    SectionLabel("Icon packs")
    val packs = remember { IconPacks.installed(ctx) }
    GlassCard {
        Row(Modifier.fillMaxWidth().clickable { p.setIconPack(""); L.icons.invalidate() }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("No icon pack", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            if (p.iconPack.isBlank()) Icon(Icons.Filled.CheckCircle, null, tint = Color(0xFF8E7FD0))
        }
        packs.forEach { pk ->
            SoftDivider()
            Row(Modifier.fillMaxWidth().clickable { p.setIconPack(pk.pkg); L.icons.invalidate() }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(pk.label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                if (p.iconPack == pk.pkg) Icon(Icons.Filled.CheckCircle, null, tint = Color(0xFF8E7FD0))
            }
        }
        SmallNote(if (packs.isEmpty()) "No icon packs installed. Install one from Play Store (any pack for Nova, ADW, Apex or GO Launcher works) and it shows here."
        else "Apps the pack doesn't cover keep the style above.", Modifier.padding(top = 8.dp))
    }
}

val IconStyleNotes = listOf(
    "Clear glass tile with a soft shine",
    "Frosted tile with white glyphs (needs themed icons)",
    "Smooth squircle, no effects",
    "Each app's own icon, unchanged"
)

// ---------- Wallpaper ----------

data class BuiltInWall(val name: String, val base: List<Int>, val blobs: List<Pair<Int, Pair<Float, Float>>>)

val BuiltInWalls = listOf(
    BuiltInWall("Titanium Pearl", listOf(0xFFD9DCE2.toInt(), 0xFF8E96A1.toInt(), 0xFF3B424B.toInt()),
        listOf(0xFFFFCDB6.toInt() to (0.1f to 0.15f), 0xFFD9CCFF.toInt() to (0.95f to 0.45f), 0xFFBDF2EA.toInt() to (0.2f to 0.9f))),
    BuiltInWall("Graphite Night", listOf(0xFF2A2F37.toInt(), 0xFF15181D.toInt(), 0xFF07080A.toInt()),
        listOf(0xFF5D5478.toInt() to (0.85f to 0.2f), 0xFF2F5A57.toInt() to (0.1f to 0.75f), 0xFF6B4A42.toInt() to (0.8f to 0.95f))),
    BuiltInWall("Holo Dawn", listOf(0xFFFFE3D6.toInt(), 0xFFE5DCFF.toInt(), 0xFFCFF5EF.toInt()),
        listOf(0xFFFFB79A.toInt() to (0.05f to 0.1f), 0xFFB8A6FF.toInt() to (0.9f to 0.5f), 0xFF8FE3D6.toInt() to (0.3f to 0.95f))),
    BuiltInWall("Deep Lagoon", listOf(0xFF0F2B33.toInt(), 0xFF0B1A22.toInt(), 0xFF050B10.toInt()),
        listOf(0xFF2E7D7A.toInt() to (0.2f to 0.25f), 0xFF3A4F8C.toInt() to (0.9f to 0.6f), 0xFF1D3B4A.toInt() to (0.3f to 0.95f))),
    BuiltInWall("Desert Silk", listOf(0xFFF3E2CF.toInt(), 0xFFD9B99B.toInt(), 0xFF8C6A52.toInt()),
        listOf(0xFFFFE9D6.toInt() to (0.15f to 0.2f), 0xFFC98F6E.toInt() to (0.85f to 0.7f), 0xFFE7CFF0.toInt() to (0.9f to 0.1f))),
    BuiltInWall("Midnight Iris", listOf(0xFF1B1530.toInt(), 0xFF0F0D1C.toInt(), 0xFF05040A.toInt()),
        listOf(0xFF6D4FD1.toInt() to (0.15f to 0.2f), 0xFFD15F8A.toInt() to (0.9f to 0.55f), 0xFF3C7BD1.toInt() to (0.25f to 0.9f)))
)

fun renderWall(w: BuiltInWall, width: Int, height: Int): Bitmap {
    val b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(b)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = LinearGradient(0f, 0f, width * 0.3f, height.toFloat(), w.base.toIntArray(), null, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
    val r = maxOf(width, height) * 0.55f
    w.blobs.forEach { (color, pos) ->
        val cx = width * pos.first; val cy = height * pos.second
        val solid = color and 0x00FFFFFF
        p.shader = RadialGradient(cx, cy, r, intArrayOf(solid or (0xC0 shl 24), solid), null, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r, p)
    }
    // A faint diagonal sheen, like light on brushed metal.
    p.shader = LinearGradient(0f, height * 0.2f, width.toFloat(), height * 0.55f,
        intArrayOf(0x00FFFFFF, 0x22FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
    return b
}

@Composable
private fun WallpaperPage(back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var target by remember { mutableIntStateOf(2) } // 0 home, 1 lock, 2 both
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    fun flags() = when (target) { 0 -> WallpaperManager.FLAG_SYSTEM; 1 -> WallpaperManager.FLAG_LOCK; else -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK }
    fun apply(make: () -> Bitmap?) {
        if (busy) return
        busy = true; msg = "Setting wallpaper…"
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val bmp = make() ?: error("no image")
                    WallpaperManager.getInstance(ctx).setBitmap(bmp, null, true, flags())
                }.isSuccess
            }
            busy = false
            msg = if (ok) "Wallpaper set." else "Could not set this wallpaper."
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) apply { decodeForWallpaper(ctx, uri) }
    }
    PageHeader("Wallpaper", "Home Screen and Lock Screen", back)
    GlassCard {
        Text("Set on", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Segmented(listOf("Home", "Lock", "Both"), target, { target = it })
        Spacer(Modifier.height(14.dp))
        PrimaryButton("Choose a photo", { pick.launch("image/*") }, Modifier.fillMaxWidth(), enabled = !busy, icon = Icons.Filled.Photo)
        Spacer(Modifier.height(10.dp))
        GhostButton("Open the phone's wallpaper picker", {
            runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper")) }
                .onFailure { Toast.makeText(ctx, "No wallpaper picker found", Toast.LENGTH_SHORT).show() }
        }, Modifier.fillMaxWidth(), icon = Icons.Filled.Wallpaper)
        if (msg.isNotBlank()) SmallNote(msg, Modifier.padding(top = 10.dp))
    }
    SectionLabel("SYED wallpapers")
    val dm = ctx.resources.displayMetrics
    val thumbs by produceState<List<ImageBitmap>?>(null) {
        value = withContext(Dispatchers.Default) { BuiltInWalls.map { renderWall(it, 180, 380).asImageBitmap() } }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BuiltInWalls.forEachIndexed { i, w ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(104.dp)) {
                val shape = RoundedCornerShape(20.dp)
                Box(Modifier.size(104.dp, 210.dp).clip(shape).border(1.dp, Glass.edge(), shape).clickable(enabled = !busy) {
                    apply { renderWall(w, dm.widthPixels.coerceAtMost(1600), dm.heightPixels.coerceAtMost(3400)) }
                }) {
                    thumbs?.getOrNull(i)?.let { Image(it, w.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                }
                SmallNote(w.name, Modifier.padding(top = 6.dp))
            }
        }
    }
}

private fun decodeForWallpaper(ctx: Context, uri: Uri): Bitmap? {
    val dm = ctx.resources.displayMetrics
    val maxSide = maxOf(dm.widthPixels, dm.heightPixels) * 2
    return if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
            val s = info.size
            val big = maxOf(s.width, s.height)
            if (big > maxSide) {
                val f = maxSide.toFloat() / big
                d.setTargetSize((s.width * f).toInt().coerceAtLeast(1), (s.height * f).toInt().coerceAtLeast(1))
            }
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) }
    }
}

@Composable
private fun HiddenPage(back: () -> Unit) {
    val p = L.prefs
    PageHeader("Hidden apps", "Not on the Home Screen, App Library or search", back)
    val list = p.hidden.mapNotNull { k -> L.apps.byKey[k]?.let { k to it } }.sortedBy { it.second.label.lowercase() }
    GlassCard {
        if (list.isEmpty()) SmallNote("No hidden apps. Long-press an app in the App Library and choose Hide App.")
        list.forEachIndexed { i, (k, a) ->
            if (i > 0) SoftDivider()
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(a, 40.dp)
                Spacer(Modifier.width(12.dp))
                Text(a.label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                GlassChip("Show", false, { p.setHidden(k, false) })
            }
        }
    }
}

@Composable
private fun GesturesPage(back: () -> Unit) {
    val p = L.prefs
    PageHeader("Gestures and look", "", back)
    GlassCard {
        Text("Swipe down on the Home Screen", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Segmented(listOf("Search", "Notifications"), p.swipeDown, { p.setSwipeDown(it) })
        SmallNote("Swipe up opens the App Library. Long-press empty space to arrange apps.", Modifier.padding(top = 10.dp))
    }
    Spacer(Modifier.height(14.dp))
    GlassCard {
        SettingRow(Icons.Filled.Animation, "Wallpaper moves with pages", trailing = { GlassSwitch(p.parallax) { p.setParallax(it) } })
        SoftDivider()
        SettingRow(Icons.Filled.BlurOn, "Blur behind folders and search", "Turn off if your phone feels slow", trailing = { GlassSwitch(p.blurBehind) { p.setBlurBehind(it) } })
    }
    Spacer(Modifier.height(14.dp))
    GlassCard {
        Text("Menus and settings", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Segmented(listOf("Phone", "Light", "Dark"), p.themeMode, { p.setThemeMode(it) })
    }
    Spacer(Modifier.height(14.dp))
    GlassCard {
        Text("Hijri date on the clock", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        SmallNote(Hijri.today(p.hijriAdjust), Modifier.padding(top = 4.dp, bottom = 8.dp))
        val opts = listOf(-2, -1, 0, 1, 2)
        Segmented(opts.map { if (it > 0) "+$it" else "$it" }, opts.indexOf(p.hijriAdjust).coerceAtLeast(0), { p.setHijriAdjust(opts[it]) })
        SmallNote("Days added to the calculated date. Bangladesh usually needs −1.", Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun BackupPage(back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<JSONObject?>(null) }
    var pendingName by remember { mutableStateOf("") }
    var snaps by remember { mutableStateOf(L.store.snapshots()) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val l = L.layout ?: return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(LayoutStore.fullBackup(l, L.prefs).toString(2).toByteArray()) } }.isSuccess
            }
            msg = if (ok) "Backup saved." else "Could not save the backup."
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val o = withContext(Dispatchers.IO) {
                runCatching { JSONObject(ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }) }.getOrNull()
            }
            if (o == null || (o.optString("app") != "SYED Launcher" && !o.has("pages") && !o.has("layout"))) msg = "This file is not a SYED Launcher backup."
            else { pending = o; pendingName = "this backup file" }
        }
    }
    PageHeader("Backup and restore", "Home Screen, folders, dock and settings", back)
    GlassCard {
        PrimaryButton("Save a backup file", { exporter.launch("SYED-Launcher-backup-${LocalDate.now()}.json") }, Modifier.fillMaxWidth(), icon = Icons.Filled.Upload)
        Spacer(Modifier.height(10.dp))
        GhostButton("Restore from a backup file", { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }, Modifier.fillMaxWidth(), icon = Icons.Filled.Download)
        if (msg.isNotBlank()) SmallNote(msg, Modifier.padding(top = 10.dp))
        SmallNote("Widgets from another phone come back as a tap-to-add spot, because Android ties each widget to one phone.", Modifier.padding(top = 10.dp))
    }
    SectionLabel("Daily copies on this phone")
    GlassCard {
        if (snaps.isEmpty()) SmallNote("The first copy is made today.")
        snaps.forEachIndexed { i, f ->
            if (i > 0) SoftDivider()
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(f.name.removePrefix("layout-").removeSuffix(".json"), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                GlassChip("Restore", false, {
                    val o = runCatching { JSONObject(f.readText()) }.getOrNull()
                    if (o == null) msg = "That copy can't be read." else { pending = o; pendingName = "the copy from " + f.name.removePrefix("layout-").removeSuffix(".json") }
                })
            }
        }
    }
    pending?.let { o ->
        GlassAlert("Restore $pendingName?", "Your current Home Screen and settings are replaced. Today's layout is kept as a daily copy first.", listOf(
            AlertButton("Restore", danger = true) {
                pending = null
                L.layout?.let { cur ->
                    runCatching {
                        L.store.backupDir.mkdirs()
                        File(L.store.backupDir, "layout-${LocalDate.now()}-before-restore.json").writeText(LayoutStore.fullBackup(cur, L.prefs).toString())
                    }
                }
                msg = if (L.restore(o)) "Restored." else "Could not restore this backup."
                snaps = L.store.snapshots()
            },
            AlertButton("Cancel", bold = true) { pending = null }
        )) { pending = null }
    }
}
