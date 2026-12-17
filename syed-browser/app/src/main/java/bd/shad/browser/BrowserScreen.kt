package bd.shad.browser

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

val IncognitoBar = Color(0xFF2A1020)

@Composable
fun App(a: MainActivity) {
    val dark = appDark(Browser.prefs.themeMode)
    BrowserTheme(dark) {
        if (Browser.inPip) {
            Box(Modifier.fillMaxSize().background(Color.Black)) { Browser.current?.let { WebArea(it) } }
            return@BrowserTheme
        }
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            val s = Browser.screen
            // The page is taken off screen while another screen is open, so it doesn't use the phone in the background
            // and the screen reader doesn't read the hidden page.
            if (s == Screen.BROWSER) BrowserScreen()
            if (s != Screen.BROWSER) {
                Box(Modifier.fillMaxSize()) {
                    MeshBackground()
                    when (s) {
                        Screen.TABS -> TabsScreen()
                        Screen.BOOKMARKS -> BookmarksScreen()
                        Screen.HISTORY -> HistoryScreen()
                        Screen.DOWNLOADS -> DownloadsScreen()
                        Screen.LOGINS -> LoginsScreen(a)
                        Screen.SETTINGS -> SettingsScreen(a)
                        else -> {}
                    }
                }
                BackHandler { Browser.screen = Screen.BROWSER }
            }
            if (Browser.editing) AddressEditor()
            if (Browser.menu) MenuSheet()
            if (shieldOpen) ShieldSheet()
            if (Browser.mediaSheet) MediaSheet()
            if (splitSheet) SplitSheet()
            Browser.linkMenu?.let { LinkSheet(it) }
            Dialogs()
            if (Browser.fullscreen != null) FullscreenLayer()
        }
    }
}

var shieldOpen by mutableStateOf(false)
var splitSheet by mutableStateOf(false)

fun copyText(ctx: Context, text: String, label: String = "Link") {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Browser.toast("Copied")
}

