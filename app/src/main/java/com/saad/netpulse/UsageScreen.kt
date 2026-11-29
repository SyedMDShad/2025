package com.saad.netpulse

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

@Composable
fun UsageScreen() {
    val ctx = LocalContext.current
    var mode by remember { mutableIntStateOf(0) }
    var anchor by remember { mutableStateOf(LocalDate.now()) }
    var scope by remember { mutableStateOf("local") }
    var local by remember { mutableStateOf(listOf<DayRow>()) }
    var remote by remember { mutableStateOf(mapOf<String, List<DayRow>>()) }
    var dayDialog by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            val res = withContext(Dispatchers.IO) {
                try { Collector.collect(ctx, 45) } catch (t: Throwable) { }
                val db = Db.get(ctx)
                db.daily() to db.devices().associateWith { db.remoteDaily(it) }
            }
            local = res.first
            remote = res.second
            delay(20_000)
        }
    }

    val own = Sync.deviceName(ctx)
    val devs = remote.keys.filter { it != own }
    val rows: List<DayRow> = when (scope) {
        "local" -> local
        "all" -> mergeRows(local, devs.flatMap { remote[it] ?: emptyList() })
        else -> remote[scope] ?: emptyList()
    }
    val map = rows.associateBy { it.day }
    val sh = Prefs.i(ctx, "startHour", 0)
    val todayKey = dayOf(System.currentTimeMillis(), sh).toString()
    val today = map[todayKey]
    val buckets = buildBuckets(mode, anchor, map)
    val sumM = buckets.sumOf { it.m }
    val sumW = buckets.sumOf { it.w }
    val active = buckets.count { it.total > 0 }
    val lifetime = rows.sumOf { it.total }
    val since = rows.firstOrNull { it.total > 0 }?.day ?: "-"

    LazyColumn(Modifier.fillMaxWidth()) {
        item { PermissionCard() }
        if (devs.isNotEmpty()) {
            item {
                val opts = ArrayList<Pair<String, String>>()
                opts.add("local" to L.t("This device", "এই ডিভাইস"))
                devs.forEach { opts.add(it to it) }
                opts.add("all" to L.t("All", "সব"))
                Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) { ChipRow(opts, scope) { scope = it } }
            }
        }
        item {
            NCard {
                Text(L.t("Today", "আজ"), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(fmtBytes((today?.total) ?: 0L), fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("● ${L.t("Mobile", "মোবাইল")} ${fmtBytes(today?.m ?: 0L)}", color = MobileColor, fontSize = 14.sp)
                    Text("● Wi-Fi ${fmtBytes(today?.w ?: 0L)}", color = WifiColor, fontSize = 14.sp)
                }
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
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("■ ${L.t("Mobile", "মোবাইল")} ${fmtBytes(sumM)}", color = MobileColor, fontSize = 13.sp)
                    Text("■ Wi-Fi ${fmtBytes(sumW)}", color = WifiColor, fontSize = 13.sp)
                }
                KvRow(L.t("Total", "মোট"), fmtBytes(sumM + sumW))
                KvRow(L.t("Average / active period", "গড় / সক্রিয় সময়"), fmtBytes(if (active == 0) 0L else (sumM + sumW) / active))
            }
        }
        item {
            NCard {
                KvRow(L.t("Lifetime total (kept forever)", "সারাজীবনের মোট (চিরকাল সংরক্ষিত)"), fmtBytes(lifetime))
                KvRow(L.t("Tracking since", "ট্র্যাকিং শুরু"), since)
            }
        }
        val list = buckets.filter { it.total > 0 }.reversed()
        items(list) { b ->
            val title = when (mode) {
                1 -> "W${b.label} · ${b.key}"
                else -> b.key.ifEmpty { b.label }
            }
            NCard(Modifier.clickable(enabled = mode == 0 && scope == "local") { dayDialog = b.key }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(title, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    Text(fmtBytes(b.total), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(fmtBytes(b.m), color = MobileColor, fontSize = 12.sp)
                    Text(fmtBytes(b.w), color = WifiColor, fontSize = 12.sp)
                }
            }
        }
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
                    Text(L.t("Per-app data is recorded for recent days only.", "অ্যাপ-ভিত্তিক হিসাব শুধু সাম্প্রতিক দিনের জন্য রাখা হয়।"))
                } else {
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(labeled) { (name, a) ->
                            Column(Modifier.padding(vertical = 4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(name, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1)
                                    Text(fmtBytes(a.total), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                                Text("📶 ${fmtBytes(a.m)}   Wi-Fi ${fmtBytes(a.w)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
