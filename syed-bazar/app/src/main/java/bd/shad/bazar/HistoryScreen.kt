package bd.shad.bazar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HistoryScreen(nav: Nav) {
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }
    var anchor by remember { mutableStateOf(Clock.today()) }
    var profileId by rememberSaveable { mutableStateOf<String?>(null) }
    val span = Spend.span(period, anchor)
    val lines = Spend.lines(Repo.lists, span, profileId)
    val total = Spend.total(lines)
    val prev = if (period == Period.ALL) null else Spend.total(Spend.lines(Repo.lists, Spend.span(period, Spend.move(period, anchor, -1)), profileId))
    val listsIn = lines.map { it.first }.distinctBy { it.id }.sortedByDescending { it.date }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(headerBrush()).statusBarsPadding().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(t("খরচের হিসাব", "Spending"), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { HeadPill("✨ " + t("সব", "All"), profileId == null) { profileId = null } }
                items(Repo.profiles, key = { it.id }) { p -> HeadPill(p.icon + " " + p.name, profileId == p.id) { profileId = p.id } }
            }
        }
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val ps = listOf(Period.DAY to t("দিন", "Day"), Period.WEEK to t("সপ্তাহ", "Week"), Period.MONTH to t("মাস", "Month"), Period.YEAR to t("বছর", "Year"), Period.ALL to t("আজীবন", "All time"))
                    items(ps) { (p, n) -> Pill(n, period == p, { period = p; anchor = Clock.today() }) }
                }
            }
            item {
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (period != Period.ALL) Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, t("আগের", "Previous"), tint = cs.primary,
                            modifier = Modifier.clip(CircleShape).clickable { anchor = Spend.move(period, anchor, -1) }.padding(8.dp))
                        Text(Spend.label(period, anchor), fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        if (period != Period.ALL) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, t("পরের", "Next"), tint = cs.primary,
                            modifier = Modifier.clip(CircleShape).clickable { anchor = Spend.move(period, anchor, 1) }.padding(8.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(Fmt.money(total), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = cs.primary, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Muted(digits("${listsIn.size}") + t("টা বাজার · ", " bazars · ") + digits("${lines.size}") + t("টা জিনিস", " items"), Modifier.fillMaxWidth().padding(top = 2.dp))
                    if (prev != null) {
                        val diff = total - prev
                        Spacer(Modifier.height(6.dp))
                        Muted(t("আগের ", "Previous ") + periodWord(period) + ": " + Fmt.money(prev) +
                            if (prev > 0 || total > 0) (if (diff >= 0) "  ▲ " else "  ▼ ") + Fmt.money(kotlin.math.abs(diff)) else "", size = 13)
                    }
                }
            }
            if (period == Period.WEEK || period == Period.MONTH || period == Period.YEAR) item { DayBars(period, span, lines) }
            if (profileId == null && Repo.profiles.size > 1 && total > 0) {
                item { SectionTitle(t("কার জন্য কত", "By who it was for")) }
                item {
                    Card {
                        Repo.profiles.forEach { p ->
                            val v = lines.filter { it.first.profileId == p.id }.sumOf { it.second.paid ?: 0.0 }
                            if (v > 0) Bar(p.icon + " " + p.name, v, total, C.Plum)
                        }
                    }
                }
            }
            if (total > 0) {
                item { SectionTitle(t("ক্যাটাগরি অনুযায়ী", "By category")) }
                item {
                    Card {
                        lines.groupBy { it.second.cat }.map { (c, l) -> c to l.sumOf { it.second.paid ?: 0.0 } }.sortedByDescending { it.second }.forEach { (c, v) ->
                            val cat = Catalog.category(c)
                            Bar((cat?.icon ?: "📝") + " " + (cat?.name ?: t("অন্যান্য", "Other")), v, total, C.Leaf)
                        }
                    }
                }
                item { SectionTitle(t("সবচেয়ে বেশি খরচ", "Biggest spends")) }
                item {
                    Card {
                        lines.groupBy { it.second.itemId ?: ("t:" + it.second.text) }.map { (_, l) -> l.first().second.name to l.sumOf { it.second.paid ?: 0.0 } }
                            .sortedByDescending { it.second }.take(10).forEach { (n, v) -> KeyValue(n, Fmt.money(v)) }
                    }
                }
            }
            item { SectionTitle(t("বাজারগুলো", "Bazars")) }
            if (listsIn.isEmpty()) item { Card { Muted(t("এই সময়ে কোনো খরচ লেখা নেই। লিস্টে জিনিস কেনার সময় কত দিলেন লিখলে এখানে আসবে।", "Nothing spent in this time. What you pay when ticking items on a list shows here.")) } }
            items(listsIn, key = { it.id }) { s -> ListCard(s) { nav.open(Screen.ListDetail(s.id)) } }
            item { Credit() }
        }
    }
}

private fun periodWord(p: Period) = when (p) { Period.DAY -> t("দিন", "day"); Period.WEEK -> t("সপ্তাহ", "week"); Period.MONTH -> t("মাস", "month"); else -> t("বছর", "year") }

@Composable
private fun HeadPill(text: String, sel: Boolean, onClick: () -> Unit) {
    Text(text, color = if (sel) C.Deep else Color.White, fontSize = 14.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) C.Mint else Color.White.copy(alpha = 0.14f)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp))
}

@Composable
fun Bar(label: String, value: Double, max: Double, color: Color) {
    Column(Modifier.padding(vertical = 5.dp)) {
        Row {
            Text(label, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(Fmt.money(value), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(cs.surfaceVariant)) {
            Box(Modifier.fillMaxWidth((value / max).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(color))
        }
    }
}

/** Small bar chart: each day of the week or month, or each month of the year. */
@Composable
private fun DayBars(period: Period, span: Span, lines: List<Pair<ShopList, ListItem>>) {
    val buckets: List<Pair<String, Double>> = if (period == Period.YEAR) {
        (1..12).map { m -> Fmt.monthName(m).take(if (Lang.bangla) 3 else 3) to lines.filter { it.first.date.monthValue == m }.sumOf { it.second.paid ?: 0.0 } }
    } else {
        generateSequence(span.from) { it.plusDays(1) }.takeWhile { !it.isAfter(span.to) }.map { d ->
            digits("${d.dayOfMonth}") to lines.filter { it.first.date == d }.sumOf { it.second.paid ?: 0.0 }
        }.toList()
    }
    val max = buckets.maxOfOrNull { it.second } ?: 0.0
    if (max <= 0) return
    Card {
        Row(Modifier.fillMaxWidth().height(120.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            buckets.forEach { (_, v) ->
                Box(Modifier.weight(1f).fillMaxHeight((v / max).toFloat().coerceIn(0.01f, 1f)).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    .background(if (v > 0) C.Leaf else cs.surfaceVariant))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            buckets.forEachIndexed { i, (l, _) ->
                val show = buckets.size <= 12 || i % 5 == 0 || i == buckets.lastIndex
                Text(if (show) l else "", fontSize = 9.sp, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f), maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}
