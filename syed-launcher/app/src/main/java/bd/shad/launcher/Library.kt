package bd.shad.launcher

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** The App Library: every app sorted into categories, with search and an A–Z list. */
@Composable
fun AppLibrary(ui: HomeUi, host: HomeHost, modifier: Modifier = Modifier) {
    var q by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val hidden = L.prefs.hidden
    val apps = L.apps.apps.filter { it.key !in hidden }
    LaunchedEffect(ui.librarySearch) {
        if (ui.librarySearch) { delay(100); runCatching { focus.requestFocus() } } else q = ""
    }
    Column(modifier.padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                SearchPill(q, { q = it; if (it.isNotEmpty()) ui.librarySearch = true }, "App Library", onHome = true, focus = focus)
                if (!ui.librarySearch) Box(Modifier.matchParentSize().semantics { contentDescription = "Search the App Library" }.clickable(interactionSource = null, indication = null) { ui.librarySearch = true })
            }
            if (ui.librarySearch) {
                Spacer(Modifier.width(10.dp))
                Text("Cancel", color = Color.White, style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium),
                    modifier = Modifier.clickable { ui.librarySearch = false })
            }
        }
        Spacer(Modifier.height(14.dp))
        if (ui.librarySearch) LibraryList(if (q.isBlank()) apps.sortedBy { it.label.lowercase() } else searchApps(apps, q), ui, host)
        else LibraryCategories(apps, ui, host)
    }
}

private fun Modifier.matchParentSize() = this.then(Modifier.fillMaxWidth().height(46.dp))

data class LibGroup(val name: String, val apps: List<AppInfo>)

fun libraryGroups(apps: List<AppInfo>): List<LibGroup> {
    val out = mutableListOf<LibGroup>()
    val counts = L.prefs.launches
    val used = apps.filter { (counts[it.key] ?: 0) > 0 }.sortedByDescending { counts[it.key] ?: 0 }
    if (used.isNotEmpty()) out += LibGroup("Suggestions", used.take(8))
    val recent = apps.filter { System.currentTimeMillis() - it.installTime < 30L * 86_400_000L }.sortedByDescending { it.installTime }
    if (recent.isNotEmpty()) out += LibGroup("Recently Added", recent.take(12))
    val by = apps.groupBy { it.category }
    Categories.order.forEach { c -> by[c]?.let { out += LibGroup(c, it.sortedBy { a -> a.label.lowercase() }) } }
    by.keys.filter { it !in Categories.order }.sorted().forEach { c -> out += LibGroup(c, by.getValue(c).sortedBy { a -> a.label.lowercase() }) }
    return out
}

@Composable
private fun LibraryCategories(apps: List<AppInfo>, ui: HomeUi, host: HomeHost) {
    val groups = remember(apps, L.prefs.launches) { libraryGroups(apps) }
    if (!L.apps.loaded) {
        Text("Loading apps…", color = Color.White.copy(alpha = 0.85f), style = LabelStyle.copy(fontSize = 15.sp))
        return
    }
    LazyVerticalGrid(
        GridCells.Fixed(2),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(groups, key = { it.name }) { g -> CategoryCard(g, ui, host) }
        item(span = { GridItemSpan(2) }) { Spacer(Modifier.navigationBarsPadding().height(20.dp)) }
    }
}

/** One category: three big icons you can tap, and a small cluster that opens the whole group (like iOS). */
@Composable
private fun CategoryCard(g: LibGroup, ui: HomeUi, host: HomeHost) {
    val shape = RoundedCornerShape(28.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).background(Glass.homeFill).border(1.dp, Glass.homeEdge, shape).padding(12.dp)
        ) {
            val cell = (maxWidth - 12.dp) / 2
            val icon = cell * 0.9f
            val big = if (g.apps.size <= 4) g.apps.take(4) else g.apps.take(3)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (r in 0 until 2) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (c in 0 until 2) {
                        val i = r * 2 + c
                        Box(Modifier.size(cell), contentAlignment = Alignment.Center) {
                            if (i < big.size) LibIcon(big[i], icon, ui, host)
                            else if (i == 3 && g.apps.size > 4) MiniCluster(g.apps.drop(3).take(4), cell) { ui.openCategory = g.name }
                        }
                    }
                }
            }
        }
        Text(g.name, style = LabelStyle.copy(fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 5.dp, bottom = 4.dp).clickable(interactionSource = null, indication = null) { ui.openCategory = g.name })
    }
}