fun shareText(ctx: Context, text: String) {
    try {
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {}
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrowserScreen() {
    val t = Browser.current
    val ime = WindowInsets.isImeVisible
    BackHandler(enabled = Browser.screen == Screen.BROWSER && !Browser.editing && Browser.fullscreen == null) {
        if (Browser.finding) { Browser.finding = false; t?.webView?.clearMatches(); return@BackHandler }
        if (!Browser.back()) Browser.activity?.moveTaskToBack(true)
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Box(Modifier.weight(1f).fillMaxWidth().statusBarsPadding()) {
            if (Win.panes.isEmpty()) StartPage(t)
            else Workspace { p ->
                Box(Modifier.fillMaxSize()) {
                    WebArea(p)
                    if (p.home) StartPage(p)
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t != null && !t.home && t.media.any { !it.stream } && !t.fillOffer && Browser.saveAsk == null) VideoChip(t)
                if (t != null && t.fillOffer && !t.home) FillBar(t)
                Browser.saveAsk?.let { SaveBar(it) }
                SnackLine()
            }
        }
        if (Browser.finding && t != null) FindBar(t)
        else if (!ime) BottomBar(t)
    }
}

@Composable
fun WebArea(t: Tab?) {
    val v = Browser.viewVersion
    val home = t?.home ?: true
    AndroidView(
        factory = { ctx -> FrameLayout(ctx) },
        modifier = Modifier.fillMaxSize(),
        onRelease = { it.removeAllViews() },
        update = { box ->
            v.hashCode(); home.hashCode()
            val wv = if (t == null) null else if (!t.home || t.webView != null || t.pendingUrl != null) Browser.ensureWebView(t) else null
            if (wv == null) { box.removeAllViews(); return@AndroidView }
            if (wv.parent !== box) {
                box.removeAllViews()
                (wv.parent as? ViewGroup)?.removeView(wv)
                box.addView(wv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
        }
    )
}

@Composable
private fun FullscreenLayer() {
    BackHandler { Browser.exitFullscreen() }
    AndroidView(
        factory = { ctx -> FrameLayout(ctx).apply { setBackgroundColor(android.graphics.Color.BLACK) } },
        modifier = Modifier.fillMaxSize(),
        update = { box ->
            val v = Browser.fullscreen ?: return@AndroidView
            if (v.parent !== box) {
                (v.parent as? ViewGroup)?.removeView(v)
                box.removeAllViews()
                box.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
        }
    )
}

// ------------------------------------------------------------------ bottom bar
@Composable
private fun BottomBar(t: Tab?) {
    val incog = t?.incognito == true
    val dark = isDark()
    val barBg = when {
        incog -> Brush.verticalGradient(listOf(Color(0xFF3A1428), IncognitoBar))
        dark -> Brush.verticalGradient(listOf(Color(0xFF2A1520), Color(0xFF160C13)))
        else -> Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFFFF0EC)))
    }
    val ink = if (incog) Color(0xFFFBE8F0) else MaterialTheme.colorScheme.onSurface
    val soft = if (incog) Color(0xFFC0A0AF) else MaterialTheme.colorScheme.onSurfaceVariant
    val capsule = RoundedCornerShape(28.dp)
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 8.dp, end = 8.dp, bottom = 6.dp, top = 2.dp)
        .shadow(22.dp, capsule, ambientColor = Rose.copy(alpha = 0.35f), spotColor = Berry.copy(alpha = 0.35f))
        .clip(capsule).background(barBg).border(1.dp, if (incog) SolidColor(Color.White.copy(alpha = 0.12f)) else Glass.edge(), capsule)) {
        Box(Modifier.fillMaxWidth().height(2.dp).padding(horizontal = 22.dp)) {
            if (t != null && t.loading && !t.home) {
                Box(Modifier.fillMaxWidth(t.progress.coerceIn(5, 100) / 100f).fillMaxHeight().background(AccentBrushH))
            } else Box(Modifier.fillMaxWidth().height(1.dp).background(ink.copy(alpha = 0.08f)))
        }
        // address pill
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val pill = RoundedCornerShape(16.dp)
            Row(
                Modifier.weight(1f).height(46.dp).clip(pill)
                    .background(if (incog) Color.White.copy(alpha = 0.10f) else ink.copy(alpha = if (dark) 0.08f else 0.06f))
                    .clickable { Browser.editing = true }
                    .semantics { contentDescription = "Address bar" },
                verticalAlignment = Alignment.CenterVertically
            ) {
                // shield: ads blocked on this page
                val blocked = t?.blocked ?: 0
                val siteOff = t != null && AdBlock.siteAllowed(t.pageHost)
                Box(
                    Modifier.padding(start = 4.dp).size(40.dp).clip(CircleShape).clickable(enabled = t != null && !t.home) { shieldOpen = true }
                        .semantics { contentDescription = "Ad block" },
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        incog -> Icon(Icons.Filled.VisibilityOff, null, tint = Blush, modifier = Modifier.size(20.dp))
                        !Browser.prefs.adblock || siteOff -> Icon(Icons.Filled.RemoveModerator, null, tint = soft, modifier = Modifier.size(20.dp))
                        else -> Icon(Icons.Filled.Shield, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                    if (blocked > 0 && t?.home == false) {
                        Box(Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 1.dp).clip(RoundedCornerShape(50)).background(AccentBrushH)
                            .padding(horizontal = 4.dp, vertical = 0.dp)) {
                            Text(if (blocked > 99) "99+" else "$blocked", color = OnAccent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                val url = t?.shownUrl ?: ""
                if (url.isNotEmpty()) {
                    Icon(if (url.startsWith("https://")) Icons.Filled.Lock else Icons.Filled.Info, null, tint = soft, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    if (url.isEmpty()) "Search or type web address" else Browser.host(url).ifEmpty { url },
                    color = if (url.isEmpty()) soft else ink, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (url.isEmpty()) FontWeight.Normal else FontWeight.Medium),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                if (t != null && !t.home && t.url.isNotEmpty()) {
                    Box(Modifier.size(42.dp).clip(CircleShape).clickable {
                        val wv = t.webView ?: return@clickable
                        if (t.loading) wv.stopLoading() else wv.reload()
                    }.semantics { contentDescription = if (t.loading) "Stop" else "Reload" }, contentAlignment = Alignment.Center) {
                        Icon(if (t.loading) Icons.Filled.Close else Icons.Filled.Refresh, null, tint = ink, modifier = Modifier.size(20.dp))
                    }
                } else Spacer(Modifier.width(12.dp))
            }
        }
        // buttons
        Row(Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            BarButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", ink, enabled = t != null && (t.canBack || !t.home || t.parent != 0L)) { Browser.back() }
            BarButton(Icons.AutoMirrored.Filled.ArrowForward, "Forward", ink, enabled = t != null && !t.home && t.canForward) { t?.webView?.goForward() }
            BarButton(Icons.Outlined.Home, "Home", ink, enabled = t != null && !t.home) { t?.let { Browser.goHome(it) } }
            Box(Modifier.weight(1f).fillMaxHeight().clickable {
                Browser.current?.let { Browser.capture(it) }
                Browser.tabsIncognito = incog
                Browser.screen = Screen.TABS
            }.semantics { contentDescription = "Tabs" }, contentAlignment = Alignment.Center) {
                val n = Browser.tabs.count { it.incognito == incog }
                Box(Modifier.size(24.dp).border(2.dp, ink, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
                    Text(if (n > 99) ":)" else "$n", color = ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            BarButton(Icons.Filled.MoreHoriz, "Menu", ink) { Browser.menu = true }
        }
    }
}

@Composable
private fun RowScope.BarButton(icon: ImageVector, desc: String, tint: Color, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.weight(1f).fillMaxHeight().clickable(enabled = enabled, onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = if (enabled) tint else tint.copy(alpha = 0.28f), modifier = Modifier.size(24.dp))
    }
}

// ------------------------------------------------------------------ find in page
@Composable
private fun FindBar(t: Tab) {
    var q by remember { mutableStateOf("") }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { fr.requestFocus() }
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).navigationBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        GlassField(q, { q = it; t.webView?.findAllAsync(it) }, "Find in page", Modifier.weight(1f).focusRequester(fr))
        Text(if (q.isEmpty()) "" else if (Browser.findCount == 0) "0/0" else "${Browser.findIndex + 1}/${Browser.findCount}",
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp))
        IconButton(onClick = { t.webView?.findNext(false) }) { Icon(Icons.Filled.KeyboardArrowUp, "Previous match") }
        IconButton(onClick = { t.webView?.findNext(true) }) { Icon(Icons.Filled.KeyboardArrowDown, "Next match") }
        IconButton(onClick = { Browser.finding = false; t.webView?.clearMatches() }) { Icon(Icons.Filled.Close, "Close find") }
    }
}

@Composable
fun GlassField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, leading: ImageVector? = null,
               keyboard: KeyboardOptions = KeyboardOptions.Default, onDone: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(16.dp)
    Row(modifier.height(48.dp).clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) { Icon(leading, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)) }
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            BasicTextField(value, onChange, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), keyboardOptions = keyboard,
                keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }, onGo = { onDone?.invoke() }, onSearch = { onDone?.invoke() }),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint })
        }
    }
}

