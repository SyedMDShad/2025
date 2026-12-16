package bd.shad.launcher

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.Bundle
import android.os.UserHandle
import android.util.SizeF
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil

const val HOST_ID = 4417

class WidgetHost(ctx: Context) : AppWidgetHost(ctx, HOST_ID)

object WidgetTools {
    fun manager(ctx: Context): AppWidgetManager = AppWidgetManager.getInstance(ctx)

    fun allProviders(ctx: Context): List<AppWidgetProviderInfo> {
        val m = manager(ctx)
        val la = ctx.getSystemService(android.content.pm.LauncherApps::class.java)
        val users: List<UserHandle> = runCatching { la.profiles }.getOrDefault(listOf(android.os.Process.myUserHandle()))
        return users.flatMap { u -> runCatching { m.getInstalledProvidersForProfile(u) }.getOrDefault(emptyList()) }
    }

    fun findProvider(ctx: Context, provider: String, userSerial: Long): AppWidgetProviderInfo? {
        val cn = ComponentName.unflattenFromString(provider) ?: return null
        val user = L.apps.userOf(userSerial)
        return allProviders(ctx).firstOrNull { it.provider == cn && (user == null || it.profile == user) }
    }

    /** How many grid cells a widget should take. */
    fun spanFor(ctx: Context, info: AppWidgetProviderInfo, cols: Int, rows: Int, cellWdp: Float, cellHdp: Float): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= 31 && info.targetCellWidth > 0 && info.targetCellHeight > 0)
            return info.targetCellWidth.coerceIn(1, cols) to info.targetCellHeight.coerceIn(1, rows)
        val d = ctx.resources.displayMetrics.density
        val w = ceil((info.minWidth / d + 8f) / cellWdp).toInt()
        val h = ceil((info.minHeight / d + 8f) / cellHdp).toInt()
        return w.coerceIn(1, cols) to h.coerceIn(1, rows)
    }

    fun label(ctx: Context, info: AppWidgetProviderInfo): String =
        runCatching { info.loadLabel(ctx.packageManager) }.getOrNull()?.toString() ?: info.provider.className.substringAfterLast('.')

    fun appLabel(ctx: Context, info: AppWidgetProviderInfo): String {
        val key = L.apps.apps.firstOrNull { it.pkg == info.provider.packageName }?.label
        return key ?: runCatching {
            ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(info.provider.packageName, 0)).toString()
        }.getOrDefault(info.provider.packageName)
    }

    fun preview(ctx: Context, info: AppWidgetProviderInfo): ImageBitmap? = runCatching {
        val dpi = ctx.resources.displayMetrics.densityDpi
        val d = info.loadPreviewImage(ctx, dpi) ?: info.loadIcon(ctx, dpi) ?: return null
        val iw = d.intrinsicWidth.takeIf { it > 0 } ?: 300
        val ih = d.intrinsicHeight.takeIf { it > 0 } ?: 300
        val scale = (520f / maxOf(iw, ih)).coerceAtMost(1f)
        val w = (iw * scale).toInt().coerceAtLeast(1); val h = (ih * scale).toInt().coerceAtLeast(1)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); d.setBounds(0, 0, w, h); d.draw(c)
        b.asImageBitmap()
    }.getOrNull()

    fun sizeOptions(info: AppWidgetProviderInfo?, cols: Int, rows: Int): List<Pair<Int, Int>> {
        val all = listOf(1 to 1, 2 to 1, 2 to 2, 3 to 2, 4 to 1, 4 to 2, 4 to 3, 4 to 4, 5 to 2, 5 to 3, 6 to 2, 6 to 4)
        val mode = info?.resizeMode ?: (AppWidgetProviderInfo.RESIZE_BOTH)
        if (mode == AppWidgetProviderInfo.RESIZE_NONE) return emptyList()
        return all.filter { (w, h) -> w <= cols && h <= rows }
    }
}

/** Shows a real Android widget. Size is passed on so the widget can lay itself out. */
@Composable
fun AndroidWidget(item: WidgetItem, width: Dp, height: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val info = remember(item.widgetId, L.apps.version) {
        if (item.widgetId < 0) null else runCatching { WidgetTools.manager(ctx).getAppWidgetInfo(item.widgetId) }.getOrNull()
    }
    if (info == null) {
        WidgetPlaceholder(item, modifier)
        return
    }
    var lastSize by remember { mutableStateOf(0f to 0f) }
    AndroidView(
        factory = { c ->
            val v: AppWidgetHostView = L.widgetHost.createView(c, item.widgetId, info)
            v.setPadding(0, 0, 0, 0)
            v.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            v
        },
        update = { v ->
            val w = width.value; val h = height.value
            if (lastSize != w to h) {
                lastSize = w to h
                runCatching {
                    if (Build.VERSION.SDK_INT >= 31) v.updateAppWidgetSize(Bundle(), listOf(SizeF(w, h)))
                    else @Suppress("DEPRECATION") v.updateAppWidgetSize(null, w.toInt(), h.toInt(), w.toInt(), h.toInt())
                }
            }
        },
        modifier = modifier.fillMaxSize()
    )
}

