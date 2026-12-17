package bd.shad.fatwa

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Net.webUa = runCatching { android.webkit.WebSettings.getDefaultUserAgent(this) }.getOrNull()
        WebGrab.appCtx = applicationContext
        enableEdgeToEdge()
        Store.init(this)
        MbIndex.init(this)
        setContent {
            FatwaTheme(Store.theme) { App() }
        }
    }
}

enum class Tab(val label: String, val icon: ImageVector) {
    SEARCH("Search", Icons.Filled.Search), BROWSE("Browse", Icons.Filled.Explore), SAVED("Saved", Icons.Filled.Bookmark),
    HISTORY("History", Icons.Filled.History), SETTINGS("Settings", Icons.Filled.Settings)
}

/** An answer opened on top of the tabs. */
data class OpenAnswer(val url: String, val title: String)

@Composable
fun App() {
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<OpenAnswer?>(null) }
    val search = remember { SearchState() }
    val latest = remember { LatestState() }
    val update = remember { UpdateState() }

    LaunchedEffect(Unit) { update.check(scope, manual = false); MbIndex.start() }

    BackHandler(enabled = open != null || tab != 0) { if (open != null) open = null else tab = 0 }

    val onOpen: (String, String) -> Unit = { url, title -> open = OpenAnswer(url, title) }

    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        AnimatedContent(targetState = open to tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { (o, t) ->
            Box(Modifier.fillMaxSize().systemBarsPadding()) {
                if (o != null) AnswerScreen(o.url, o.title, onBack = { open = null })
                else when (Tab.entries[t]) {
                    Tab.SEARCH -> SearchScreen(search, onOpen, onUpdate = { tab = Tab.SETTINGS.ordinal }, update = update)
                    Tab.BROWSE -> BrowseScreen(latest, onOpen, onCategory = { q -> tab = Tab.SEARCH.ordinal; search.run(scope, q) })
                    Tab.SAVED -> SavedScreen(onOpen)
                    Tab.HISTORY -> HistoryScreen(onOpen, onSearch = { q -> tab = Tab.SEARCH.ordinal; search.run(scope, q) })
                    Tab.SETTINGS -> SettingsScreen(update)
                }
            }
        }
        if (open == null) {
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp)) {
                TabBar(tab) { tab = it }
            }
        }
    }
}

@Composable
fun TabBar(selected: Int, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Row(
        Modifier.padding(horizontal = 14.dp).fillMaxWidth()
            .shadow(if (isDark()) 0.dp else 18.dp, shape, ambientColor = Color(0x445B5E1F), spotColor = Color(0x445B5E1F))
            .clip(shape).background(if (isDark()) Color(0xF0191B0F) else Color(0xF2FDFCF4)).border(1.dp, Glass.edge(), shape)
            .padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Tab.entries.forEachIndexed { i, t ->
            val sel = i == selected
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                    .background(if (sel) SolidColor(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)) else SolidColor(Color.Transparent))
                    .clickable { onSelect(i) }.padding(vertical = 7.dp).semantics { contentDescription = t.label },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(t.icon, null, tint = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                Text(t.label, fontSize = 10.5.sp, maxLines = 1,
                    color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Space at the bottom of each tab so the last card is not hidden behind the tab bar. */
@Composable
fun TabBarSpace() = Spacer(Modifier.height(110.dp))
