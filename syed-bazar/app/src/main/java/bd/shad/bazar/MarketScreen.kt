package bd.shad.bazar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everyday items whose price most people check first; shown as "today's market rate" on the market page. */
val STAPLES = listOf(
    "rice-miniket", "rice-br-28", "potato-deshi", "onion-deshi", "chicken-egg-farm-brown", "soybean-oil-bottle",
    "garlic-deshi", "ginger-deshi", "green-chili", "tomato", "sugar-loose", "atta-loose", "mung-dal", "chicken-broiler", "beef",
)

/** Re-reads the price feed; shows what happened in a toast. */
fun refreshPrices(ctx: android.content.Context, scope: kotlinx.coroutines.CoroutineScope) {
    if (Prices.busy) return
    Prices.busy = true
    scope.launch {
        try {
            val err = withContext(Dispatchers.IO) { Prices.refresh(ctx) }
            Toaster.show(err ?: Prices.lastResult)
        } finally { Prices.busy = false }
    }
}

@Composable
fun MarketScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf<String?>(null) }
    var areaPick by remember { mutableStateOf(false) }
    val voice = rememberVoice { query = it }
    val v = Prices.version
    val area = Repo.areaId
    val results = remember(query, cat, v, area) {
        val found = Catalog.search(query, cat)
        // While browsing, items with a known price come first within their group, so the page never opens on blanks.
        if (query.isBlank()) found.sortedWith(compareBy<Item>({ Catalog.categories.indexOfFirst { c -> c.id == it.cat } }, { Prices.range(it.id, area) == null }))
        else found
    }
    val grid = rememberLazyGridState()
    // Back to the top only when the search or group really changes, not when he returns from another page.
    var shownFor by rememberSaveable { mutableStateOf(query + "|" + cat) }
    LaunchedEffect(query, cat) { val k = query + "|" + cat; if (k != shownFor) { shownFor = k; grid.scrollToItem(0) } }

    Column(Modifier.fillMaxSize()) {
        // ---- fixed top: name, area, price freshness, search, food groups ----
        Column(Modifier.fillMaxWidth().background(P.bg).statusBarsPadding().padding(top = 8.dp)) {
            Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("SYED Bazar", style = Type.h1.copy(fontWeight = FontWeight.ExtraBold))
                    FreshnessLine { refreshPrices(ctx, scope) }
                }
                Row(
                    Modifier.press { areaPick = true }.clip(CircleShape).background(P.surface).border(1.dp, P.line, CircleShape)
                        .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Place, null, tint = P.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(Repo.currentArea.name, style = Type.small.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                    Icon(Icons.Filled.KeyboardArrowDown, null, tint = P.ink2, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            SearchBox(query, { query = it }, onVoice = voice, onDone = { focus.clearFocus() })
            Spacer(Modifier.height(12.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Chip(t("সব", "All"), cat == null, { cat = null }, lead = "✨") }
                items(Catalog.categories, key = { it.id }) { c -> Chip(c.name, cat == c.id, { cat = if (cat == c.id) null else c.id }, lead = c.icon) }
            }
            Spacer(Modifier.height(6.dp))
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2), state = grid,
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 190.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (query.isBlank() && cat == null) {
                val staples = STAPLES.mapNotNull { Catalog.item(it) }.filter { Prices.range(it.id, area) != null }
                if (staples.isNotEmpty()) {
                    item(span = { GridItemSpan(2) }) {
                        Column {
                            SectionHeader(t("আজকের বাজারদর", "Today's rates"), Modifier.padding(horizontal = 4.dp),
                                sub = Repo.currentArea.name + " · " + t("প্রতি একক", "per unit"))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(staples, key = { it.id }) { StapleCard(it, area) { nav.pick(it.id) } }
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }
            }
            item(span = { GridItemSpan(2) }) {
                val label = when {
                    query.isNotBlank() -> t("\"$query\" খুঁজে", "For \"$query\"")
                    cat != null -> Catalog.category(cat!!)?.name ?: ""
                    else -> t("সব জিনিস", "Everything")
                }
                SectionHeader(label, Modifier.padding(horizontal = 4.dp), sub = digits("${results.size}") + t("টা জিনিস", " items"))
            }
            if (results.isEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    EmptyState("🔎", t("কিছু পাওয়া যায়নি", "Nothing found"),
                        t("অন্যভাবে লিখে দেখুন, যেমন \"ডিম\", \"dim\" বা \"egg\"। তালিকায় না থাকলে লিস্ট পাতায় নিজে লিখে যোগ করা যায়।",
                          "Try another word, like \"egg\" or \"ডিম\". Anything not here can be typed into a list on the Lists page."))
                }
            }
            items(results, key = { it.id }) { item -> ItemCard(item, area) { nav.pick(item.id) } }
        }
    }

    if (areaPick) AreaDialog { areaPick = false }
}

/** "দাম: আজ দুপুর ১:২৪" with a live dot; tap to fetch again. */
@Composable
private fun FreshnessLine(onRefresh: () -> Unit) {
    val spin = rememberInfiniteTransition(label = "spin")
    val deg by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "deg")
    val fresh = Prices.updated > 0 && System.currentTimeMillis() - Prices.updated < 26 * 3600_000L
    Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onRefresh).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Dot(if (Prices.updated == 0L) P.ink3 else if (fresh) C.Green else P.accent, 7.dp)
        Spacer(Modifier.width(6.dp))
        Text(
            if (Prices.busy) t("দাম আনছে…", "Getting prices…")
            else t("দাম: ", "Prices: ") + Fmt.whenAgo(Prices.updated),
            style = Type.small, color = P.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Filled.Refresh, t("দাম আবার আনুন", "Refresh prices"), tint = P.ink3,
            modifier = Modifier.size(15.dp).rotate(if (Prices.busy) deg else 0f))
    }
}

