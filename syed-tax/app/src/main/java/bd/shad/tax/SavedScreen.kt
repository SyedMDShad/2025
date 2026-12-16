package bd.shad.tax

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs

@Composable
fun SavedScreen(onOpen: (String) -> Unit, onPdf: (TaxInput) -> Unit, onNew: () -> Unit) {
    var deleting by remember { mutableStateOf<SavedCalc?>(null) }
    val items = Repo.saved.toList()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle("Saved", if (items.isEmpty()) "Your calculations" else "${items.size} calculation" + if (items.size > 1) "s" else "") {
            GlassCircleButton(Icons.Filled.Add, "New calculation", onNew)
        }
        if (items.isEmpty()) {
            GlassCard(padding = 26.dp) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Bubble(Icons.Filled.FolderOpen, size = 56.dp)
                    Spacer(Modifier.height(14.dp))
                    Text("No saved calculations yet", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    SmallNote("Work out your tax on Calculate and press Save. Each year's calculation stays here.",
                        Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton("Start a calculation", onNew, icon = Icons.Filled.Calculate)
                }
            }
        }
        // Group by tax year, newest year first.
        items.groupBy { it.input.ay }.toSortedMap(compareByDescending { it }).forEach { (ay, list) ->
            val t = Repo.table(ay)
            SectionLabel("Assessment year $ay")
            list.forEach { s ->
                val res = TaxCalc.calc(s.input, t)
                SavedCard(s, res, onOpen = { onOpen(s.id) }, onPdf = { onPdf(s.input) },
                    onCopy = { Repo.duplicate(s.id) }, onDelete = { deleting = s })
                Spacer(Modifier.height(12.dp))
            }
        }
        if (items.size >= 2) {
            SectionLabel("Year by year")
            GlassCard {
                items.groupBy { it.input.ay }.toSortedMap().forEach { (ay, list) ->
                    val latest = list.maxBy { it.savedAt }
                    val r = TaxCalc.calc(latest.input, Repo.table(ay))
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("AY $ay", style = MaterialTheme.typography.labelLarge)
                            SmallNote("Income " + Fmt.tk(r.gross))
                        }
                        Text(Fmt.tk(r.total), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
                SmallNote("Total tax from the newest saved calculation of each year.", Modifier.padding(top = 4.dp))
            }
        }
        TabBarSpace()
    }

    deleting?.let { s ->
        GlassDialog(onDismiss = { deleting = null }) {
            Text("Delete this calculation?", style = MaterialTheme.typography.titleLarge)
            SmallNote("\"" + s.input.title + "\" will be removed from this phone. This cannot be undone.", Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(18.dp))
            PrimaryButton("Delete", { Repo.delete(s.id); deleting = null }, icon = Icons.Filled.Delete)
            Spacer(Modifier.height(8.dp))
            GhostButton("Keep it", { deleting = null })
        }
    }
}

@Composable
private fun SavedCard(s: SavedCalc, res: TaxResult, onOpen: () -> Unit, onPdf: () -> Unit, onCopy: () -> Unit, onDelete: () -> Unit) {
    GlassCard(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(Icons.Filled.ReceiptLong, size = 40.dp, slate = res.net < 0)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(s.input.title.ifBlank { "Tax " + s.input.ay }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                SmallNote(s.input.category.short + " · saved " + Fmt.day(s.savedAt))
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(if (res.net >= 0) "TAX TO PAY" else "REFUND DUE", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (res.net >= 0) PayColor else RefundColor)
                Text(Fmt.tk(abs(res.net)), style = MaterialTheme.typography.titleLarge)
                SmallNote("Income " + Fmt.tk(res.gross) + " · tax " + Fmt.tk(res.total))
            }
            GlassCircleButton(Icons.Filled.PictureAsPdf, "PDF", onPdf, size = 40.dp)
            Spacer(Modifier.width(8.dp))
            GlassCircleButton(Icons.Filled.ContentCopy, "Copy", onCopy, size = 40.dp)
            Spacer(Modifier.width(8.dp))
            GlassCircleButton(Icons.Filled.DeleteOutline, "Delete", onDelete, size = 40.dp)
        }
    }
}
