package bd.shad.seba

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun MetroScreen(data: SebaData, pad: PaddingValues, settingsBadge: Boolean, onSettings: () -> Unit) {
    val m = data.metro
    val ctx = LocalContext.current
    var a by rememberSaveable { mutableIntStateOf(0) }
    var b by rememberSaveable { mutableIntStateOf(m.stations.lastIndex) }
    val picker = LocalPicker.current
    val items = remember(m) { m.stations.mapIndexed { i, s -> PickItem(i.toString(), s.en, s.bn) } }
    fun fare(i: Int, j: Int): Int? = if (i == j) 0 else m.fares.getOrNull(i)?.getOrNull(j)
    val st = m.stations

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = pad) {
        item {
            LargeTitle("Metro Rail", m.line) { GlassCircleButton(Icons.Filled.Settings, "Settings", onSettings, badge = settingsBadge) }
            RouteFields(st.getOrNull(a)?.en ?: "", st.getOrNull(a)?.bn ?: "", st.getOrNull(b)?.en ?: "", st.getOrNull(b)?.bn ?: "", "Choose a station",
                onFrom = { picker.open("From station", items) { a = it.key.toInt() } },
                onTo = { picker.open("To station", items) { b = it.key.toInt() } }, onSwap = { val t = a; a = b; b = t }) {
                SoftDivider()
                Spacer(Modifier.height(14.dp))
                val f = fare(a, b)
                when {
                    a == b -> Text("Pick two different stations", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    f == null -> Text(m.fareMissing, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> Row(verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) {
                            Text("SINGLE TICKET", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FareText(f.toString(), big = true)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("WITH MRT / RAPID PASS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FareText((f * (100 - m.passDiscount) / 100.0).roundToInt().toString())
                            Text("${abs(b - a)} stations", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            SectionLabel("Stations")
            GlassCard(padding = 0.dp) {
                Spacer(Modifier.height(6.dp))
                st.forEachIndexed { j, s ->
                    val f = fare(a, j)
                    StopRow(s.en, s.bn, j, st.lastIndex, min(a, b), max(a, b),
                        trailing = when { j == a -> "You"; f == null -> "Tk ?"; else -> "Tk $f" },
                        onClick = { if (j != a) b = j })
                }
                Spacer(Modifier.height(6.dp))
            }
            if (st.indices.any { it != a && fare(a, it) == null })
                SmallNote("Tk ? means the fare from ${st.getOrNull(a)?.en ?: "here"} is not in any reliable published chart yet. Check the ticket machine at the station.",
                    Modifier.padding(horizontal = 4.dp, vertical = 10.dp))
            SmallNote(m.fareRule, Modifier.padding(horizontal = 4.dp, vertical = 10.dp))

            SectionLabel("Train hours")
            GlassCard(padding = 16.dp) {
                m.hours.forEachIndexed { i, h ->
                    if (i > 0) SoftDivider(Modifier.padding(vertical = 8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Bubble(Icons.Filled.Schedule, size = 34.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(h.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        Text(h.value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.padding(start = 12.dp).weight(1.3f, fill = false))
                    }
                }
                SmallNote("Source: ${m.hoursSource}", Modifier.padding(top = 10.dp))
            }

            if (m.rules.isNotEmpty()) {
                SectionLabel("Good to know")
                GlassCard(padding = 16.dp) {
                    m.rules.forEach { r ->
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Text("•", color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(16.dp))
                            Text(r, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
            if (m.links.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                GlassCard(padding = 0.dp) {
                    m.links.forEachIndexed { i, l ->
                        if (i > 0) SoftDivider(Modifier.padding(start = 16.dp))
                        Row(Modifier.fillMaxWidth().clickable { openUrl(ctx, l.url) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(l.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

}