@Composable
private fun WidgetPlaceholder(item: WidgetItem, modifier: Modifier) {
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(26.dp)
    val name = remember(item.provider) {
        ComponentName.unflattenFromString(item.provider)?.packageName?.let { p ->
            L.apps.apps.firstOrNull { it.pkg == p }?.label ?: p.substringAfterLast('.')
        } ?: "Widget"
    }
    val canRestore = remember(item.provider, L.apps.version) { WidgetTools.findProvider(ctx, item.provider, item.userSerial) != null }
    Column(
        modifier.fillMaxSize().clip(shape).background(Glass.homeFill).border(1.dp, Glass.homeEdge, shape).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(if (canRestore) Icons.Filled.Refresh else Icons.Filled.Widgets, null, tint = Color.White, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(6.dp))
        Text(name, color = Color.White, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (canRestore) "Tap to add this widget again" else "This widget's app is not installed",
            color = Color.White.copy(alpha = 0.8f), style = TextStyle(fontSize = 12.sp), maxLines = 2)
    }
}

/** The widget gallery: the built-in SYED Clock first, then every app's widgets. */
@Composable
fun WidgetPicker(cellWdp: Float, cellHdp: Float, onPick: (AppWidgetProviderInfo?) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var groups by remember { mutableStateOf<List<Pair<String, List<AppWidgetProviderInfo>>>?>(null) }
    var q by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        groups = withContext(Dispatchers.IO) {
            WidgetTools.allProviders(ctx).groupBy { WidgetTools.appLabel(ctx, it) }.toList().sortedBy { it.first.lowercase() }
        }
    }
    val sheet = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).clickable(interactionSource = null, indication = null, onClick = onClose)) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.9f).align(Alignment.BottomCenter).clip(sheet)
                .background(if (isDark()) Color(0xFF1B1D22).copy(alpha = 0.97f) else Color(0xFFF4F3F8).copy(alpha = 0.98f))
                .border(1.dp, Glass.edge(), sheet)
                .clickable(interactionSource = null, indication = null) {}
                .padding(horizontal = 18.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 5.dp).clip(RoundedCornerShape(3.dp)).background(Color.Gray.copy(alpha = 0.4f)))
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Widgets", style = androidx.compose.material3.MaterialTheme.typography.headlineMedium, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                GlassCircleButton(Icons.Filled.Close, "Close", onClose, size = 40.dp)
            }
            SearchPill(q, { q = it }, "Search widgets")
            Spacer(Modifier.height(12.dp))
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
                if (q.isBlank() || "syed clock date hijri".contains(q.lowercase())) item("clock") {
                    WidgetCard("SYED Clock", "Time, date and Hijri date · 4 × 2", null, builtIn = true) { onPick(null) }
                }
                val g = groups
                if (g == null) item("loading") { SmallNote("Loading widgets…", Modifier.padding(16.dp)) }
                else {
                    val shown = g.mapNotNull { (app, list) ->
                        val f = if (q.isBlank() || app.contains(q, true)) list else list.filter { WidgetTools.label(ctx, it).contains(q, true) }
                        if (f.isEmpty()) null else app to f
                    }
                    shown.forEach { (app, list) ->
                        item("h_$app") { SectionLabel(app) }
                        items(list, key = { it.provider.flattenToString() + it.profile.hashCode() }) { info ->
                            val (w, h) = WidgetTools.spanFor(ctx, info, L.prefs.cols, L.prefs.rows, cellWdp, cellHdp)
                            WidgetCard(WidgetTools.label(ctx, info), "$w × $h", info) { onPick(info) }
                        }
                    }
                    if (shown.isEmpty()) item("none") { SmallNote("No widgets match.", Modifier.padding(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun WidgetCard(title: String, note: String, info: AppWidgetProviderInfo?, builtIn: Boolean = false, onAdd: () -> Unit) {
    val ctx = LocalContext.current
    val preview by produceState<ImageBitmap?>(null, info) {
        value = if (info == null) null else withContext(Dispatchers.IO) { WidgetTools.preview(ctx, info) }
    }
    GlassCard(Modifier.padding(bottom = 12.dp), padding = 14.dp, strong = true, onClick = onAdd) {
        Box(Modifier.fillMaxWidth().heightIn(min = 90.dp, max = 190.dp), contentAlignment = Alignment.Center) {
            if (builtIn) ClockFace(Modifier.fillMaxWidth().height(150.dp), preview = true)
            else preview?.let { Image(it, title, Modifier.fillMaxWidth().heightIn(max = 180.dp), contentScale = ContentScale.Fit) }
                ?: Icon(Icons.Filled.Widgets, null, tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface, maxLines = 2)
                SmallNote(note)
            }
            Box(Modifier.clip(RoundedCornerShape(50)).background(HoloBrushH).border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(50))
                .clickable(onClick = onAdd).padding(horizontal = 14.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Add, null, tint = HoloInk, modifier = Modifier.size(18.dp))
                    Text("Add", color = HoloInk, style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun SearchPill(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, onHome: Boolean = false, focus: FocusRequester? = null) {
    val shape = RoundedCornerShape(14.dp)
    val textColor = if (onHome) Color.White else androidx.compose.material3.MaterialTheme.colorScheme.onSurface
    val hintColor = if (onHome) Color.White.copy(alpha = 0.75f) else androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier.fillMaxWidth().height(46.dp).clip(shape)
            .background(if (onHome) Glass.homeFill else androidx.compose.material3.MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
            .then(if (onHome) Modifier.border(1.dp, Glass.homeEdge, shape) else Modifier)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Search, null, tint = hintColor, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = hintColor, style = TextStyle(fontSize = 16.sp))
            BasicTextField(
                value, onChange, singleLine = true,
                textStyle = TextStyle(fontSize = 16.sp, color = textColor),
                cursorBrush = SolidColor(textColor),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint }
                    .then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
            )
        }
        if (value.isNotEmpty()) {
            Icon(Icons.Filled.Close, "Clear", tint = hintColor, modifier = Modifier.size(20.dp).clip(RoundedCornerShape(50)).clickable { onChange("") })
        }
    }
}
