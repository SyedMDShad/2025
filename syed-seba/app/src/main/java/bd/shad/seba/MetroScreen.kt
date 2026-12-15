package bd.shad.seba

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
fun MetroScreen(data: SebaData) {
    val m = data.metro
    val ctx = LocalContext.current
    var a by rememberSaveable { mutableIntStateOf(0) }
    var b by rememberSaveable { mutableIntStateOf(m.stations.lastIndex) }
    var picking by remember { mutableIntStateOf(0) }
    val items = remember(m) { m.stations.mapIndexed { i, s -> PickItem(i.toString(), s.en, s.bn) } }
    fun name(i: Int) = m.stations.getOrNull(i)?.let { "${it.en}  ·  ${it.bn}" } ?: ""
    fun fare(i: Int, j: Int): Int? = if (i == j) 0 else m.fares.getOrNull(i)?.getOrNull(j)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(m.line, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                PickBox("From", name(a), "", { picking = 1 })
                Spacer(Modifier.height(8.dp))
                PickBox("To", name(b), "", { picking = 2 })
            }
            IconButton(onClick = { val t = a; a = b; b = t }) { Icon(Icons.Filled.SwapVert, "Swap") }
        }
        Spacer(Modifier.height(8.dp))
        InfoCard {
            val f = fare(a, b)
            if (a == b) Text("Pick two different stations")
            else if (f == null) Text(m.fareMissing)
            else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Single ticket", style = MaterialTheme.typography.bodyMedium)
                        Text("Tk $f", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("MRT / Rapid Pass", style = MaterialTheme.typography.bodyMedium)
                        Text("Tk ${(f * (100 - m.passDiscount) / 100.0).roundToInt()}", style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
        SmallNote(m.fareRule, Modifier.padding(top = 4.dp))

        SectionTitle("From ${m.stations.getOrNull(a)?.en ?: ""} to every station")
        InfoCard {
            m.stations.forEachIndexed { j, s ->
                if (j == a) return@forEachIndexed
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text("${s.en}  ·  ${s.bn}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(fare(a, j)?.let { "Tk $it" } ?: "Check", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        SectionTitle("Train hours")
        InfoCard {
            m.hours.forEach { KeyValue(it.label, it.value) }
            SmallNote("Source: ${m.hoursSource}", Modifier.padding(top = 6.dp))
        }
        SectionTitle("Good to know")
        InfoCard { m.rules.forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) } }
        m.links.forEach { l -> TextButton(onClick = { openUrl(ctx, l.url) }) { Text(l.title) } }
        Spacer(Modifier.height(16.dp))
    }

    if (picking != 0) {
        PickerDialog(if (picking == 1) "From station" else "To station", items, onPick = {
            val i = it.key.toInt(); if (picking == 1) a = i else b = i; picking = 0
        }, onDismiss = { picking = 0 })
    }
}
