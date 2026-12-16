package bd.shad.fatwa

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
private fun SmallX(desc: String, onClick: () -> Unit) {
    Box(Modifier.size(34.dp).clip(RoundedCornerShape(50)).clickable(onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Close, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun EmptyCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(icon, size = 36.dp); Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(8.dp))
        SmallNote(text)
    }
}

@Composable
fun SavedScreen(onOpen: (String, String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp)) {
        item { LargeTitle("Saved", "${Store.saved.size} answers · read without internet") }
        if (Store.saved.isEmpty()) item {
            EmptyCard(Icons.Filled.Bookmark, "No saved answers yet", "Open an answer and press the bookmark button. Saved answers stay on this phone and open without internet.")
        }
        items(Store.saved.toList(), key = { "s" + it.url }) { e ->
            EntryRow(e, trailing = { SmallX("Remove from saved") { Store.unsave(e.url) } }) { onOpen(e.url, e.title) }
            Spacer(Modifier.height(10.dp))
        }
        item { TabBarSpace() }
    }
}

@Composable
fun HistoryScreen(onOpen: (String, String) -> Unit, onSearch: (String) -> Unit) {
    var ask by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp)) {
        item {
            LargeTitle("History", "Answers you opened") {
                if (Store.history.isNotEmpty() || Store.searches.isNotEmpty())
                    GlassCircleButton(Icons.Filled.DeleteSweep, "Clear history", { ask = true })
            }
        }
        if (Store.searches.isNotEmpty()) {
            item { SectionLabel("Recent searches") }
            item { ChipFlow(Store.searches.take(15)) { onSearch(it) } }
            item { Spacer(Modifier.height(6.dp)) }
        }
        if (Store.history.isEmpty()) item {
            EmptyCard(Icons.Filled.History, "Nothing opened yet", "Every answer you open is listed here and kept on this phone, so you can read it again without internet.")
        } else item { SectionLabel("Opened answers") }
        items(Store.history.toList(), key = { "h" + it.url }) { e ->
            EntryRow(e, trailing = { SmallX("Remove from history") { Store.removeHistory(e.url) } }) { onOpen(e.url, e.title) }
            Spacer(Modifier.height(10.dp))
        }
        item { TabBarSpace() }
    }
    if (ask) GlassDialog(onDismiss = { ask = false }) {
        Text("Clear history?", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        SmallNote("Opened answers and recent searches are removed. Saved answers stay.")
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Clear history", { Store.clearHistory(); ask = false })
        Spacer(Modifier.height(8.dp))
        GhostButton("Cancel", { ask = false })
    }
}
