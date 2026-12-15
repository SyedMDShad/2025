package bd.shad.seba

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
fun GovtScreen(data: SebaData) {
    var openId by rememberSaveable { mutableStateOf("") }
    val open = data.services.firstOrNull { it.id == openId }
    if (open != null) {
        BackHandler { openId = "" }
        ServiceDetail(open) { openId = "" }
    } else {
        ServiceList(data) { openId = it }
    }
}

@Composable
private fun ServiceList(data: SebaData, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    var q by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf("All") }
    val cats = listOf("All") + data.services.map { it.category }.distinct() + "Helplines"
    val list = data.services.filter { s ->
        (cat == "All" || s.category == cat) &&
            (q.isBlank() || s.title.contains(q.trim(), true) || s.description.contains(q.trim(), true) || s.category.contains(q.trim(), true))
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                SearchField(q, { q = it }, "Search NID, passport, land...")
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(cats.size) { i -> FilterChip(selected = cat == cats[i], onClick = { cat = cats[i] }, label = { Text(cats[i]) }) }
            }
        }
        if (cat != "Helplines") items(list, key = { it.id }) { s ->
            Column(Modifier.padding(horizontal = 16.dp)) {
                InfoCard(onClick = { onOpen(s.id) }) {
                    Text(s.category.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text(s.title, fontWeight = FontWeight.SemiBold)
                    SmallNote(s.description, Modifier.padding(top = 2.dp))
                }
            }
        }
        if (cat == "All" || cat == "Helplines") {
            item { SectionTitle("Helplines", Modifier.padding(horizontal = 16.dp)) }
            items(data.helplines, key = { "h" + it.number }) { h ->
                Column(Modifier.padding(horizontal = 16.dp)) {
                    InfoCard(onClick = { dial(ctx, h.number) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(h.number, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(110.dp))
                            Text(h.purpose, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Icon(Icons.Filled.Call, "Call ${h.number}")
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun ServiceDetail(s: Service, onBack: () -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) { Text("‹  All services") }
        Text(s.title, style = MaterialTheme.typography.headlineSmall)
        Text(s.description, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
        if (s.steps.isNotEmpty()) {
            SectionTitle("Steps")
            InfoCard { s.steps.forEachIndexed { i, t -> Text("${i + 1}.  $t", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp)) } }
        }
        if (s.documents.isNotEmpty()) {
            SectionTitle("Papers you need")
            InfoCard { s.documents.forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) } }
        }
        if (s.fees.isNotEmpty()) {
            SectionTitle("Fees")
            InfoCard { s.fees.forEach { KeyValue(it.item, if (it.tk.firstOrNull()?.isDigit() == true) "Tk ${it.tk}" else it.tk) } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 16.dp)) {
            if (s.url.isNotBlank()) Button(onClick = { openUrl(ctx, s.url) }) { Text("Open website") }
            if (s.helpline.isNotBlank()) OutlinedButton(onClick = { dial(ctx, s.helpline) }) { Text("Call ${s.helpline}") }
        }
        SmallNote("Source: ${s.source}. Fees and steps can change, so check the official website before you pay.", Modifier.padding(top = 12.dp))
        Spacer(Modifier.height(16.dp))
    }
}
