package bd.shad.bazar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

/** Lifetime spending: by day, week, month, year or all time; per profile or together. */
@Composable
fun HistoryScreen(nav: Nav) {
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }
    var anchor by remember { mutableStateOf(Clock.today()) }
    var profile by rememberSaveable { mutableStateOf<String?>(null) }
    val span = Spend.span(period, anchor)
    val lines = Spend.lines(Repo.lists, span, profile)
    val total = Spend.total(lines)
    val prevTotal = if (period == Period.ALL) null else Spend.total(Spend.lines(Repo.lists, Spend.span(period, Spend.move(period, anchor, -1)), profile))

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 18.dp, end = 18.dp, top = 10.dp)) {
            Text(t("খরচের হিসাব", "Spending"), style = Type.h1.copy(fontWeight = FontWeight.ExtraBold))
            Spacer(Modifier.height(12.dp))
            Segmented(listOf(t("দিন", "Day"), t("সপ্তাহ", "Week"), t("মাস", "Month"), t("বছর", "Year"), t("আজীবন", "All")), period.ordinal,
                { period = Period.entries[it]; anchor = Clock.today() })
        }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Chip(t("সবাই", "Everyone"), profile == null, { profile = null }, lead = "👥") }
                    items(Repo.profiles, key = { it.id }) { p -> Chip(p.name, profile == p.id, { profile = p.id }, lead = p.icon) }
                }
            }
            item { Hero(period, anchor, total, prevTotal, { anchor = Spend.move(period, anchor, it) }) }
            if (period != Period.DAY && total > 0) item { Bars(period, span, lines) }
            if (lines.isEmpty()) item {
                EmptyState("📒", t("এই সময়ে কোনো খরচ লেখা নেই", "No spending recorded here"),
                    t("লিস্টে জিনিস কেনা হলে টিক দিয়ে কত দিলেন লিখুন, এখানে নিজে থেকেই হিসাব হবে।", "When you tick an item bought on a list and enter what you paid, it's counted here."))
            } else {
                item { Breakdown(lines, total) }
                if (profile == null && Repo.profiles.size > 1) item { ByProfile(lines, total) }
                item { TopItems(lines) }
                item { SectionHeader(t("এই সময়ের বাজার", "Bazars in this period")) }
                val lists = lines.map { it.first }.distinctBy { it.id }.sortedByDescending { it.date }
                items(lists, key = { it.id }) { s -> ListCard(s) { nav.open(Screen.ListDetail(s.id)) } }
            }
        }
    }
}

@Composable
private fun Hero(period: Period, anchor: LocalDate, total: Double, prev: Double?, onMove: (Long) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(P.primary).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (period != Period.ALL) RoundIcon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, { onMove(-1) }, size = 38.dp, bg = P.onPrimary.copy(alpha = 0.14f), tint = P.onPrimary, desc = t("আগে", "Earlier"))
            Text(Spend.label(period, anchor), style = Type.title, color = P.onPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (period != Period.ALL) RoundIcon(Icons.AutoMirrored.Filled.KeyboardArrowRight, { onMove(1) }, size = 38.dp, bg = P.onPrimary.copy(alpha = 0.14f), tint = P.onPrimary, desc = t("পরে", "Later"))
        }
        Spacer(Modifier.height(14.dp))
        Text(t("মোট খরচ", "Total spent"), style = Type.small, color = P.onPrimary.copy(alpha = 0.75f), modifier = Modifier.align(Alignment.CenterHorizontally))
        RollingText(Fmt.money(Math.round(total).toDouble()), Type.display.copy(fontSize = 40.sp), P.onPrimary, Modifier.align(Alignment.CenterHorizontally))
        if (prev != null) {
            Spacer(Modifier.height(6.dp))
            val diff = total - prev
            val txt = when {
                prev <= 0 && total <= 0 -> t("আগের সময়েও খরচ ছিল না", "Nothing in the period before either")
                prev <= 0 -> t("আগের সময়ে খরচ ছিল না", "Nothing in the period before")
                Math.abs(diff) < 1 -> t("আগের সময়ের সমান", "Same as the period before")
                diff > 0 -> "↑ " + Fmt.money(Math.round(diff).toDouble()) + t(" বেশি, আগের চেয়ে", " more than the period before") + digits(" (${Math.round(diff / prev * 100)}%)")
                else -> "↓ " + Fmt.money(Math.round(-diff).toDouble()) + t(" কম, আগের চেয়ে", " less than the period before") + digits(" (${Math.round(-diff / prev * 100)}%)")
            }
            Text(txt, style = Type.small.copy(fontWeight = FontWeight.SemiBold), color = P.onPrimary.copy(alpha = 0.9f), textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth())
        }
    }
}


