package bd.shad.live

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private val GENRES = listOf("quran" to "Quran", "islamic" to "Islamic", "news" to "News", "bangla" to "Bangla",
    "music" to "Music", "talk" to "Talk", "sports" to "Sports", "english" to "English")

@Composable
fun RadioTab(onPlay: (Station) -> Unit, open: (Screen) -> Unit) {
    val ctx = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var searched by rememberSaveable { mutableStateOf("") }
    var genre by rememberSaveable { mutableStateOf("") }
    val country = Store.settings.radioCountry
    var list by remember { mutableStateOf<List<Station>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(query) { delay(600); if (query.trim().length >= 2 || query.isBlank()) searched = query.trim() }

    val key = when {
        searched.isNotEmpty() -> "s:$searched"
        genre.isNotEmpty() -> "g:$genre"
        else -> "c:$country"
    }
    LaunchedEffect(key, reload) {
        loading = true; failed = false
        val r = runCatching {
            when {
                searched.isNotEmpty() -> RadioApi.search(searched)
                genre.isNotEmpty() -> RadioApi.byTag(genre)
                country == "TOP" -> RadioApi.top(ctx)
                else -> RadioApi.byCountry(ctx, country)
            }
        }
        list = r.getOrDefault(emptyList()); failed = r.isFailure; loading = false
    }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 16.dp)) {
        item {
            LargeTitle("Radio", subtitle = "Online radio")
            SearchField(query, { query = it }, "Search stations", onSearch = { searched = query.trim() })
            if (searched.isEmpty()) {
                Spacer(Modifier.height(18.dp))
                val chips = buildList {
                    add("BD" to "🇧🇩 Bangladesh")
                    add("TOP" to "🌐 World top")
                    if (country != "BD" && country != "TOP") add(country to "${flagOf(country)} ${RadioNames.name(country)}")
                    add("+" to "More countries")
                }
                ChipRow(chips, if (genre.isEmpty()) country else "") {
                    if (it == "+") open(Screen.RadioCountries) else { genre = ""; Store.update { s -> s.copy(radioCountry = it) } }
                }
                Spacer(Modifier.height(10.dp))
                ChipRow(GENRES, genre) { genre = if (genre == it) "" else it }
            }
            SectionLabel(
                when {
                    loading -> "Loading stations…"
                    searched.isNotEmpty() -> "${list.size} stations for \"$searched\""
                    genre.isNotEmpty() -> "${list.size} ${GENRES.firstOrNull { it.first == genre }?.second ?: genre} stations"
                    country == "TOP" -> "${list.size} most played stations"
                    else -> "${list.size} stations · ${RadioNames.name(country)}"
                }
            )
        }
        if (loading && list.isEmpty()) item {
            Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
        if (!loading && failed) item {
            EmptyNote("Can't reach the radio list", "Check the internet connection, then try again.") {
                PrimaryButton("Try again", { reload++ }, icon = Icons.Filled.Refresh)
            }
        } else if (!loading && list.isEmpty()) item {
            EmptyNote("No stations found", "Try another name, country or kind of station.")
        }
        itemsIndexed(list, key = { i, s -> s.id.ifBlank { "i$i" } + i }) { i, s ->
            StationRow(s, i == 0, i == list.lastIndex) { onPlay(s) }
        }
    }
}

/** Country names for radio, filled from the directory the first time the country list opens. */
object RadioNames {
    private val names = HashMap<String, String>()
    fun put(list: List<RadioCountry>) = list.forEach { names[it.code] = it.name }
    fun name(code: String): String = when (code) {
        "BD" -> "Bangladesh"; "TOP" -> "World"
        else -> names[code] ?: Catalog.country(code)?.name ?: code
    }
}

@Composable
fun RadioCountryPicker(onPick: (String) -> Unit, onBack: () -> Unit) {
    var list by remember { mutableStateOf<List<RadioCountry>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var tries by remember { mutableIntStateOf(0) }
    LaunchedEffect(tries) {
        failed = false
        runCatching { RadioApi.countries() }.onSuccess { list = it; RadioNames.put(it) }.onFailure { failed = true }
    }
    val l = list
    if (l == null) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 18.dp)) {
            PageHeader("Radio countries", "", onBack)
            if (failed) EmptyNote("Can't reach the radio list", "Check the internet connection, then try again.") {
                PrimaryButton("Try again", { tries++ }, icon = Icons.Filled.Refresh)
            } else Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
        return
    }
    CountryPickerScreen("Radio countries", l.map { Triple(it.code, flagOf(it.code), it.name) }, l.associate { it.code to it.count }, onPick, onBack)
}

@Composable
fun RadioNowScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val n = PlayerHub.now as? Playing.Radio
    if (n == null) { LaunchedEffect(Unit) { onBack() }; return }
    val s = n.station
    val end by SleepTimer.endAt.collectAsState()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(end) { while (end > 0) { nowMs = System.currentTimeMillis(); delay(1000) } }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        PageHeader("Now playing", "Radio", onBack)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.size(236.dp).shadow(if (isDark()) 0.dp else 24.dp, CircleShape, ambientColor = Turquoise, spotColor = Turquoise)
                .clip(CircleShape).background(AccentBrush).padding(6.dp)) {
                Logo(s.favicon, s.name, size = 224.dp, radius = 112.dp)
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(s.name, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, maxLines = 2,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onBackground)
        Text(s.subtitle, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, maxLines = 2,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            when {
                PlayerHub.error.isNotEmpty() -> Text(PlayerHub.error, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium)
                PlayerHub.buffering -> Text("Connecting…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                PlayerHub.isPlaying -> Row(verticalAlignment = Alignment.CenterVertically) {
                    PlayingBars(); Spacer(Modifier.width(8.dp)); Text("On air", color = MaterialTheme.colorScheme.primary)
                }
                else -> Text("Paused", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(22.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            GlassCircleButton(Icons.Filled.Stop, "Stop", { PlayerHub.stop(); onBack() }, size = 56.dp)
            Box(Modifier.size(84.dp).clip(CircleShape).background(AccentBrush), contentAlignment = Alignment.Center) {
                IconButton(onClick = { if (PlayerHub.error.isNotEmpty()) PlayerHub.retry(ctx) else PlayerHub.toggle() },
                    modifier = Modifier.fillMaxSize()) {
                    Icon(if (PlayerHub.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        if (PlayerHub.isPlaying) "Pause" else "Play", tint = InkOnAccent, modifier = Modifier.size(44.dp))
                }
            }
            GlassCircleButton(if (Store.isFav(s)) Icons.Filled.Star else Icons.Filled.StarBorder,
                if (Store.isFav(s)) "Remove from favourites" else "Add to favourites", { Store.toggleFav(s) }, size = 56.dp)
        }
        Spacer(Modifier.height(26.dp))
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Bubble(Icons.Filled.Bedtime, size = 38.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Sleep timer", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    val left = ((end - nowMs) / 1000).coerceAtLeast(0)
                    Text(if (end > 0) "Stops in %d:%02d".format(left / 60, left % 60) else "Off",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(12.dp))
            val opts = listOf(0 to "Off", 15 to "15 min", 30 to "30 min", 45 to "45 min", 60 to "1 hour", 90 to "1½ hours")
            var picked by remember { mutableIntStateOf(0) }
            LaunchedEffect(end) { if (end == 0L) picked = 0 }
            ChipRow(opts.map { it.first.toString() to it.second }, picked.toString()) {
                picked = it.toInt(); SleepTimer.set(picked)
            }
        }
        Spacer(Modifier.height(30.dp))
    }
}