// ------------------------------------------------------------------ start page
@Composable
private fun StartPage(t: Tab?) {
    val incog = t?.incognito == true
    val ver = Browser.dataVersion
    val marks = remember(ver) { Browser.db.bookmarks().take(8) }
    val top = remember(ver) { if (marks.size >= 4) emptyList() else Browser.db.topSites(8 - marks.size).filter { v -> marks.none { it.url == v.url } } }
    Box(Modifier.fillMaxSize()) {
        if (incog) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF2A1020), Color(0xFF12090E)))))
        else MeshBackground()
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(56.dp))
            if (incog) {
                Bubble(Icons.Filled.VisibilityOff, size = 56.dp, filled = true)
                Spacer(Modifier.height(16.dp))
                Text("Incognito", style = MaterialTheme.typography.headlineMedium, color = Color(0xFFFBE8F0))
                Spacer(Modifier.height(6.dp))
                Text(
                    if (Incognito.separate) "Pages you open here are not saved in history. Cookies and site data are wiped when you close all incognito tabs."
                    else "Pages you open here are not saved in history. This phone's web engine is old, so cookies are shared with normal tabs.",
                    style = MaterialTheme.typography.bodyMedium, color = Color(0xFFC0A0AF)
                )
                Spacer(Modifier.height(24.dp))
            } else {
                Text("SYED Browser", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(18.dp))
            }
            val pill = RoundedCornerShape(20.dp)
            Row(Modifier.fillMaxWidth().height(56.dp).clip(pill)
                .background(if (incog) Color.White.copy(alpha = 0.10f) else Glass.strongFill())
                .border(1.dp, if (incog) SolidColor(Color.White.copy(alpha = 0.12f)) else Glass.edge(), pill)
                .clickable { Browser.editing = true }.padding(horizontal = 18.dp)
                .semantics { contentDescription = "Search box" },
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Search, null, tint = if (incog) Blush else MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text("Search or type web address", color = if (incog) Color(0xFFC0A0AF) else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge)
            }
            if (!incog) {
                Spacer(Modifier.height(16.dp))
                GlassCard(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Bubble(Icons.Filled.Shield, size = 38.dp, filled = true)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (Browser.prefs.adblock) "%,d ads and trackers blocked".format(Browser.prefs.totalBlocked) else "Ad blocking is off",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
                            SmallNote(if (Browser.prefs.adblock) "Pages load faster and follow you less" else "Turn it on in Settings")
                        }
                    }
                }
                if (marks.isNotEmpty()) {
                    SectionLabel("Bookmarks")
                    SiteGrid(marks, t)
                }
                if (top.isNotEmpty()) {
                    SectionLabel("Most visited")
                    SiteGrid(top, t)
                }
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun SiteGrid(items: List<Bookmark>, t: Tab?) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        items.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { b ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { Browser.open(b.url, t) }.padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        LetterTile(b.url, 52)
                        Spacer(Modifier.height(6.dp))
                        Text(b.title.ifBlank { Browser.host(b.url) }, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 4.dp))
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun LetterTile(url: String, sizeDp: Int) {
    val h = Browser.host(url)
    val letter = h.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "•"
    val hues = listOf(Color(0xFFFF4F8B), Color(0xFFE0457B), Color(0xFFC2185B), Color(0xFFFF6F91), Color(0xFFB0306A), Color(0xFFFF8FB8))
    val c = hues[(h.hashCode() and 0x7fffffff) % hues.size]
    Box(Modifier.size(sizeDp.dp).clip(RoundedCornerShape((sizeDp * 0.3f).dp)).background(Brush.linearGradient(listOf(c.copy(alpha = 0.85f), c))),
        contentAlignment = Alignment.Center) {
        Text(letter, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (sizeDp * 0.42f).sp)
    }
}

