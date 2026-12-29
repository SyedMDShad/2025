package bd.shad.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.map.tools.ToolActivity

/** The Tools tab: every tool has an icon of its own (his choice of Dec 29 2026: no joined ones). The list is in tools/TripPages.kt, ToolActivity. */
@Composable
fun ToolsPage(bar: Int) {
    val ctx = LocalContext.current
    LazyColumn(
        Modifier.fillMaxSize().background(C.page).statusBarsPadding(),
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = with(LocalDensity.current) { bar.toDp() } + 10.dp)
    ) {
        item { Box(Modifier.padding(start = 4.dp)) { Title("Tools") } }
        listOf("Trips", "Time on the road", "Country and weather").forEachIndexed { g, name ->
            item {
                val col = when (g) { 0 -> C.main; 1 -> C.gold; else -> C.green }
                Text(name, Modifier.padding(start = 8.dp, top = 14.dp, bottom = 14.dp), fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth()) {
                    for ((id, label, icon) in ToolActivity.LIST.filter { it[3] == "$g" }) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(68.dp).glassy().raised(21.dp, 5.dp).tap(label) { ctx.startActivity(ToolActivity.open(ctx, id)) }, contentAlignment = Alignment.Center) { Icn(icon, col, 13.dp, lw = 2.1.dp) }
                        Text(label, Modifier.padding(top = 10.dp).height(34.dp), fontSize = tight(12), lineHeight = tight(16), fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 2)
                    }
                }
            }
        }
    }
}