/** Bars for each day of the week or month, each month of the year, or each year. */
@Composable
private fun Bars(period: Period, span: Span, lines: List<Pair<ShopList, ListItem>>) {
    val (labels, values) = remember(period, span, lines) {
        when (period) {
            Period.WEEK -> (0..6).map { span.from.plusDays(it.toLong()) }.let { days ->
                days.map { Fmt.dayName(it).take(if (Lang.bangla) 2 else 3) } to days.map { d -> lines.filter { it.first.date == d }.sumOf { it.second.paid ?: 0.0 } }
            }
            Period.MONTH -> (1..span.to.dayOfMonth).let { ds ->
                ds.map { if (it == 1 || it % 5 == 0) digits("$it") else "" } to ds.map { d -> lines.filter { it.first.date.dayOfMonth == d }.sumOf { it.second.paid ?: 0.0 } }
            }
            Period.YEAR -> (1..12).let { ms ->
                ms.map { Fmt.monthName(it).take(if (Lang.bangla) 3 else 3) } to ms.map { m -> lines.filter { it.first.date.monthValue == m }.sumOf { it.second.paid ?: 0.0 } }
            }
            else -> {
                val years = lines.map { it.first.date.year }.distinct().sorted().ifEmpty { listOf(Clock.today().year) }
                val ys = (years.first()..years.last()).toList().takeLast(8)
                ys.map { digits("$it") } to ys.map { y -> lines.filter { it.first.date.year == y }.sumOf { it.second.paid ?: 0.0 } }
            }
        }
    }
    val max = values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val grow = remember { Animatable(0f) }
    LaunchedEffect(period, span) { grow.snapTo(0f); grow.animateTo(1f, tween(600)) }
    val bar = P.primary; val faint = P.surface2; val peak = P.accent
    Panel {
        Text(t("সময়ের সাথে খরচ", "Spending over time"), style = Type.title)
        Spacer(Modifier.height(12.dp))
        Canvas(Modifier.fillMaxWidth().height(130.dp)) {
            val n = values.size
            val slot = size.width / n
            val w = (slot * 0.62f).coerceAtMost(28.dp.toPx())
            values.forEachIndexed { i, v ->
                val x = i * slot + (slot - w) / 2
                drawRoundRect(faint, Offset(x, 0f), Size(w, size.height), CornerRadius(w / 2))
                if (v > 0) {
                    val h = (size.height * (v / max).toFloat() * grow.value).coerceAtLeast(w)
                    drawRoundRect(if (v == max) peak else bar, Offset(x, size.height - h), Size(w, h), CornerRadius(w / 2))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        if (labels.size > 12) {
            // A month has too many days for a label under each bar: mark the 1st, 10th, 20th and the last day.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(1, 10, 20, labels.size).forEach { Text(digits("$it"), style = Type.tiny, color = P.ink3) }
            }
        } else Row(Modifier.fillMaxWidth()) {
            labels.forEach { l -> Text(l, style = Type.tiny, color = P.ink3, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Breakdown(lines: List<Pair<ShopList, ListItem>>, total: Double) {
    val byCat = lines.groupBy { it.second.cat }.mapValues { e -> e.value.sumOf { it.second.paid ?: 0.0 } }.entries.sortedByDescending { it.value }
    Panel {
        Text(t("কোন খাতে কত", "By food group"), style = Type.title)
        Spacer(Modifier.height(12.dp))
        // One stacked bar for the whole period, then a row per group.
        Row(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape)) {
            byCat.forEachIndexed { i, e -> Box(Modifier.weight((e.value / total).toFloat().coerceAtLeast(0.01f)).height(12.dp).background(C.CHART[i % C.CHART.size])) }
        }
        Spacer(Modifier.height(12.dp))
        byCat.take(8).forEachIndexed { i, e ->
            val c = Catalog.category(e.key)
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Dot(C.CHART[i % C.CHART.size], 10.dp)
                Spacer(Modifier.width(10.dp))
                Text((c?.icon ?: "📝") + " " + (c?.name ?: t("অন্যান্য", "Other")), style = Type.small.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
                Text(digits("${Math.round(e.value / total * 100)}%"), style = Type.small, color = P.ink3)
                Spacer(Modifier.width(10.dp))
                Text(Fmt.money(Math.round(e.value).toDouble()), style = Type.small.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}

@Composable
private fun ByProfile(lines: List<Pair<ShopList, ListItem>>, total: Double) {
    val by = lines.groupBy { it.first.profileId }.mapValues { e -> e.value.sumOf { it.second.paid ?: 0.0 } }.entries.sortedByDescending { it.value }
    Panel {
        Text(t("কার জন্য কত", "By profile"), style = Type.title)
        Spacer(Modifier.height(10.dp))
        by.forEach { e ->
            val p = Repo.profile(e.key)
            Column(Modifier.padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text((p?.icon ?: "👤") + " " + (p?.name ?: "—"), style = Type.small.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
                    Text(Fmt.money(Math.round(e.value).toDouble()), style = Type.small.copy(fontWeight = FontWeight.Bold))
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(P.surface2)) {
                    Box(Modifier.fillMaxWidth((e.value / total).toFloat().coerceIn(0.02f, 1f)).height(8.dp).clip(CircleShape).background(C.Plum))
                }
            }
        }
    }
}

@Composable
private fun TopItems(lines: List<Pair<ShopList, ListItem>>) {
    val top = lines.groupBy { it.second.itemId ?: ("text:" + it.second.text) }.map { e -> e.value.first().second to e.value.sumOf { it.second.paid ?: 0.0 } }
        .sortedByDescending { it.second }.take(5)
    Panel {
        Text(t("সবচেয়ে বেশি খরচ", "Biggest spends"), style = Type.title)
        Spacer(Modifier.height(6.dp))
        top.forEach { (l, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Thumb(l.item, size = 36.dp, radius = 10.dp)
                Spacer(Modifier.width(10.dp))
                Text(l.name, style = Type.small.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Fmt.money(Math.round(v).toDouble()), style = Type.small.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}