// ------------------------------------------------------------------ typing an address
@Composable
private fun AddressEditor() {
    val t = Browser.current
    val ctx = LocalContext.current
    val start = t?.shownUrl ?: ""
    var field by remember { mutableStateOf(TextFieldValue(start, TextRange(0, start.length))) }
    val q = field.text
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(60); fr.requestFocus() }
    BackHandler { Browser.editing = false }
    val local = remember(q) { if (q.isBlank() || q == start) emptyList() else Browser.db.suggest(q) }
    var remote by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(q) {
        remote = emptyList()
        if (q.isBlank() || q == start || !Browser.prefs.suggest || t?.incognito == true) return@LaunchedEffect
        delay(220)
        remote = withContext(Dispatchers.IO) { searchSuggestions(q) }
    }
    val go = { s: String -> if (s.isNotBlank()) Browser.open(s, t ?: Browser.newTab()) }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        MeshBackground()
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true, contentPadding = PaddingValues(12.dp)) {
                if (q == start && start.isNotEmpty()) item {
                    GlassCard(padding = 14.dp) {
                        Text(t?.title?.ifBlank { start } ?: start, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface)
                        SmallNote(start, Modifier.padding(top = 2.dp))
                        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassChip("Copy link", false, { copyText(ctx, start); Browser.editing = false })
                            GlassChip("Share", false, { shareText(ctx, start); Browser.editing = false })
                        }
                    }
                }
                items(remote.take(6)) { s -> SuggestRow(Icons.Filled.Search, s, "", onFill = { field = TextFieldValue(s, TextRange(s.length)) }) { go(s) } }
                items(local) { b -> SuggestRow(Icons.Filled.Public, b.title, b.url, onFill = { field = TextFieldValue(b.url, TextRange(b.url.length)) }) { go(b.url) } }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                val shape = RoundedCornerShape(16.dp)
                Row(Modifier.weight(1f).height(50.dp).clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (q.isEmpty()) Text("Search or type web address", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                        BasicTextField(field, { field = it }, singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
                            keyboardActions = KeyboardActions(onGo = { go(q) }),
                            modifier = Modifier.fillMaxWidth().focusRequester(fr).semantics { contentDescription = "Address input" })
                    }
                    if (q.isNotEmpty()) Icon(Icons.Filled.Cancel, "Clear", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp).clip(CircleShape).clickable { field = TextFieldValue("") })
                }
                Text("Cancel", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { Browser.editing = false }.padding(12.dp))
            }
        }
    }
}

@Composable
private fun SuggestRow(icon: ImageVector, title: String, sub: String, onFill: () -> Unit, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title.ifBlank { sub }, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Filled.NorthWest, "Put in address bar", tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onFill).padding(7.dp))
    }
}

