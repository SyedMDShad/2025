package bd.shad.bazar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

fun lineEstimate(l: ListItem, areaId: String): Double? = Prices.estimate(l.itemId, areaId)?.let { it * l.qty }

fun listEstimate(s: ShopList): Double = s.items.sumOf { it.paid ?: lineEstimate(it, s.areaId) ?: 0.0 }

fun listTitle(s: ShopList): String = s.title.ifBlank { (Repo.profile(s.profileId)?.name ?: "") + " " + t("বাজার", "bazar") }

@Composable
fun ListsScreen(nav: Nav) {
    val cart = Repo.lists.firstOrNull { it.status == "draft" }
    val planned = Repo.lists.filter { it.status == "planned" }.sortedBy { it.date }
    val done = Repo.lists.filter { it.status == "done" }.sortedByDescending { it.date }.take(8)
    var profileId by remember { mutableStateOf(Repo.profileId) }
    var areaId by remember { mutableStateOf(Repo.areaId) }
    var date by remember { mutableStateOf(Clock.today()) }
    var title by remember { mutableStateOf("") }
    var pickDate by remember { mutableStateOf(false) }
    var adder by remember { mutableStateOf(false) }
    var exportCart by remember { mutableStateOf(false) }
    val ctx = LocalContext.current

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(headerBrush()).statusBarsPadding().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(t("বাজার লিস্ট", "Bazar lists"), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(t("লিস্ট বানান, তারিখ দিন, বাজারে গিয়ে টিক দিন", "Make a list, pick a date, tick at the market"), color = C.Mint, fontSize = 13.sp)
        }
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            item {
                SectionTitle(t("নতুন লিস্ট", "New list"), right = {
                    if (cart != null && cart.items.isNotEmpty()) { SmallButton("🖼️", { exportCart = true }, color = C.Plum); Spacer(Modifier.width(6.dp)) }
                    SmallButton(t("+ জিনিস", "+ Item"), { adder = true })
                })
            }
            if (cart == null || cart.items.isEmpty()) {
                item {
                    Card {
                        Text(t("লিস্ট খালি", "The list is empty"), fontWeight = FontWeight.SemiBold)
                        Muted(t("বাজার পাতায় জিনিসের পাশে + চাপুন, অথবা উপরে “+ জিনিস” চাপুন।", "Press + next to items on the Market page, or “+ Item” above."))
                    }
                }
            } else {
                items(cart.items, key = { it.id }) { l -> CartLine(cart, l, areaId) }
                item {
                    Card {
                        KeyValue(t("আনুমানিক মোট", "Estimated total"), Fmt.money(cart.items.sumOf { lineEstimate(it, areaId) ?: 0.0 }), strong = true, color = cs.primary)
                        Muted(t("দাম ধরা হয়েছে ", "Using prices for ") + (Repo.area(areaId)?.name ?: "") + t(" এলাকার", ""), size = 12)
                    }
                }
                item {
                    Card {
                        Text(t("কার জন্য বাজার", "Who is this bazar for"), fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(Repo.profiles, key = { it.id }) { p -> Pill(p.name, p.id == profileId, { profileId = p.id }, icon = p.icon) }
                            item { Pill(t("+ নতুন", "+ New"), false, { nav.open(Screen.Profiles) }) }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(t("কোন এলাকায়", "Which area"), fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(Repo.areas, key = { it.id }) { a -> Pill(a.name, a.id == areaId, { areaId = a.id }, icon = "📍") }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t("তারিখ: ", "Date: "), fontWeight = FontWeight.SemiBold)
                            Text("📅 " + Fmt.friendly(date) + " (" + Fmt.date(date) + ")", color = cs.primary, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { pickDate = true }.padding(6.dp))
                        }
                        TextIn(title, { title = it }, t("লিস্টের নাম (ইচ্ছা হলে)", "List name (optional)"))
                        Spacer(Modifier.height(12.dp))
                        BigButton(t("লিস্ট সেভ করুন", "Save list"), {
                            val s = Repo.saveCart(profileId, areaId, date, title)
                            if (s != null) {
                                title = ""; Repo.selectProfile(profileId)
                                android.widget.Toast.makeText(ctx, t("লিস্ট সেভ হয়েছে", "List saved"), android.widget.Toast.LENGTH_SHORT).show()
                                nav.open(Screen.ListDetail(s.id))
                            }
                        })
                    }
                }
            }
            if (planned.isNotEmpty()) {
                item { SectionTitle(t("সেভ করা লিস্ট", "Saved lists")) }
                items(planned, key = { it.id }) { s -> ListCard(s) { nav.open(Screen.ListDetail(s.id)) } }
            }
            if (done.isNotEmpty()) {
                item { SectionTitle(t("শেষ হওয়া বাজার", "Finished bazars"), right = { SmallButton(t("সব হিসাব", "All spending"), { nav.toTab(2) }) }) }
                items(done, key = { it.id }) { s -> ListCard(s) { nav.open(Screen.ListDetail(s.id)) } }
            }
        }
    }
    if (pickDate) DateDialog(date, { date = it }) { pickDate = false }
    if (exportCart && cart != null) ExportDialog(cart.copy(profileId = profileId, areaId = areaId, date = date, title = title)) { exportCart = false }
    if (adder) AddLineDialog(onAdd = { it2 ->
        val c = Repo.cart
        val ex = it2.itemId?.let { id -> c.items.firstOrNull { x -> x.itemId == id } }
        Repo.upsertList(c.copy(items = if (ex != null) c.items.map { x -> if (x.id == ex.id) x.copy(qty = x.qty + it2.qty) else x } else c.items + it2))
    }) { adder = false }
}

