package bd.shad.bazar

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

sealed class Screen {
    data class ItemDetail(val id: String) : Screen()
    data class ListDetail(val id: String) : Screen()
    data object Areas : Screen()
    data object Profiles : Screen()
    data object Sources : Screen()
}

/** Open a page, go back, switch tab, or open the amount sheet for an item. */
class Nav {
    var tab by mutableStateOf(0)
    val stack = mutableStateListOf<Screen>()
    /** The item whose amount sheet is open, and which list it adds to (null means the cart). */
    var sheetItem by mutableStateOf<String?>(null)
    var sheetList by mutableStateOf<String?>(null)
    fun open(s: Screen) { stack.add(s) }
    fun back(): Boolean = if (stack.isNotEmpty()) { stack.removeAt(stack.lastIndex); true } else false
    fun toTab(i: Int) { stack.clear(); tab = i }
    fun pick(itemId: String, listId: String? = null) { sheetList = listId; sheetItem = itemId }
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
    val saved = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    BackHandler(enabled = nav.stack.isNotEmpty() || nav.tab != 0) { if (!nav.back()) nav.tab = 0 }

    Box(Modifier.fillMaxSize().background(P.bg)) {
        val top = nav.stack.lastOrNull()
        AnimatedContent(
            targetState = top ?: nav.tab,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(140)) },
            label = "page"
        ) { page ->
            saved.SaveableStateProvider(page.toString()) { Box(Modifier.fillMaxSize()) {
                when (page) {
                    is Screen.ItemDetail -> ItemScreen(nav, page.id)
                    is Screen.ListDetail -> ListDetailScreen(nav, page.id)
                    Screen.Areas -> AreasScreen(nav)
                    Screen.Profiles -> ProfilesScreen(nav)
                    Screen.Sources -> SourcesScreen(nav)
                    0 -> MarketScreen(nav)
                    1 -> ListsScreen(nav)
                    2 -> HistoryScreen(nav)
                    else -> SettingsScreen(nav, updates)
                }
            } }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()) {
            ToastHost()
            if (top == null && nav.tab == 0) CartBar(nav)
            if (top == null) TabBar(nav, updates)
        }
        nav.sheetItem?.let { id -> ItemSheet(nav, id, nav.sheetList) { nav.sheetItem = null } }
    }
}

@Composable
private fun ToastHost() {
    val m = Toaster.msg
    LaunchedEffect(Toaster.stamp) { if (m != null) { delay(3200); Toaster.msg = null } }
    AnimatedVisibility(m != null, enter = slideInVertically { it } + fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
            Text(Toaster.msg ?: "", style = Type.small.copy(fontWeight = FontWeight.SemiBold), color = P.bg,
                modifier = Modifier.shadow(10.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).background(P.ink)
                    .padding(horizontal = 16.dp, vertical = 12.dp))
        }
    }
}

/** On the market page: what's in the list so far, one tap away. */
@Composable
private fun CartBar(nav: Nav) {
    val cart = Repo.lists.firstOrNull { it.status == "draft" }
    val n = cart?.items?.size ?: 0
    AnimatedVisibility(n > 0, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        val est = cart?.let { listEstimate(it) } ?: 0.0
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().shadow(14.dp, RoundedCornerShape(20.dp))
                .press { nav.toTab(1) }.clip(RoundedCornerShape(20.dp)).background(P.primary)
                .padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(digits("$n") + t("টা জিনিস লিস্টে", if (n == 1) " item in your list" else " items in your list"),
                    style = Type.small.copy(fontWeight = FontWeight.Bold), color = P.onPrimary)
                if (est > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("আনুমানিক ", "About "), style = Type.small, color = P.onPrimary.copy(alpha = 0.8f))
                    RollingText(Fmt.money(Math.round(est).toDouble()), Type.small.copy(fontWeight = FontWeight.ExtraBold), P.onPrimary)
                }
            }
            Row(
                Modifier.clip(RoundedCornerShape(14.dp)).background(P.onPrimary.copy(alpha = 0.16f)).padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(t("লিস্ট দেখুন", "View list"), style = Type.small.copy(fontWeight = FontWeight.Bold), color = P.onPrimary)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = P.onPrimary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/** A floating, frosted tab bar. */
@Composable
private fun TabBar(nav: Nav, updates: UpdateState) {
    val cartCount = Repo.lists.firstOrNull { it.status == "draft" }?.items?.size ?: 0
    data class Tab(val icon: ImageVector, val label: String, val badge: Int)
    val tabs = listOf(
        Tab(Icons.Outlined.Storefront, t("বাজার", "Market"), 0),
        Tab(Icons.Outlined.ReceiptLong, t("লিস্ট", "Lists"), cartCount),
        Tab(Icons.Outlined.Insights, t("হিসাব", "Spending"), 0),
        Tab(Icons.Outlined.Tune, t("সেটিংস", "Settings"), if (updates.newRelease != null) 1 else 0),
    )
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp).fillMaxWidth()
            .shadow(18.dp, RoundedCornerShape(26.dp), ambientColor = Color.Black.copy(alpha = 0.25f))
            .clip(RoundedCornerShape(26.dp)).background(P.glass)
            .border(1.dp, P.line.copy(alpha = 0.7f), RoundedCornerShape(26.dp)).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        tabs.forEachIndexed { i, tab ->
            val sel = nav.tab == i
            Column(
                Modifier.weight(1f).press { nav.toTab(i) }.clip(RoundedCornerShape(20.dp))
                    .background(if (sel) P.primarySoft else Color.Transparent).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box {
                    Icon(tab.icon, tab.label, tint = if (sel) P.primary else P.ink2, modifier = Modifier.size(24.dp))
                    if (tab.badge > 0) Box(
                        Modifier.align(Alignment.TopEnd).padding(start = 18.dp).height(17.dp).clip(CircleShape).background(P.bad).padding(horizontal = 5.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(digits(if (tab.badge > 99) "99" else tab.badge.toString()), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                }
                Spacer(Modifier.height(2.dp))
                Text(tab.label, style = Type.tiny, color = if (sel) P.primary else P.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
