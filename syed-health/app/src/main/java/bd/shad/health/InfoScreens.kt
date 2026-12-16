package bd.shad.health

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun InfoScreen(s: AppState) {
    var q by rememberSaveable { mutableStateOf("") }
    val list = remember(q) { s.info.withIndex().filter { it.value.matches(q) } }
    PageColumn {
        LargeTitle("Med Info", "ওষুধের তথ্য")
        SearchBox(q, { q = it }, "Search by name, e.g. Napa or Paracetamol")
        Spacer(Modifier.height(12.dp))
        InfoNote()
        Spacer(Modifier.height(16.dp))
        if (s.info.isEmpty()) SmallNote("The medicine list could not be opened.")
        else if (list.isEmpty()) SmallNote("No medicine found for \"$q\". Try the generic name printed on the strip.", Modifier.padding(start = 4.dp))
        list.forEachIndexed { k, (i, m) ->
            GroupRow(k == 0, k == list.lastIndex, onClick = { s.open(Page.InfoDetail(i)) }) {
                Bubble(Icons.Filled.Medication)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.generic, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    SmallNote(listOfNotNull(m.brands.take(4).joinToString(", ").ifBlank { null }, m.group.ifBlank { null }).joinToString(" · "))
                }
                Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TabBarSpace()
    }
}

@Composable
fun InfoNote() {
    GlassCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Info, null, tint = WarnColor, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(MedInfo.NOTE, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
fun InfoDetailScreen(s: AppState, index: Int) {
    val m = s.info.getOrNull(index)
    if (m == null) { LaunchedEffect(Unit) { s.back() }; return }
    PageColumn {
        PageHeader(m.generic, m.group, onBack = { s.back() })
        if (m.brands.isNotEmpty()) {
            SectionLabel("Common brand names")
            FlowChips(m.brands, { false }, {})
            Spacer(Modifier.height(16.dp))
        }
        InfoSection(Icons.Filled.Healing, "কী কাজে লাগে", m.use)
        InfoSection(Icons.Filled.Schedule, "বড়দের সাধারণ মাত্রা (লেবেলে যেমন লেখা থাকে)", m.dose)
        InfoSection(Icons.Filled.SentimentDissatisfied, "পার্শ্বপ্রতিক্রিয়া", m.side)
        InfoSection(Icons.Filled.WarningAmber, "সাবধানতা", m.warn, WarnColor)
        Spacer(Modifier.height(4.dp))
        InfoNote()
        Spacer(Modifier.height(8.dp))
        SmallNote("শিশুদের জন্য মাত্রা ওজন অনুযায়ী আলাদা হয়। শিশুকে দেওয়ার আগে ডাক্তার বা ফার্মাসিস্টকে জিজ্ঞেস করুন।",
            Modifier.padding(horizontal = 4.dp))
        BottomSpace()
    }
}

@Composable
private fun InfoSection(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String,
                        tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary) {
    if (text.isBlank()) return
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        Spacer(Modifier.height(8.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
    Spacer(Modifier.height(12.dp))
}