@Composable
private fun CartLine(cart: ShopList, l: ListItem, areaId: String) {
    var pick by remember { mutableStateOf(false) }
    Card(pad = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LinePicture(l, 40)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(l.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val est = lineEstimate(l, areaId)
                Muted(qtyText(l.qty, l.unit) + (if (est != null) " · ≈ " + Fmt.money(est) else ""), size = 12)
            }
            Stepper(l.qty, { q -> setLineQty(cart.id, l.id, q) }, stepFor(l.unit), l.unit) { pick = true }
        }
    }
    if (pick) QtyDialog(l.name, l.unit, l.qty, onPick = { setLineQty(cart.id, l.id, it) }, onRemove = { setLineQty(cart.id, l.id, 0.0) }) { pick = false }
}

fun setLineQty(listId: String, lineId: String, q: Double) {
    val cur = Repo.list(listId) ?: return
    val items = if (q <= 0) cur.items.filterNot { it.id == lineId } else cur.items.map { if (it.id == lineId) it.copy(qty = q) else it }
    Repo.upsertList(cur.copy(items = items))
}

@Composable
fun ListCard(s: ShopList, onClick: () -> Unit) {
    val bought = s.items.count { it.bought }
    Card(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(Repo.profile(s.profileId)?.icon ?: "🛒", 44, if (s.status == "done") C.Leaf else C.Mango)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(listTitle(s), fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Muted(Fmt.friendly(s.date) + " · 📍 " + (Repo.area(s.areaId)?.name ?: "") + " · " + digits("${s.items.size}") + t("টা জিনিস", " items"), size = 12)
            }
            Column(horizontalAlignment = Alignment.End) {
                if (s.status == "done") Text(Fmt.money(s.spent), fontWeight = FontWeight.Bold, color = cs.primary)
                else Text("≈ " + Fmt.money(listEstimate(s)), fontWeight = FontWeight.Bold, color = C.Mango)
                Muted(digits("$bought/${s.items.size}") + t(" কেনা", " bought"), size = 12)
            }
        }
        if (s.status != "done" && s.items.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { bought.toFloat() / s.items.size }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)), color = cs.primary, trackColor = cs.surfaceVariant)
        }
    }
}

