package com.saad.netpulse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

fun mergeRows(a: List<DayRow>, b: List<DayRow>): List<DayRow> =
    (a + b).groupBy { it.day }.map { (k, v) -> DayRow(k, v.sumOf { it.m }, v.sumOf { it.w }) }.sortedBy { it.day }

private fun sumPrefix(map: Map<String, DayRow>, prefix: String): Pair<Long, Long> {
    var m = 0L
    var w = 0L
    for ((k, r) in map) if (k.startsWith(prefix)) { m += r.m; w += r.w }
    return m to w
}

fun buildBuckets(mode: Int, anchor: LocalDate, map: Map<String, DayRow>): List<Bk> {
    val out = ArrayList<Bk>()
    when (mode) {
        0 -> {
            val ym = YearMonth.from(anchor)
            for (d in 1..ym.lengthOfMonth()) {
                val dt = ym.atDay(d)
                val r = map[dt.toString()]
                out.add(Bk("$d", r?.m ?: 0L, r?.w ?: 0L, dt.toString()))
            }
        }
        1 -> {
            var s = LocalDate.of(anchor.year, 1, 1).with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY))
            var n = 1
            while (s.year <= anchor.year) {
                var m = 0L
                var w = 0L
                for (k in 0..6) {
                    val d = s.plusDays(k.toLong())
                    val r = map[d.toString()]
                    if (r != null && d.year == anchor.year) { m += r.m; w += r.w }
                }
                out.add(Bk("$n", m, w, s.toString()))
                s = s.plusWeeks(1)
                n++
            }
        }
        2 -> {
            for (mo in 1..12) {
                val pre = YearMonth.of(anchor.year, mo).toString()
                val (m, w) = sumPrefix(map, pre)
                out.add(Bk(Month.of(mo).getDisplayName(TextStyle.SHORT, Locale.ENGLISH), m, w, pre))
            }
        }
        else -> {
            val years = map.keys.mapNotNull { it.take(4).toIntOrNull() }
            val now = LocalDate.now().year
            val lo = years.minOrNull() ?: now
            val hi = maxOf(now, years.maxOrNull() ?: now)
            for (y in lo..hi) {
                val (m, w) = sumPrefix(map, "$y-")
                out.add(Bk("$y", m, w, "$y"))
            }
        }
    }
    return out
}

private val fDay = java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)
private val fMonth = java.time.format.DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)
private val fShort = java.time.format.DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)

private fun sumRange(map: Map<String, DayRow>, from: LocalDate, to: LocalDate): Pair<Long, Long> {
    var m = 0L
    var w = 0L
    var d = from
    while (!d.isAfter(to)) {
        val r = map[d.toString()]
        if (r != null) { m += r.m; w += r.w }
        d = d.plusDays(1)
    }
    return m to w
}