private fun searchSuggestions(q: String): List<String> = try {
    val e = URLEncoder.encode(q, "UTF-8")
    val ddg = Browser.prefs.engine == 1
    val url = if (ddg) "https://duckduckgo.com/ac/?q=$e" else "https://suggestqueries.google.com/complete/search?client=firefox&q=$e"
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 4000; c.readTimeout = 4000
    val body = c.inputStream.bufferedReader().use { it.readText() }
    c.disconnect()
    if (ddg) JSONArray(body).let { a -> (0 until a.length()).map { a.getJSONObject(it).optString("phrase") }.filter { it.isNotBlank() } }
    else JSONArray(body).getJSONArray(1).let { a -> (0 until a.length()).map { a.getString(it) } }
} catch (_: Exception) { emptyList() }

// ------------------------------------------------------------------ small bars over the page
@Composable
private fun SnackLine() {
    val s = Browser.snack
    LaunchedEffect(Browser.snackTime) { if (s.isNotEmpty()) { delay(2600); Browser.snack = "" } }
    AnimatedVisibility(s.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(s, color = Color.White, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xE62A1220)).padding(horizontal = 18.dp, vertical = 10.dp))
        }
    }
}

@Composable
private fun FloatCard(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.97f))
        .border(1.dp, Glass.edge(), shape).padding(14.dp), content = content)
}

@Composable
private fun FillBar(t: Tab) {
    val logins = remember(t.pageHost) { Browser.db.logins(t.pageHost) }
    if (logins.isEmpty()) return
    FloatCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(Icons.Filled.Key, size = 36.dp, filled = true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Saved login for ${t.pageHost}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                SmallNote(if (logins.size == 1) logins[0].user.ifEmpty { "(no username)" } else "${logins.size} accounts")
            }
            IconButton(onClick = { t.fillOffer = false; t.fillDismissed = true }) { Icon(Icons.Filled.Close, "Not now") }
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            logins.take(3).forEach { l ->
                GlassChip(if (logins.size == 1) "Fill login" else l.user.ifEmpty { "(no username)" }, logins.size == 1, { Logins.fill(t, l) })
            }
        }
    }
}

@Composable
private fun SaveBar(a: SaveAsk) {
    FloatCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(Icons.Filled.Key, size = 36.dp, filled = true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (a.update) "Update saved password?" else "Save password?", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                SmallNote("${a.user.ifEmpty { "(no username)" }} on ${a.host}")
            }
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!a.update) GhostButton("Never", { Browser.db.addNeverSave(a.host); Browser.saveAsk = null }, Modifier.weight(1f))
            GhostButton("Not now", { Browser.saveAsk = null }, Modifier.weight(1f))
            PrimaryButton(if (a.update) "Update" else "Save", { Logins.save(a); Browser.saveAsk = null }, Modifier.weight(1f).height(52.dp))
        }
    }
}

// ------------------------------------------------------------------ sheets
@Composable
fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose))
        val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(shape)
            .background(MaterialTheme.colorScheme.surface).border(1.dp, Glass.edge(), shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .navigationBarsPadding().padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 12.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)))
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

private data class MenuItem(val icon: ImageVector, val label: String, val on: Boolean = false, val enabled: Boolean = true, val action: () -> Unit)