/** Pick an item from the catalog (typed or spoken) or write any name, with quantity and unit. */
@Composable
fun AddLineDialog(onAdd: (ListItem) -> Unit, onDone: () -> Unit) {
    var q by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<Item?>(null) }
    var qty by remember { mutableStateOf("1") }
    var unit by remember { mutableStateOf("pc") }
    val mic = rememberVoice { q = it; picked = null }
    val res = remember(q) { if (q.isBlank()) emptyList() else Catalog.search(q).take(30) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(t("জিনিস যোগ করুন", "Add an item")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (picked == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextIn(q, { q = it }, t("নাম লিখুন", "Type a name"), Modifier.weight(1f))
                        Box(Modifier.padding(start = 6.dp).size(44.dp).clip(CircleShape).background(C.Leaf).clickable(onClick = mic), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Mic, t("বলুন", "Speak"), tint = Color.White)
                        }
                    }
                    LazyColumn(Modifier.heightIn(max = 280.dp)) {
                        items(res, key = { it.id }) { it2 ->
                            Row(Modifier.fillMaxWidth().clickable { picked = it2; unit = it2.unit; qty = "1" }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(Catalog.category(it2.cat)?.icon ?: "", fontSize = 18.sp); Spacer(Modifier.width(8.dp))
                                Column { Text(it2.name, fontWeight = FontWeight.Medium); Muted(it2.other, size = 12) }
                            }
                        }
                        if (q.isNotBlank()) item {
                            Text(t("“$q” নিজের নামে যোগ করুন", "Add “$q” as typed"), color = cs.primary, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.fillMaxWidth().clickable { picked = Item("", "other", q.trim(), q.trim(), "pc", "") ; unit = "pc" }.padding(vertical = 10.dp))
                        }
                    }
                } else {
                    val p = picked!!
                    Text(p.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(Units.ALL) { u -> Pill(Units.name(u), u == unit, { unit = u }) } }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(qtyChoices(unit)) { c -> Pill(qtyText(c, unit), parseNum(qty) == c, { qty = c.toString() }) } }
                    NumField(qty, { qty = it }, t("পরিমাণ (", "Quantity (") + Units.name(unit) + ")", Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            val p = picked
            TextButton({
                if (p != null) {
                    onAdd(ListItem(itemId = p.id.ifEmpty { null }, text = if (p.id.isEmpty()) p.bn else "", unit = unit, qty = parseNum(qty)?.takeIf { it > 0 } ?: 1.0))
                    onDone()
                }
            }, enabled = p != null) { Text(t("যোগ করুন", "Add")) }
        },
        dismissButton = { TextButton(onDone) { Text(t("বাতিল", "Cancel")) } }
    )
}

