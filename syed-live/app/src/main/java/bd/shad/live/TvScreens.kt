package bd.shad.live

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Channels that are shown: working ones, plus every Bangladesh channel (they often only work from inside Bangladesh). */
fun visible(c: Channel): Boolean = Store.settings.showOffline || c.country == "BD" || c.working

@Composable
fun TvTab(onPlay: (Channel) -> Unit, open: (Screen) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var typed by remember { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf("") }
    val country = Store.settings.tvCountry
    val all = Catalog.channels
    val showOffline = Store.settings.showOffline
    LaunchedEffect(query) { delay(250); typed = query.trim() }

    val inCountry = remember(all, country, showOffline) {
        all.filter { (country.isEmpty() || it.country == country) && visible(it) }
    }
    val cats = remember(inCountry) {
        inCountry.flatMap { it.categories }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    }
    val shown = remember(inCountry, all, cat, typed, showOffline) {
        if (typed.isNotEmpty()) {
            val q = typed.lowercase()
            all.filter { visible(it) && (it.name.lowercase().contains(q) || Catalog.countryName(it.country).lowercase() == q) }
                .sortedBy { if (it.name.lowercase().startsWith(q)) 0 else 1 }.take(400)
        } else if (cat.isEmpty()) inCountry else inCountry.filter { cat in it.categories }
    }
    val recent = Store.recentChannels().take(12)
    val listState = rememberLazyListState()
    LaunchedEffect(country, cat) { listState.scrollToItem(0) }

    LazyColumn(state = listState, modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 16.dp)) {
        item {
            LargeTitle("Live TV", subtitle = "Live Sports & TV")
            SearchField(query, { query = it }, "Search channels")
        }
        if (!Catalog.loaded) item { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        if (typed.isEmpty() && recent.isNotEmpty()) {
            item {
                SectionLabel("Continue watching")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(recent, key = { it.id }) { c -> RecentTile(c) { onPlay(c) } }
                }
            }
        }
        if (typed.isEmpty()) {
            item {
                Spacer(Modifier.height(18.dp))
                val chips = buildList {
                    add("BD" to "🇧🇩 Bangladesh")
                    add("" to "🌐 All countries")
                    if (country.isNotEmpty() && country != "BD") add(country to (Catalog.country(country)?.let { it.flag + " " + it.name } ?: country))
                    add("+" to "More countries")
                }
                ChipRow(chips, country) { if (it == "+") open(Screen.TvCountries) else { cat = ""; Store.update { s -> s.copy(tvCountry = it) } } }
                if (cats.size > 1) {
                    Spacer(Modifier.height(10.dp))
                    ChipRow(listOf("" to "All") + cats.map { it to Catalog.categoryName(it) }, cat) { cat = it }
                }
                SectionLabel(if (country.isEmpty()) "${shown.size} channels" else "${shown.size} channels · ${Catalog.countryName(country)}")
            }
        } else {
            item { SectionLabel(if (shown.isEmpty()) "No channels found" else "Results from all countries") }
        }
        if (Catalog.loaded && shown.isEmpty()) {
            item {
                EmptyNote(if (typed.isEmpty()) "No channels here yet" else "Nothing matches \"$typed\"",
                    if (typed.isEmpty()) "Pick another country or category." else "Try a shorter name, or the channel's country.")
            }
        }
        itemsIndexed(shown, key = { _, c -> c.id }) { i, c ->
            ChannelRow(c, i == 0, i == shown.lastIndex) { onPlay(c) }
        }
        if (typed.isEmpty() && country == "BD" && shown.isNotEmpty()) {
            item {
                SmallNote("Some Bangladesh channels only stream inside Bangladesh, so they may not open while the VPN is set to another country.",
                    Modifier.padding(top = 12.dp, start = 6.dp, end = 6.dp))
            }
        }
    }
}

@Composable
private fun RecentTile(c: Channel, onClick: () -> Unit) {
    Column(Modifier.width(84.dp).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(4.dp)
        .semantics { contentDescription = "Watch ${c.name} again" },
        horizontalAlignment = Alignment.CenterHorizontally) {
        Logo(c.logo, c.name, size = 68.dp, radius = 20.dp)
        Spacer(Modifier.height(6.dp))
        Text(c.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun CountryPickerScreen(title: String, items: List<Triple<String, String, String>>, counts: Map<String, Int>,
                        onPick: (String) -> Unit, onBack: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val list = remember(items, q) {
        items.filter { (counts[it.first] ?: 0) > 0 && (q.isBlank() || it.third.contains(q.trim(), true) || it.first.equals(q.trim(), true)) }
    }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 30.dp)) {
        item {
            PageHeader(title, "${list.size} countries", onBack)
            SearchField(q, { q = it }, "Search countries")
            Spacer(Modifier.height(14.dp))
        }
        if (list.isEmpty()) item { EmptyNote("No country found", "Check the spelling and try again.") }
        itemsIndexed(list, key = { _, it -> it.first }) { i, (code, flag, name) ->
            GroupRow(i == 0, i == list.lastIndex, onClick = { onPick(code) }) {
                Text(flag.ifBlank { flagOf(code) }, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.width(44.dp))
                Spacer(Modifier.width(12.dp))
                Text(name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                Text("${counts[code] ?: 0}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
