package bd.shad.seba

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun TripsScreen(data: SebaData) {
    val t = data.trips
    val ctx = LocalContext.current
    var sel by rememberSaveable { mutableIntStateOf(0) }
    val dest = t.destinations.getOrNull(sel)
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(t.destinations.size) { i ->
                    FilterChip(selected = sel == i, onClick = { sel = i }, label = { Text(t.destinations[i].name) })
                }
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                SmallNote(t.intro)
                if (dest != null) {
                    SectionTitle(dest.name)
                    if (dest.distance.isNotBlank()) Text(dest.distance, style = MaterialTheme.typography.bodyMedium)
                    if (dest.note.isNotBlank()) Text(dest.note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        if (dest != null) items(dest.options, key = { dest.id + it.mode + it.name }) { o ->
            Column(Modifier.padding(horizontal = 16.dp)) {
                InfoCard {
                    Text(o.mode.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(o.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 4.dp))
                    KeyValue("From", o.from)
                    KeyValue("Leaves", o.depart)
                    KeyValue("Arrives", o.arrive)
                    KeyValue("Off day", o.offDay)
                    o.fares.forEach { KeyValue(it.item, if (it.tk.firstOrNull()?.isDigit() == true) "Tk ${it.tk}" else it.tk) }
                    if (o.notes.isNotBlank()) Text(o.notes, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                    SmallNote(if (o.source.isNotBlank()) "Source: ${o.source}" else "", Modifier.padding(top = 4.dp))
                }
            }
        }
        item {
            Column(Modifier.padding(16.dp)) {
                SmallNote(t.busRule)
                SectionTitle("Book tickets")
                t.links.forEach { l -> TextButton(onClick = { openUrl(ctx, l.url) }) { Text(l.title) } }
            }
        }
    }
}