@Composable
private fun MenuSheet() {
    val t = Browser.current
    val ctx = LocalContext.current
    val page = t != null && !t.home && t.url.isNotEmpty()
    val ver = Browser.dataVersion
    val marked = remember(ver, t?.url) { page && Browser.db.bookmarkId(t!!.url) != null }
    val close = { Browser.menu = false }
    val items = listOf(
        MenuItem(Icons.Filled.Add, "New tab") { close(); Browser.newTab() },
        MenuItem(Icons.Filled.VisibilityOff, "Incognito tab") { close(); Browser.newTab(incognito = true) },
        MenuItem(Icons.Filled.Bookmarks, "Bookmarks") { close(); Browser.screen = Screen.BOOKMARKS },
        MenuItem(Icons.Filled.History, "History") { close(); Browser.screen = Screen.HISTORY },
        MenuItem(Icons.Filled.Download, "Downloader") { close(); Browser.screen = Screen.DOWNLOADS },
        MenuItem(Icons.Filled.Key, "Saved logins") { close(); Browser.screen = Screen.LOGINS },
        MenuItem(if (marked) Icons.Filled.Star else Icons.Filled.StarBorder, if (marked) "Bookmarked" else "Add bookmark", on = marked, enabled = page) {
            val tt = t ?: return@MenuItem
            val id = Browser.db.bookmarkId(tt.url)
            if (id != null) { Browser.db.deleteBookmark(id); Browser.toast("Bookmark removed") }
            else { Browser.db.addBookmark(tt.url, tt.title); Browser.toast("Bookmark added") }
            Browser.dataVersion++
        },
        MenuItem(Icons.Filled.Share, "Share", enabled = page) { close(); t?.let { shareText(ctx, it.url) } },
        MenuItem(Icons.Filled.FindInPage, "Find in page", enabled = page) { close(); Browser.finding = true; Browser.findCount = 0 },
        MenuItem(Icons.Filled.DesktopWindows, "Desktop site", on = t?.desktop == true, enabled = page) { close(); t?.let { Browser.setDesktop(it, !it.desktop) } },
        MenuItem(Icons.Filled.VideoLibrary, if (t != null && t.media.isNotEmpty()) "Media (${t.media.size})" else "Media", enabled = page) { close(); Browser.mediaSheet = true },
        MenuItem(Icons.Filled.GridView, if (Win.split > 1) "Split screen (${Win.split})" else "Split screen", on = Win.split > 1) { close(); splitSheet = true },
        MenuItem(Icons.Filled.PictureInPictureAlt, "Floating window", enabled = t != null && Win.floats.none { it.tab === t }) { close(); t?.let { Win.float(it) } },
        MenuItem(Icons.Filled.FeaturedVideo, "Pop-up player", enabled = page) { close(); Browser.activity?.startPip(true) },
        MenuItem(Icons.Filled.Settings, "Settings") { close(); Browser.screen = Screen.SETTINGS }
    )
    Sheet(onClose = close) {
        if (page && t != null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                val fav = t.favicon
                if (fav != null) Image(fav, null, Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                else LetterTile(t.url, 28)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.title.ifBlank { t.url }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                    Text(Browser.host(t.url), style = MaterialTheme.typography.bodySmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        items.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { m ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(enabled = m.enabled, onClick = m.action)
                        .padding(vertical = 10.dp).semantics { contentDescription = m.label },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        val tint = if (!m.enabled) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f) else if (m.on) OnAccent else MaterialTheme.colorScheme.onSurface
                        Box(Modifier.size(50.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (m.on && m.enabled) AccentBrush else SolidColor(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))),
                            contentAlignment = Alignment.Center) { Icon(m.icon, null, tint = tint, modifier = Modifier.size(24.dp)) }
                        Spacer(Modifier.height(6.dp))
                        Text(m.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (m.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ShieldSheet() {
    val t = Browser.current ?: run { shieldOpen = false; return }
    val host = t.pageHost
    var allowed by remember(host) { mutableStateOf(AdBlock.siteAllowed(host)) }
    Sheet(onClose = { shieldOpen = false }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(Icons.Filled.Shield, size = 44.dp, filled = true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(host.ifEmpty { "This page" }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                SmallNote(when {
                    !Browser.prefs.adblock -> "Ad blocking is off in Settings"
                    allowed -> "Ads are allowed on this site"
                    else -> "${t.blocked} ads and trackers blocked on this page"
                })
            }
        }
        Spacer(Modifier.height(14.dp))
        GroupRow(first = true, last = true) {
            Text("Block ads on this site", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            AccentSwitch(!allowed && Browser.prefs.adblock, { on ->
                if (!Browser.prefs.adblock) { Browser.prefs.saveAdblock(true) }
                Browser.db.setAllowed(host, !on)
                AdBlock.sites = Browser.db.allowedSites()
                allowed = !on
                t.webView?.reload()
            }, "Block ads on this site")
        }
        SmallNote("Total blocked so far: %,d. Rules in use: %,d.".format(Browser.prefs.totalBlocked, AdBlock.rules), Modifier.padding(top = 10.dp, start = 6.dp))
    }
}

fun qualityText(h: Int): String = when {
    h >= 2160 -> "4K"; h >= 1440 -> "1440p"; h >= 1080 -> "1080p HD"; h >= 720 -> "720p HD"; h > 0 -> "${h}p"; else -> ""
}

@Composable
private fun VideoChip(t: Tab) {
    val best = t.media.firstOrNull { !it.stream } ?: return
    val q = qualityText(best.height)
    Row(Modifier.clip(RoundedCornerShape(50)).background(AccentBrushH).clickable { Browser.mediaSheet = true }
        .padding(horizontal = 14.dp, vertical = 9.dp).semantics { contentDescription = "Download video" },
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Download, null, tint = OnAccent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(if (q.isEmpty()) "Download video" else "Download video · $q", color = OnAccent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable
private fun MediaSheet() {
    val t = Browser.current ?: run { Browser.mediaSheet = false; return }
    val yt = Media.protectedHost(t.pageHost)
    Sheet(onClose = { Browser.mediaSheet = false }) {
        Text("Video and audio on this page", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        SmallNote(if (yt) "YouTube videos can't be downloaded. Ads on YouTube are still blocked."
            else "Best quality is at the top. If a video is missing, play it first, then open this again.",
            Modifier.padding(top = 4.dp, bottom = 10.dp))
        val list = t.media.toList()
        if (list.isEmpty()) {
            GlassCard { Text("Nothing found yet", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else LazyColumn(Modifier.heightIn(max = 440.dp)) {
            val bestUrl = list.firstOrNull { !it.stream }?.url
            items(list) { m ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Bubble(if (m.stream) Icons.Filled.Stream else if (m.name.substringAfterLast('.').lowercase() in setOf("mp3", "m4a", "aac", "ogg", "opus", "wav", "flac")) Icons.Filled.MusicNote else Icons.Filled.Movie, size = 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val q = qualityText(m.height).ifEmpty { m.label }
                            if (q.isNotEmpty()) {
                                Text(q, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(6.dp))
                            }
                            if (m.url == bestUrl) Box(Modifier.clip(RoundedCornerShape(50)).background(AccentBrushH).padding(horizontal = 7.dp, vertical = 1.dp)) {
                                Text("Best", color = OnAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(m.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                        SmallNote(if (m.stream) "Plays in small pieces (stream), can't be saved as one file" else Browser.host(m.url))
                    }
                    if (!m.stream) TextButton(onClick = { Browser.mediaSheet = false; Downloads.askLink(t, m.url) }) { Text("Download") }
                }
            }
        }
    }
}

@Composable
private fun SplitSheet() {
    Sheet(onClose = { splitSheet = false }) {
        Text("Split screen", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        SmallNote("Show up to 4 tabs at once. Tap a page to use it with the address bar.", Modifier.padding(top = 4.dp, bottom = 14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            (1..4).forEach { n ->
                val on = Win.split == n
                Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                    .background(if (on) AccentBrush else SolidColor(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)))
                    .clickable { splitSheet = false; Win.changeSplit(n) }.padding(vertical = 14.dp).semantics { contentDescription = "$n on screen" },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    SplitIcon(n, if (on) OnAccent else MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(8.dp))
                    Text(if (n == 1) "1 tab" else "$n tabs", style = MaterialTheme.typography.labelMedium, color = if (on) OnAccent else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        SmallNote("For a movable window, open the menu and choose Floating window. Drag its top bar to move it, drag the corner to resize, or drop it on a side of the screen to fill that half.")
    }
}

@Composable
private fun SplitIcon(n: Int, c: Color) {
    val cell = Modifier.border(1.5.dp, c, RoundedCornerShape(3.dp))
    Column(Modifier.size(30.dp, 40.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        when (n) {
            1 -> Box(cell.fillMaxSize())
            2 -> { Box(cell.weight(1f).fillMaxWidth()); Box(cell.weight(1f).fillMaxWidth()) }
            3 -> { Box(cell.weight(1f).fillMaxWidth()); Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) { Box(cell.weight(1f).fillMaxHeight()); Box(cell.weight(1f).fillMaxHeight()) } }
            else -> repeat(2) { Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) { Box(cell.weight(1f).fillMaxHeight()); Box(cell.weight(1f).fillMaxHeight()) } }
        }
    }
}

@Composable
private fun LinkSheet(m: LinkMenu) {
    val ctx = LocalContext.current
    val close = { Browser.linkMenu = null }
    Sheet(onClose = close) {
        Text(m.link ?: m.image ?: "", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))
        Spacer(Modifier.height(6.dp))
        val rows = buildList<Triple<ImageVector, String, () -> Unit>> {
            m.link?.let { l ->
                add(Triple(Icons.AutoMirrored.Filled.OpenInNew, "Open in new tab") { close(); Browser.newTab(l, m.tab.incognito, select = false, parent = m.tab); Browser.toast("Opened in a new tab") })
                add(Triple(Icons.Filled.PictureInPictureAlt, "Open in floating window") { close(); Win.float(Browser.newTab(l, m.tab.incognito, select = false, parent = m.tab)) })
                if (Win.split < 4) add(Triple(Icons.Filled.GridView, "Open in split screen") { close(); Win.addPane(Browser.newTab(l, m.tab.incognito, select = false, parent = m.tab)) })
                if (!m.tab.incognito) add(Triple(Icons.Filled.VisibilityOff, "Open in incognito tab") { close(); Browser.newTab(l, true) })
                add(Triple(Icons.Filled.ContentCopy, "Copy link") { close(); copyText(ctx, l) })
                add(Triple(Icons.Filled.Share, "Share link") { close(); shareText(ctx, l) })
                add(Triple(Icons.Filled.Download, "Download link") { close(); Downloads.askLink(m.tab, l) })
            }
            m.image?.let { img ->
                if (img.startsWith("http")) add(Triple(Icons.Filled.Image, "Open image in new tab") { close(); Browser.newTab(img, m.tab.incognito, select = false, parent = m.tab); Browser.toast("Opened in a new tab") })
                add(Triple(Icons.Filled.Download, "Download image") { close(); Downloads.askLink(m.tab, img) })
                if (img.startsWith("http")) add(Triple(Icons.Filled.ContentCopy, "Copy image link") { close(); copyText(ctx, img) })
            }
        }
        rows.forEachIndexed { i, (icon, label, act) ->
            GroupRow(first = i == 0, last = i == rows.size - 1, onClick = act) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(16.dp))
                Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

// ------------------------------------------------------------------ dialogs
@Composable
private fun Dialogs() {
    Browser.jsAsk?.let { a ->
        var text by remember(a) { mutableStateOf(a.default) }
        AlertDialog(
            onDismissRequest = { Browser.answerJs(false) },
            title = { Text(a.host.ifEmpty { "This page" } + " says") },
            text = {
                Column {
                    Text(a.message, style = MaterialTheme.typography.bodyMedium)
                    if (a.kind == 2) { Spacer(Modifier.height(10.dp)); OutlinedTextField(text, { text = it }, singleLine = true) }
                }
            },
            confirmButton = { TextButton(onClick = { Browser.answerJs(true, text) }) { Text("OK") } },
            dismissButton = if (a.kind == 0) null else ({ TextButton(onClick = { Browser.answerJs(false) }) { Text("Cancel") } })
        )
    }
    Browser.permAsk?.let { p ->
        AlertDialog(
            onDismissRequest = { Browser.permAsk = null; p.onAnswer(false) },
            icon = { Icon(Icons.Filled.Security, null) },
            title = { Text("Allow ${p.host.ifEmpty { "this site" }}?") },
            text = { Text("This site wants to ${p.what}.") },
            confirmButton = { TextButton(onClick = { Browser.permAsk = null; p.onAnswer(true) }) { Text("Allow") } },
            dismissButton = { TextButton(onClick = { Browser.permAsk = null; p.onAnswer(false) }) { Text("Block") } }
        )
    }
    Browser.dlAsk?.let { d ->
        var name by remember(d) { mutableStateOf(d.name) }
        AlertDialog(
            onDismissRequest = { Browser.dlAsk = null },
            icon = { Icon(Icons.Filled.Download, null) },
            title = { Text("Download file?") },
            text = {
                Column {
                    OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("File name") })
                    Spacer(Modifier.height(8.dp))
                    Text(listOfNotNull(if (d.size > 0) sizeText(d.size) else null, Browser.host(d.url).takeIf { it.isNotEmpty() }).joinToString(" · ").ifEmpty { "From this page" },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = { Browser.dlAsk = null; Downloads.start(d, name) }) { Text("Download") } },
            dismissButton = { TextButton(onClick = { Browser.dlAsk = null }) { Text("Cancel") } }
        )
    }
    Browser.appAsk?.let { a ->
        AlertDialog(
            onDismissRequest = { Browser.appAsk = null },
            icon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) },
            title = { Text("Open in an app?") },
            text = { Text("This page wants to open another app.") },
            confirmButton = { TextButton(onClick = { Browser.appAsk = null; Browser.current?.let { Web.openExternal(it, a.url) } }) { Text("Open") } },
            dismissButton = { TextButton(onClick = { Browser.appAsk = null }) { Text("Stay here") } }
        )
    }
}

fun sizeText(b: Long): String = when {
    b <= 0 -> ""
    b < 1024 -> "$b B"
    b < 1024 * 1024 -> "%.0f KB".format(b / 1024.0)
    b < 1024L * 1024 * 1024 -> "%.1f MB".format(b / 1048576.0)
    else -> "%.2f GB".format(b / 1073741824.0)
}
