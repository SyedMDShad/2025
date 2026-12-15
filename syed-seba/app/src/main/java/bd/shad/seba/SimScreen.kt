package bd.shad.seba

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun SimScreen(data: SebaData) {
    val ctx = LocalContext.current
    var sel by rememberSaveable { mutableIntStateOf(0) }
    var type by rememberSaveable { mutableStateOf("All") }
    val op = data.operators.getOrNull(sel) ?: return
    val types = listOf("All") + op.packs.map { it.type }.distinct()
    val packs = op.packs.filter { type == "All" || it.type == type }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(data.operators.size) { i ->
                    FilterChip(selected = sel == i, onClick = { sel = i; type = "All" }, label = { Text(data.operators[i].name) })
                }
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                SmallNote(op.note)
                SectionTitle("Quick codes")
                InfoCard {
                    op.ussd.forEach { u ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(u.label, style = MaterialTheme.typography.bodyMedium)
                                Text(u.value, fontWeight = FontWeight.SemiBold)
                            }
                            IconButton(onClick = { dial(ctx, u.value) }) { Icon(Icons.Filled.Call, "Dial ${u.value}") }
                        }
                    }
                    if (op.care.isNotBlank()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Customer care", style = MaterialTheme.typography.bodyMedium)
                                Text(op.care, fontWeight = FontWeight.SemiBold)
                            }
                            IconButton(onClick = { dial(ctx, op.care) }) { Icon(Icons.Filled.Call, "Call ${op.care}") }
                        }
                    }
                }
                SectionTitle("Packs")
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(types.size) { i -> FilterChip(selected = type == types[i], onClick = { type = types[i] }, label = { Text(types[i]) }) }
            }
        }
        items(packs.size) { i ->
            val p = packs[i]
            Column(Modifier.padding(horizontal = 16.dp)) {
                InfoCard(onClick = if (p.ussd.isNotBlank()) ({ dial(ctx, p.ussd) }) else null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.title, fontWeight = FontWeight.SemiBold)
                            SmallNote(listOf(p.type, p.validity, p.ussd).filter { it.isNotBlank() }.joinToString("  ·  "))
                        }
                        Text(if (p.price.isNotBlank()) "Tk ${p.price}" else "", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(16.dp)) {
                SmallNote("Tap a pack to open the dialer with its code. Nothing is bought until you press call yourself. Prices change often, so check the operator's app before you buy.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    OutlinedButton(onClick = { openUrl(ctx, op.offersUrl.ifBlank { op.site }) }) { Text("All offers") }
                    if (op.appUrl.isNotBlank()) OutlinedButton(onClick = { openUrl(ctx, op.appUrl) }) { Text(op.app.ifBlank { "App" }) }
                }
            }
        }
    }
}