@Composable
private fun SearchBox(value: String, onValue: (String) -> Unit, onVoice: () -> Unit, onDone: () -> Unit) {
    val focus = remember { FocusRequester() }
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(54.dp).clip(RoundedCornerShape(18.dp)).background(P.surface)
            .clickable { focus.requestFocus() }
            .border(1.dp, P.line, RoundedCornerShape(18.dp)).padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Search, null, tint = P.ink3, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(t("ডিম, তেল, আলু… লিখুন বা বলুন", "Eggs, oil, potato… type or speak"), style = Type.body, color = P.ink3, maxLines = 1)
            BasicTextField(
                value, onValue, singleLine = true, textStyle = Type.body.copy(color = P.ink), cursorBrush = SolidColor(P.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onDone() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus)
            )
        }
        AnimatedVisibility(value.isNotEmpty(), enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
            RoundIcon(Icons.Filled.Close, { onValue("") }, size = 36.dp, bg = P.surface2, tint = P.ink2, desc = t("মুছুন", "Clear"))
        }
        Spacer(Modifier.width(6.dp))
        RoundIcon(Icons.Filled.Mic, onVoice, size = 42.dp, bg = P.primary, tint = P.onPrimary, desc = t("কথা বলে খুঁজুন", "Voice search"))
    }
}

@Composable
private fun StapleCard(item: Item, area: String, onClick: () -> Unit) {
    val r = Prices.range(item.id, area) ?: return
    Panel(Modifier.width(150.dp), onClick = onClick, pad = PaddingValues(12.dp), radius = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(item, size = 42.dp, radius = 12.dp)
            Spacer(Modifier.weight(1f))
            Tag(Prices.fromLabel(r.from), sourceColor(r.from))
        }
        Spacer(Modifier.height(10.dp))
        Text(item.name, style = Type.small.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(Fmt.range(r.lo, r.hi), style = Type.price)
            Text(" /" + Units.name(item.unit), style = Type.tiny, color = P.ink2, modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}

@Composable
private fun ItemCard(item: Item, area: String, onClick: () -> Unit) {
    val inCart = Repo.lists.firstOrNull { it.status == "draft" }?.items?.firstOrNull { it.itemId == item.id }
    Panel(onClick = onClick, pad = PaddingValues(10.dp), radius = 22.dp) {
        Box {
            Thumb(item, Modifier.fillMaxWidth().aspectRatio(1.2f), size = null, radius = 16.dp, emojiSize = 46)
            if (inCart != null) Row(
                Modifier.align(Alignment.TopStart).padding(6.dp).clip(CircleShape).background(P.primary).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Check, null, tint = P.onPrimary, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(3.dp))
                Text(qtyText(inCart.qty, inCart.unit), style = Type.tiny, color = P.onPrimary, maxLines = 1)
            }
            Box(
                Modifier.align(Alignment.BottomEnd).padding(6.dp).size(34.dp).clip(CircleShape)
                    .background(if (inCart != null) P.surface else P.primary).border(1.dp, if (inCart != null) P.line else P.primary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Add, t("যোগ করুন", "Add"), tint = if (inCart != null) P.primary else P.onPrimary, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(item.name, style = Type.title.copy(fontSize = 15.sp, lineHeight = 20.sp), maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.height(40.dp))
        Spacer(Modifier.height(4.dp))
        val r = Prices.range(item.id, area)
        if (r != null) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(Fmt.range(r.lo, r.hi), style = Type.price, maxLines = 1)
                Text(" /" + Units.name(item.unit), style = Type.tiny, color = P.ink2, maxLines = 1, modifier = Modifier.padding(bottom = 3.dp))
            }
            Spacer(Modifier.height(4.dp))
            Tag(Prices.fromLabel(r.from), sourceColor(r.from))
        } else {
            Text(t("দাম পাওয়া যায়নি", "No price yet"), style = Type.small, color = P.ink3, modifier = Modifier.height(23.dp))
            Spacer(Modifier.height(4.dp))
            Tag(t("প্রতি ", "per ") + Units.name(item.unit), P.ink3, P.surface2)
        }
    }
}

@Composable
private fun AreaDialog(onDone: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDone, containerColor = P.surface,
        title = { Text(t("কোন এলাকার দাম দেখবেন?", "Prices for which area?"), style = Type.h2) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Repo.areas.forEach { a ->
                    val sel = a.id == Repo.areaId
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (sel) P.primarySoft else P.surface2)
                            .clickable { Repo.selectArea(a.id); onDone() }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(a.name + " · " + a.kindName, style = Type.title)
                            if (a.note.isNotBlank()) Text(a.note, style = Type.small, color = P.ink2)
                        }
                        if (sel) Icon(Icons.Filled.Check, null, tint = P.primary)
                    }
                }
            }
        },
        confirmButton = { TextButton(onDone) { Text(t("বন্ধ", "Close"), color = P.ink2) } }
    )
}