@Composable
fun TRow(a: String, m: String, w: String, t: String, bold: Boolean = false, shade: Boolean = false, mod: Modifier = Modifier) {
    val bg = if (shade) MaterialTheme.colorScheme.surfaceVariant else androidx.compose.ui.graphics.Color.Transparent
    Row(mod.fillMaxWidth().background(bg).padding(horizontal = 12.dp, vertical = 3.dp)) {
        val fw = if (bold) FontWeight.Bold else FontWeight.Normal
        Text(a, Modifier.weight(1.35f), fontSize = 12.sp, fontWeight = fw, maxLines = 1)
        Text(m, Modifier.weight(1f), fontSize = 12.sp, fontWeight = fw, textAlign = TextAlign.End, color = MobileColor)
        Text(w, Modifier.weight(1f), fontSize = 12.sp, fontWeight = fw, textAlign = TextAlign.End, color = WifiColor)
        Text(t, Modifier.weight(1f), fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
    }
}

@Composable
fun UsageScreen() {
    val ctx = LocalContext.current
    var mode by remember { mutableIntStateOf(0) }
    var anchor by remember { mutableStateOf(LocalDate.now()) }
    var scope by remember { mutableStateOf("phone") }
    var local by remember { mutableStateOf(listOf<DayRow>()) }
    var remote by remember { mutableStateOf(mapOf<String, List<DayRow>>()) }
    var devList by remember { mutableStateOf(listOf<Dev>()) }
    var dayDialog by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        var lastFull = 0L
        while (true) {
            val full = System.currentTimeMillis() - lastFull > 300_000L
            if (full) lastFull = System.currentTimeMillis()
            val res = withContext(Dispatchers.IO) {
                try { Traffic.tick(ctx) } catch (t: Throwable) { }
                try { Collector.collect(ctx, if (full) 45 else 1) } catch (t: Throwable) { }
                val db = Db.get(ctx)
                val devs = db.devices()
                Triple(db.daily(), devs, devs.associate { it.name to db.remoteDaily(it.name) })
            }
            local = res.first
            devList = res.second
            remote = res.third
            delay(5_000)
        }
    }

    val own = Sync.deviceName(ctx)
    val others = devList.filter { it.name != own }
    val phoneRows = mergeRows(local, others.filter { it.kind == "phone" }.flatMap { remote[it.name] ?: emptyList() })
    val pcRows = mergeRows(emptyList(), others.filter { it.kind == "pc" }.flatMap { remote[it.name] ?: emptyList() })
    val rows: List<DayRow> = when (scope) {
        "phone" -> phoneRows
        "pc" -> pcRows
        else -> mergeRows(phoneRows, pcRows)
    }
    val map = rows.associateBy { it.day }
    val todayD = LocalDate.now()
    val buckets = buildBuckets(mode, anchor, map)
    val sumM = buckets.sumOf { it.m }
    val sumW = buckets.sumOf { it.w }
    val lifetime = rows.sumOf { it.total }
    val since = rows.firstOrNull { it.total > 0 }?.day ?: "-"
    val wifiName = if (scope == "pc") "LAN/Wi-Fi" else "WiFi"

    LazyColumn(Modifier.fillMaxWidth()) {
        item { PermissionCard() }
        item {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                ChipRow(
                    listOf("phone" to L.t("Only phone", "শুধু ফোন"), "pc" to L.t("Only PC", "শুধু PC"), "both" to L.t("Both", "দুটো একসাথে")),
                    scope
                ) { scope = it }
            }
        }
        item {
            val t = sumRange(map, todayD, todayD)
            val w7 = sumRange(map, todayD.minusDays(6), todayD)
            val w30 = sumRange(map, todayD.minusDays(29), todayD)
            val mo = sumRange(map, todayD.withDayOfMonth(1), todayD)
            NCard {
                TRow("", L.t("Mobile", "মোবাইল"), wifiName, L.t("Total", "মোট"), bold = true)
                TRow(L.t("Today", "আজ"), fmtBytes(t.first), fmtBytes(t.second), fmtBytes(t.first + t.second), shade = true)
                TRow(L.t("Last 7 days", "শেষ ৭ দিন"), fmtBytes(w7.first), fmtBytes(w7.second), fmtBytes(w7.first + w7.second))
                TRow(L.t("Last 30 days", "শেষ ৩০ দিন"), fmtBytes(w30.first), fmtBytes(w30.second), fmtBytes(w30.first + w30.second), shade = true)
                TRow(L.t("This month", "এই মাস"), fmtBytes(mo.first), fmtBytes(mo.second), fmtBytes(mo.first + mo.second))
            }
        }
        item { PackCard(local) }
        item {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                ChipRow(
                    listOf("0" to L.t("Daily", "দৈনিক"), "1" to L.t("Weekly", "সাপ্তাহিক"),
                        "2" to L.t("Monthly", "মাসিক"), "3" to L.t("Yearly", "বাৎসরিক")),
                    mode.toString()
                ) { mode = it.toInt() }
            }
        }
        item {
            NCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    if (mode != 3) {
                        IconButton(onClick = { anchor = if (mode == 0) anchor.minusMonths(1) else anchor.minusYears(1) }) {
                            Icon(Icons.Filled.KeyboardArrowLeft, null)
                        }
                    } else Spacer(Modifier.width(48.dp))
                    Text(
                        when (mode) {
                            0 -> "${Month.from(anchor).getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${anchor.year}"
                            3 -> L.t("All time", "সর্বমোট")
                            else -> "${anchor.year}"
                        }, fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    if (mode != 3) {
                        IconButton(onClick = { anchor = if (mode == 0) anchor.plusMonths(1) else anchor.plusYears(1) }) {
                            Icon(Icons.Filled.KeyboardArrowRight, null)
                        }
                    } else Spacer(Modifier.width(48.dp))
                }
                StackedBars(buckets)
                KvRow(L.t("Lifetime total (kept forever)", "সারাজীবনের মোট (চিরকাল সংরক্ষিত)"), fmtBytes(lifetime))
                KvRow(L.t("Tracking since", "ট্র্যাকিং শুরু"), since)
            }
        }
        item {
            Column(Modifier.padding(top = 6.dp)) {
                TRow("", L.t("Mobile", "মোবাইল"), wifiName, L.t("Total", "মোট"), bold = true)
                TRow(L.t("Period total", "সময়ের মোট"), fmtBytes(sumM), fmtBytes(sumW), fmtBytes(sumM + sumW), bold = true, shade = true)
            }
        }
        val list = buckets.filter { it.total > 0 }.reversed()
        itemsIndexed(list) { i, b ->
            val title = try {
                when (mode) {
                    0 -> LocalDate.parse(b.key).format(fDay)
                    1 -> "W${b.label}  ${LocalDate.parse(b.key).format(fShort)}"
                    2 -> YearMonth.parse(b.key).format(fMonth)
                    else -> b.label
                }
            } catch (t: Throwable) { b.key }
            TRow(title, fmtBytes(b.m), fmtBytes(b.w), fmtBytes(b.total), shade = i % 2 == 0,
                mod = Modifier.clickable(enabled = mode == 0 && scope == "phone") { dayDialog = b.key })
        }
        item { DevFooter() }
    }

    dayDialog?.let { day ->
        var apps by remember(day) { mutableStateOf(listOf<AppRow>()) }
        LaunchedEffect(day) { apps = withContext(Dispatchers.IO) { Db.get(ctx).apps(day) } }
        val labeled = remember(apps) { apps.map { Collector.appLabel(ctx, it.pkg) to it } }
        AlertDialog(
            onDismissRequest = { dayDialog = null },
            confirmButton = { TextButton(onClick = { dayDialog = null }) { Text("OK") } },
            title = { Text(day) },
            text = {
                if (labeled.isEmpty()) {
                    Text(L.t("Per-app data needs Usage access and is kept for recent days only.", "অ্যাপ-ভিত্তিক হিসাবের জন্য Usage access লাগে, আর শুধু সাম্প্রতিক দিনের জন্য থাকে।"))
                } else {
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(labeled) { (name, a) ->
                            Column(Modifier.padding(vertical = 4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(name, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1)
                                    Text(fmtBytes(a.total), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                                Text("Mobile ${fmtBytes(a.m)}   Wi-Fi ${fmtBytes(a.w)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        )
    }
}

@Composable
fun PackCard(local: List<DayRow>) {
    val ctx = LocalContext.current
    val packMb = Prefs.l(ctx, "packMb", 0L)
    if (packMb <= 0L) return
    val startStr = Prefs.s(ctx, "packStart", "")
    val days = Prefs.l(ctx, "packDays", 30L).toInt()
    val start = try { LocalDate.parse(startStr) } catch (t: Throwable) { return }
    val used = local.filter { it.day >= start.toString() }.sumOf { it.m }
    val pack = packMb * 1024L * 1024L
    val left = (pack - used).coerceAtLeast(0L)
    val end = start.plusDays(days.toLong())
    val daysLeft = ChronoUnit.DAYS.between(LocalDate.now(), end).coerceAtLeast(0L)
    NCard {
        Title(L.t("Data pack", "ডেটা প্যাক"))
        KvRow(L.t("Used / Pack", "ব্যবহৃত / প্যাক"), "${fmtBytes(used)} / ${fmtBytes(pack)}")
        KvRow(L.t("Remaining", "বাকি"), fmtBytes(left))
        KvRow(L.t("Expires", "মেয়াদ শেষ"), "$end  ($daysLeft ${L.t("days", "দিন")})")
        if (daysLeft > 0) KvRow(L.t("Safe daily budget", "প্রতিদিনের নিরাপদ বাজেট"), fmtBytes(left / daysLeft))
    }
}
