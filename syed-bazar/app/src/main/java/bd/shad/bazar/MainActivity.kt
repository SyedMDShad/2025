package bd.shad.bazar

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class Screen {
    data class ItemDetail(val id: String) : Screen()
    data class ListDetail(val id: String) : Screen()
    data object Areas : Screen()
    data object Profiles : Screen()
    data object Sources : Screen()
}

/** The few things every screen needs: open another screen, go back, switch tab. */
class Nav {
    var tab by mutableStateOf(0)
    val stack = mutableStateListOf<Screen>()
    fun open(s: Screen) { stack.add(s) }
    fun back(): Boolean = if (stack.isNotEmpty()) { stack.removeAt(stack.lastIndex); true } else false
    fun toTab(i: Int) { stack.clear(); tab = i }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Catalog.init(this); Repo.init(this); Prices.init(this)
        setContent { BazarTheme { App() } }
    }
}

@Composable
fun App() {
    val nav = remember { Nav() }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val updates = remember { UpdateState() }
    LaunchedEffect(Unit) {
        if (Prices.needsRefresh() || Prices.updated == 0L) {
            Prices.busy = true
            withContext(Dispatchers.IO) { Prices.refresh(ctx) }
            Prices.busy = false
        }
        updates.check(scope, manual = false)
    }
    BackHandler(enabled = nav.stack.isNotEmpty() || nav.tab != 0) { if (!nav.back()) nav.tab = 0 }

    Box(Modifier.fillMaxSize().background(cs.background)) {
        val top = nav.stack.lastOrNull()
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                when (top) {
                    is Screen.ItemDetail -> ItemScreen(nav, top.id)
                    is Screen.ListDetail -> ListDetailScreen(nav, top.id)
                    Screen.Areas -> AreasScreen(nav)
                    Screen.Profiles -> ProfilesScreen(nav)
                    Screen.Sources -> SourcesScreen(nav)
                    null -> when (nav.tab) {
                        0 -> ItemsScreen(nav)
                        1 -> ListsScreen(nav)
                        2 -> HistoryScreen(nav)
                        else -> SettingsScreen(nav, updates)
                    }
                }
            }
            if (top == null) BottomBar(nav, updates)
        }
    }
}

@Composable
private fun BottomBar(nav: Nav, updates: UpdateState) {
    val cartCount = Repo.lists.firstOrNull { it.status == "draft" }?.items?.size ?: 0
    val tabs = listOf(
        Triple("🛒", t("বাজার", "Market"), 0),
        Triple("📝", t("লিস্ট", "Lists"), cartCount),
        Triple("📊", t("হিসাব", "Spending"), 0),
        Triple("⚙️", t("সেটিংস", "Settings"), if (updates.newRelease != null) 1 else 0),
    )
    Row(
        Modifier.fillMaxWidth().shadow(12.dp).background(cs.surface).navigationBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround
    ) {
        tabs.forEachIndexed { i, (icon, label, badge) ->
            val sel = nav.tab == i
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (sel) cs.primary.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable { nav.toTab(i) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box {
                    Text(icon, fontSize = 22.sp)
                    if (badge > 0) Text(digits(if (badge > 99) "99" else badge.toString()), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.TopEnd).padding(start = 20.dp).clip(CircleShape).background(C.Chili).padding(horizontal = 5.dp, vertical = 1.dp))
                }
                Text(label, fontSize = 12.sp, color = if (sel) cs.primary else cs.onSurfaceVariant, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}