@Composable
fun ListDetailScreen(nav: Nav, id: String) {
    val s = Repo.list(id) ?: run { nav.back(); return }
    var line by remember { mutableStateOf<ListItem?>(null) }
    var adder by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var export by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val bought = s.items.count { it.bought }
    val sorted = s.items.sortedWith(compareBy<ListItem> { it.bought }.thenBy { Catalog.categories.indexOfFirst { c -> c.id == it.cat } })

    Column(Modifier.fillMaxSize()) {
        TopBar((Repo.profile(s.profileId)?.icon ?: "") + " " + listTitle(s), Fmt.friendly(s.date) + " · 📍 " + (Repo.area(s.areaId)?.name ?: ""), onBack = { nav.back() }) {
            Text(t("বদলান", "Edit"), color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { edit = true }.padding(10.dp))
        }
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            item {
                Card {
                    Row {
                        Column(Modifier.weight(1f)) {
                            Muted(t("খরচ হয়েছে", "Spent"))
                            Text(Fmt.money(s.spent), fontWeight = FontWeight.Bold, fontSize = 24.sp, color = cs.primary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Muted(t("আনুমানিক মোট", "Estimated total"))
                            Text(Fmt.money(listEstimate(s)), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = C.Mango)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (s.items.isNotEmpty()) LinearProgressIndicator(progress = { bought.toFloat() / s.items.size }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), color = cs.primary, trackColor = cs.surfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Muted(digits("$bought/${s.items.size}") + t(" জিনিস কেনা হয়েছে · জিনিসে চাপ দিয়ে কত দিলেন লিখুন", " bought · tap an item to write what you paid"), size = 12)
                    if (s.status == "done") { Spacer(Modifier.height(6.dp)); Tag(t("বাজার শেষ", "Finished") + " · " + Fmt.whenAgo(s.done), C.Leaf) }
                }
            }
            items(sorted, key = { it.id }) { l -> ShopLine(l, s.areaId) { line = l } }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallButton(t("+ আরও জিনিস", "+ More items"), { adder = true })
                    SmallButton(t("🖼️ ছবি / PDF", "🖼️ Picture / PDF"), { export = true }, color = C.Plum)
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                if (s.status != "done") BigButton(t("বাজার শেষ ✓", "Finish bazar ✓"), { Repo.finish(s.id); android.widget.Toast.makeText(ctx, t("হিসাবে উঠেছে", "Saved to spending"), android.widget.Toast.LENGTH_SHORT).show() })
                else BigButton(t("আবার খুলুন", "Reopen"), { Repo.reopen(s.id) }, color = C.Mango)
                Spacer(Modifier.height(8.dp))
                BigButton(t("এই লিস্ট আবার নতুন লিস্টে নিন", "Copy into a new list"), { Repo.copyToCart(s.id); nav.toTab(1) }, color = C.Sky)
            }
        }
    }
    line?.let { l -> BoughtDialog(s, l) { line = null } }
    if (export) ExportDialog(s) { export = false }
    if (adder) AddLineDialog(onAdd = { nl ->
        val cur = Repo.list(id) ?: return@AddLineDialog
        Repo.upsertList(cur.copy(items = cur.items + nl))
    }) { adder = false }
    if (edit) EditListDialog(s, onDelete = { confirmDelete = true }) { edit = false }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(t("লিস্ট মুছবেন?", "Delete this list?")) },
        text = { Text(t("এই লিস্ট আর এর খরচের হিসাব মুছে যাবে।", "This list and its spending will be removed.")) },
        confirmButton = { TextButton({ confirmDelete = false; edit = false; Repo.deleteList(s.id); nav.back() }) { Text(t("মুছুন", "Delete"), color = C.Chili) } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text(t("না", "No")) } }
    )
}

@Composable
private fun ShopLine(l: ListItem, areaId: String, onClick: () -> Unit) {
    Card(onClick = onClick, pad = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(if (l.bought) cs.primary else Color.Transparent)
                    .border(2.dp, if (l.bought) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center
            ) { if (l.bought) Icon(Icons.Filled.Check, null, tint = cs.onPrimary, modifier = Modifier.size(18.dp)) }
            Spacer(Modifier.width(10.dp))
            LinePicture(l, 40)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(l.name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, textDecoration = if (l.bought) TextDecoration.LineThrough else null,
                    color = if (l.bought) cs.onSurfaceVariant else cs.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val est = lineEstimate(l, areaId)
                Muted(qtyText(l.qty, l.unit) + if (!l.bought && est != null) " · ≈ " + Fmt.money(est) else "", size = 12)
            }
            if (l.paid != null) Text(Fmt.money(l.paid), fontWeight = FontWeight.Bold, color = cs.primary)
        }
    }
}