@Composable
private fun LibIcon(a: AppInfo, size: Dp, ui: HomeUi, host: HomeHost) {
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val haptic = LocalHapticFeedback.current
    Box(
        Modifier.size(size).onGloballyPositioned { coords = it }.pointerInput(a.key) {
            detectTapGestures(
                onTap = { host.launch(a, coords?.boundsInRoot()) },
                onLongPress = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    coords?.boundsInRoot()?.let { b -> ui.menu = MenuInfo(MenuTarget.LibraryApp(a.key), b) }
                }
            )
        }
    ) { AppIcon(a, size) }
}

@Composable
private fun MiniCluster(apps: List<AppInfo>, size: Dp, onClick: () -> Unit) {
    val shape = RoundedCornerShape(size * 0.22f)
    Box(
        Modifier.size(size).clip(shape).background(Color.White.copy(alpha = 0.10f)).clickable(onClick = onClick).padding(size * 0.08f)
    ) {
        val m = (size * 0.84f - 4.dp) / 2
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (r in 0 until 2) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (c in 0 until 2) apps.getOrNull(r * 2 + c)?.let { AppIcon(it, m) } ?: Spacer(Modifier.size(m))
            }
        }
    }
}

/** A–Z list (when searching the App Library). */
@Composable
private fun LibraryList(apps: List<AppInfo>, ui: HomeUi, host: HomeHost) {
    val haptic = LocalHapticFeedback.current
    if (apps.isEmpty()) {
        Text("No apps match.", style = LabelStyle.copy(fontSize = 15.sp))
        return
    }
    val shape = RoundedCornerShape(24.dp)
    LazyColumn(
        Modifier.fillMaxSize().clip(shape).background(Color.Black.copy(alpha = 0.18f)),
        contentPadding = PaddingValues(vertical = 6.dp, horizontal = 6.dp)
    ) {
        var lastLetter = ' '
        apps.forEachIndexed { i, a ->
            val letter = a.label.firstOrNull()?.uppercaseChar()?.let { if (it.isLetter()) it else '#' } ?: '#'
            if (letter != lastLetter) {
                lastLetter = letter
                item("h_${letter}_$i") {
                    Text(letter.toString(), style = LabelStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold), modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 2.dp))
                }
            }
            item(a.key) {
                var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).onGloballyPositioned { coords = it }
                        .pointerInput(a.key) {
                            detectTapGestures(
                                onTap = { host.launch(a, coords?.boundsInRoot()) },
                                onLongPress = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    coords?.boundsInRoot()?.let { b -> ui.menu = MenuInfo(MenuTarget.LibraryApp(a.key), b) }
                                }
                            )
                        }.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIcon(a, 42.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.label, style = LabelStyle.copy(fontSize = 16.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Start), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (a.isWork) Text("Work profile", style = LabelStyle.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.7f)))
                    }
                }
            }
        }
    }
}

/** A whole category, opened from its card. */
@Composable
fun CategoryOverlay(name: String, ui: HomeUi, host: HomeHost) {
    val hidden = L.prefs.hidden
    val apps = L.apps.apps.filter { it.key !in hidden }
    val g = remember(name, apps) { libraryGroups(apps).firstOrNull { it.name == name } }
    if (g == null) { LaunchedEffect(name) { ui.openCategory = null }; return }
    val shape = RoundedCornerShape(34.dp)
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f))
            .clickable(interactionSource = null, indication = null) { ui.openCategory = null },
        contentAlignment = Alignment.Center
    ) {
        Column(Modifier.statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 30.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 14.dp, start = 6.dp)) {
                Text(g.name, color = Color.White, style = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.SemiBold, shadow = LabelStyle.shadow), modifier = Modifier.weight(1f))
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(50)).background(Glass.homeFillStrong).clickable { ui.openCategory = null }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, "Close", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
            Box(
                Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.22f)).border(1.dp, Glass.homeEdge, shape)
                    .clickable(interactionSource = null, indication = null) {}.padding(vertical = 12.dp, horizontal = 6.dp)
            ) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    AppGridSimple(g.apps, 4, onTap = { a, b -> ui.openCategory = null; host.launch(a, b) },
                        onLong = { a, b -> ui.menu = MenuInfo(MenuTarget.LibraryApp(a.key), b) })
                }
            }
        }
    }
}

