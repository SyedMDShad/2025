package bd.shad.kitchen

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

@Composable
fun ShoppingScreen() {
    val ctx = LocalContext.current
    var input by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<ShopItem?>(null) }
    var askClear by remember { mutableStateOf(false) }
    val toBuy = Repo.shopping.filter { !it.done }
    val got = Repo.shopping.filter { it.done }

    fun add() {
        val lines = input.split('\n', ',').map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isNotEmpty()) { Repo.addShopping(lines); input = "" }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp)) {
        item {
            LargeTitle(L.t("Shopping", "বাজারের তালিকা"), if (toBuy.isEmpty()) "" else L.t("${toBuy.size} to buy", "${toBuy.size}টি কেনা বাকি")) {
                if (toBuy.isNotEmpty()) GlassCircleButton(Icons.Filled.Share, L.t("Share list", "তালিকা শেয়ার করুন"), {
                    val text = L.t("Shopping list\n", "বাজারের তালিকা\n") + toBuy.joinToString("\n") { "• " + it.text }
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), L.t("Share list", "তালিকা শেয়ার করুন")))
                })
            }
            Row(verticalAlignment = Alignment.Bottom) {
                GlassField(input, { input = it }, "", Modifier.weight(1f), placeholder = "Add an item, e.g. 1 kg onions")
                Spacer(Modifier.width(10.dp))
                GlassCircleButton(Icons.Filled.Add, L.t("Add item", "যোগ করুন"), { add() }, size = 50.dp)
            }
            Spacer(Modifier.height(8.dp))
        }
        if (Repo.shopping.isEmpty()) {
            item { EmptyState(Icons.Filled.ShoppingBasket, L.t("Your list is empty", "তালিকা খালি"), L.t("Add items here, or open a recipe and tap Add to shopping list.", "এখানে জিনিস লিখুন, অথবা কোনো রেসিপি খুলে বাজারের তালিকায় যোগ করুন।")) }
        }
        if (toBuy.isNotEmpty()) {
            item { SectionLabel(L.t("To buy", "কিনতে হবে")) }
            items(toBuy, key = { it.id }) { s -> ShopRow(s, onEdit = { editing = s }); Spacer(Modifier.height(8.dp)) }
        }
        if (got.isNotEmpty()) {
            item {
                SectionLabel(L.t("In the bag", "কেনা হয়েছে")) {
                    Text(L.t("Clear", "মুছুন"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { Repo.clearDone() }.padding(horizontal = 8.dp, vertical = 2.dp))
                }
            }
            items(got, key = { it.id }) { s -> ShopRow(s, onEdit = { editing = s }); Spacer(Modifier.height(8.dp)) }
        }
        if (Repo.shopping.size > 3) {
            item {
                Spacer(Modifier.height(12.dp))
                GhostButton(L.t("Clear the whole list", "পুরো তালিকা মুছুন"), { askClear = true }, icon = Icons.Filled.DeleteSweep, color = HaramColor)
            }
        }
        item { TabBarSpace() }
    }

    editing?.let { item ->
        var text by remember(item.id) { mutableStateOf(item.text) }
        GlassDialog(onDismiss = { editing = null }) {
            Text(L.t("Change item", "জিনিসটি বদলান"), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(12.dp))
            GlassField(text, { text = it }, "")
            Spacer(Modifier.height(16.dp))
            PrimaryButton(L.t("Save", "সেভ"), { Repo.editShop(item.id, text); editing = null })
            Spacer(Modifier.height(8.dp))
            GhostButton(L.t("Remove from list", "তালিকা থেকে সরান"), { Repo.removeShop(item.id); editing = null }, color = HaramColor)
        }
    }
    if (askClear) {
        GlassDialog(onDismiss = { askClear = false }) {
            Text(L.t("Clear the whole list?", "পুরো তালিকা মুছবেন?"), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(16.dp))
            PrimaryButton(L.t("Clear list", "তালিকা মুছুন"), { Repo.clearShopping(); askClear = false })
            Spacer(Modifier.height(8.dp))
            GhostButton(L.t("Keep it", "থাক"), { askClear = false })
        }
    }
}

@Composable
private fun ShopRow(s: ShopItem, onEdit: () -> Unit) {
    GlassCard(padding = 0.dp, shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable { Repo.toggleShop(s.id) }.padding(10.dp)
                .semantics { contentDescription = if (s.done) L.t("Bought: ${s.text}", "কেনা হয়েছে: ${s.text}") else L.t("Mark bought: ${s.text}", "কেনা হয়েছে চিহ্ন দিন: ${s.text}") }) { TickCircle(s.done) }
            Column(Modifier.weight(1f).clickable(onClick = onEdit).padding(vertical = 12.dp, horizontal = 4.dp)) {
                Text(s.text, style = MaterialTheme.typography.bodyLarge,
                    color = if (s.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (s.done) TextDecoration.LineThrough else null)
                if (s.from.isNotBlank()) SmallNote(L.t("For ${s.from}", "${s.from}-এর জন্য"))
            }
            Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable { Repo.removeShop(s.id) }.padding(12.dp)) {
                Icon(Icons.Filled.Close, L.t("Remove ${s.text}", "সরান: ${s.text}"), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
    }
}