@Composable
private fun BoughtDialog(s: ShopList, l: ListItem, onDone: () -> Unit) {
    val est = lineEstimate(l, s.areaId)
    var qty by remember { mutableStateOf(Fmt.qty(l.qty)) }
    var paid by remember { mutableStateOf(l.paid?.let { Fmt.num(it).replace(",", "") } ?: "") }
    val q = parseNum(qty); val p = parseNum(paid)
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(l.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NumField(qty, { qty = it }, t("পরিমাণ (", "Quantity (") + Units.name(l.unit) + ")", Modifier.fillMaxWidth())
                NumField(paid, { paid = it }, t("মোট কত টাকা দিলেন", "Total paid (Tk)"), Modifier.fillMaxWidth())
                if (q != null && q > 0 && p != null && p > 0) Muted(t("প্রতি ", "Per ") + Units.name(l.unit) + ": " + Fmt.money(p / q) + t(" · এটা আপনার এলাকার দামে উঠবে", " · this goes into your area prices"), size = 12)
                else if (est != null) Muted(t("আনুমানিক: ", "Estimate: ") + Fmt.money(est), size = 12)
                if (l.bought) Text(t("কেনা হয়নি করে দিন", "Mark as not bought"), color = C.Chili, modifier = Modifier.clickable { Repo.unmark(s.id, l.id); onDone() }.padding(vertical = 6.dp))
                Text(t("লিস্ট থেকে সরান", "Remove from list"), color = C.Chili, modifier = Modifier.clickable {
                    Repo.unmark(s.id, l.id)
                    Repo.list(s.id)?.let { cur -> Repo.upsertList(cur.copy(items = cur.items.filterNot { it.id == l.id })) }
                    onDone()
                }.padding(vertical = 6.dp))
            }
        },
        confirmButton = { TextButton({ Repo.markBought(s.id, l.id, p?.takeIf { it > 0 }, q?.takeIf { it > 0 } ?: l.qty); onDone() }) { Text(t("কেনা হয়েছে ✓", "Bought ✓")) } },
        dismissButton = { TextButton(onDone) { Text(t("বাতিল", "Cancel")) } }
    )
}

@Composable
private fun EditListDialog(s: ShopList, onDelete: () -> Unit, onDone: () -> Unit) {
    var profileId by remember { mutableStateOf(s.profileId) }
    var areaId by remember { mutableStateOf(s.areaId) }
    var date by remember { mutableStateOf(s.date) }
    var title by remember { mutableStateOf(s.title) }
    var pick by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(t("লিস্ট বদলান", "Edit list")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextIn(title, { title = it }, t("লিস্টের নাম", "List name"))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(Repo.profiles, key = { it.id }) { p -> Pill(p.name, p.id == profileId, { profileId = p.id }, icon = p.icon) } }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(Repo.areas, key = { it.id }) { a -> Pill(a.name, a.id == areaId, { areaId = a.id }, icon = "📍") } }
                Text("📅 " + Fmt.date(date), color = cs.primary, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { pick = true }.padding(vertical = 6.dp))
                Row(Modifier.clickable(onClick = onDelete).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Delete, null, tint = C.Chili); Spacer(Modifier.width(6.dp)); Text(t("লিস্ট মুছুন", "Delete list"), color = C.Chili)
                }
            }
        },
        confirmButton = {
            TextButton({
                val cur = Repo.list(s.id) ?: return@TextButton
                // Prices he paid move with the list to its new area and date.
                for (i in Repo.prices.indices) {
                    val p = Repo.prices[i]
                    if (p.fromList && p.id.startsWith(s.id + ":")) Repo.prices[i] = p.copy(areaId = areaId, date = date)
                }
                Repo.upsertList(cur.copy(profileId = profileId, areaId = areaId, date = date, title = title.trim()))
                onDone()
            }) { Text(t("রাখুন", "Save")) }
        },
        dismissButton = { TextButton(onDone) { Text(t("বাতিল", "Cancel")) } }
    )
    if (pick) DateDialog(date, { date = it }) { pick = false }
}
