package bd.shad.bazar

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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

@Composable
fun ListsScreen(nav: Nav) {
    var tab by rememberSaveable { mutableStateOf(0) }
    val cart = Repo.lists.firstOrNull { it.status == "draft" }
    val planned = Repo.lists.filter { it.status == "planned" }.sortedBy { it.date }
    val done = Repo.lists.filter { it.status == "done" }.sortedByDescending { it.date }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 8.dp)) {
            Text(t("বাজারের লিস্ট", "Bazar lists"), style = Type.h1.copy(fontWeight = FontWeight.ExtraBold))
            Spacer(Modifier.height(12.dp))
            Segmented(listOf(
                t("নতুন লিস্ট", "New list") + (cart?.items?.size?.takeIf { it > 0 }?.let { " · " + digits("$it") } ?: ""),
                t("সামনে", "Upcoming") + (if (planned.isNotEmpty()) " · " + digits("${planned.size}") else ""),
                t("শেষ", "Done"),
            ), tab, { tab = it })
        }
        when (tab) {
            0 -> CartView(nav, cart)
            1 -> SavedLists(nav, planned, t("সামনের কোনো বাজার নেই", "No upcoming bazar"),
                t("নতুন লিস্ট বানিয়ে \"লিস্ট রাখুন\" চাপলে এখানে আসবে।", "Make a new list and save it; it shows up here."))
            else -> SavedLists(nav, done, t("এখনো কোনো বাজার শেষ হয়নি", "No finished bazar yet"),
                t("বাজার করে জিনিসগুলো টিক দিন, তারপর \"বাজার শেষ\" চাপুন।", "Tick items as you buy them, then press \"Finish bazar\"."))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CartView(nav: Nav, cart: ShopList?) {
    var date by rememberSaveable { mutableStateOf(Clock.today()) }
    var profile by rememberSaveable { mutableStateOf(cart?.profileId ?: Repo.profileId) }
    var area by rememberSaveable { mutableStateOf(Repo.areaId) }
    var title by rememberSaveable { mutableStateOf("") }
    var pickDate by remember { mutableStateOf(false) }
    var addFree by remember { mutableStateOf(false) }
    var editFree by remember { mutableStateOf<ListItem?>(null) }
    var export by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    val lines = cart?.items ?: emptyList()
    val previous = Repo.lists.filter { it.status != "draft" && it.items.isNotEmpty() }.sortedByDescending { it.date }.take(3)

    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (lines.isEmpty()) {
            item {
                EmptyState("🧺", t("লিস্ট এখনো খালি", "Your list is empty"),
                    t("বাজার পাতা থেকে জিনিস বেছে পরিমাণ দিন, এখানে জমা হবে।", "Pick items on the Market page and choose an amount; they collect here."),
                    action = t("জিনিস বাছুন", "Pick items"), onAction = { nav.toTab(0) })
            }
            item { SoftButton(t("তালিকার বাইরের কিছু লিখে যোগ করুন", "Type something not in the catalogue"), { addFree = true }, Modifier.fillMaxWidth(), icon = Icons.Filled.Add, color = P.ink, bg = P.surface) }
            if (previous.isNotEmpty()) {
                item { SectionHeader(t("আগের বাজার আবার করুন", "Repeat an earlier bazar"), sub = t("একটা চাপেই সব জিনিস লিস্টে আসবে", "One tap copies every item")) }
                items(previous, key = { it.id }) { s ->
                    Panel(pad = PaddingValues(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(listTitle(s), style = Type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(Fmt.friendly(s.date) + " · " + digits("${s.items.size}") + t("টা জিনিস", " items"), style = Type.small, color = P.ink2)
                            }
                            SoftButton(t("কপি", "Copy"), { Repo.copyToCart(s.id); Toaster.show(t("আগের জিনিসগুলো লিস্টে এসেছে", "Items copied to your list")) }, icon = Icons.Outlined.ContentCopy)
                        }
                    }
                }
            }
        } else {
            item {
                Panel {
                    Text(t("কার জন্য", "Who it's for"), style = Type.small, color = P.ink2)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Repo.profiles.forEach { p -> Chip(p.name, p.id == profile, { profile = p.id }, lead = p.icon) }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        InfoButton(Icons.Outlined.CalendarMonth, t("কবে", "When"), Fmt.friendly(date), Modifier.weight(1f)) { pickDate = true }
                        InfoButton(Icons.Outlined.Place, t("কোথায়", "Where"), Repo.area(area)?.name ?: "", Modifier.weight(1f)) {
                            val i = Repo.areas.indexOfFirst { it.id == area }
                            area = Repo.areas[(i + 1).mod(Repo.areas.size)].id
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Field(title, { title = it }, t("নাম (ইচ্ছা হলে), যেমন \"শুক্রবারের বাজার\"", "Name (optional), e.g. \"Friday bazar\""))
                }
            }
            item {
                Row(Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(digits("${lines.size}") + t("টা জিনিস", " items"), style = Type.h2, modifier = Modifier.weight(1f))
                    Text(t("খালি করুন", "Clear"), style = Type.small.copy(fontWeight = FontWeight.Bold), color = P.bad,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { clear = true }.padding(8.dp))
                }
            }
            item {
                Panel(pad = PaddingValues(vertical = 4.dp)) {
                    lines.forEachIndexed { i, l ->
                        if (i > 0) Hairline(Modifier.padding(start = 76.dp))
                        LineRow(l, area, onClick = { if (l.itemId != null) nav.pick(l.itemId) else editFree = l })
                    }
                }
            }
            item { SoftButton(t("তালিকার বাইরের কিছু লিখে যোগ করুন", "Type something not in the catalogue"), { addFree = true }, Modifier.fillMaxWidth(), icon = Icons.Filled.Add, color = P.ink, bg = P.surface) }
            item {
                val cartForTotal = cart!!.copy(areaId = area)
                TotalCard(listEstimate(cartForTotal), lines.count { it.itemId == null || Prices.estimate(it.itemId, area) == null })
            }
            item {
                PrimaryButton(t("লিস্ট রাখুন", "Save list"), {
                    val s = Repo.saveCart(profile, area, date, title)
                    if (s != null) { title = ""; Toaster.show(t("লিস্ট রাখা হয়েছে · ", "List saved · ") + Fmt.friendly(s.date)); nav.open(Screen.ListDetail(s.id)) }
                }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Save)
            }
            item {
                SoftButton(t("ছবি বা PDF করে পাঠান", "Send as picture or PDF"), { export = true }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Share, color = P.ink, bg = P.surface)
            }
        }
    }

    if (pickDate) DateDialog(date, { date = it }, { pickDate = false })
    if (addFree) FreeLineDialogHost(null) { addFree = false }
    editFree?.let { l -> cart?.let { c -> LineQtyDialog(c.id, l) { editFree = null } } }
    if (export && cart != null) ExportDialog(cart.copy(profileId = profile, areaId = area, date = date, title = title)) { export = false }
    if (clear) ConfirmDialog(t("লিস্ট খালি করবেন?", "Clear the list?"), t("লিস্টের সব জিনিস সরে যাবে। রাখা লিস্ট আর হিসাবে কিছু হবে না।", "Everything on this new list goes. Saved lists and spending stay."),
        t("খালি করুন", "Clear"), { Repo.clearCart() }, { clear = false }, danger = true)
}

@Composable
private fun InfoButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.press(onClick = onClick).clip(RoundedCornerShape(16.dp)).background(P.surface2).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = P.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, style = Type.tiny, color = P.ink2)
            Text(value, style = Type.small.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LineRow(l: ListItem, areaId: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Thumb(l.item, size = 52.dp, radius = 14.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(l.name, style = Type.title.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(qtyText(l.qty, l.unit), style = Type.small.copy(fontWeight = FontWeight.SemiBold), color = P.primary)
        }
        val est = lineEstimate(l, areaId)
        Text(if (est != null) "≈ " + Fmt.money(Math.round(est).toDouble()) else "—", style = Type.small.copy(fontWeight = FontWeight.Bold), color = if (est != null) P.ink else P.ink3)
    }
}

@Composable
private fun TotalCard(total: Double, unknown: Int) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(P.ink).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(t("আনুমানিক মোট", "Estimated total"), style = Type.small, color = P.bg.copy(alpha = 0.75f))
            if (unknown > 0) Text(digits("$unknown") + t("টার দাম জানা নেই, তাই ধরা হয়নি", " without a price aren't counted"), style = Type.tiny, color = P.bg.copy(alpha = 0.6f))
        }
        RollingText(Fmt.money(Math.round(total).toDouble()), Type.h1.copy(fontWeight = FontWeight.ExtraBold), P.bg)
    }
}

@Composable
private fun SavedLists(nav: Nav, lists: List<ShopList>, emptyTitle: String, emptyBody: String) {
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (lists.isEmpty()) item { EmptyState("🗓️", emptyTitle, emptyBody) }
        items(lists, key = { it.id }) { s -> ListCard(s) { nav.open(Screen.ListDetail(s.id)) } }
    }
}

@Composable
fun ListCard(s: ShopList, onClick: () -> Unit) {
    val bought = s.items.count { it.bought }
    Panel(onClick = onClick, pad = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.size(58.dp).clip(RoundedCornerShape(16.dp)).background(if (s.status == "done") P.surface2 else P.primarySoft),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Text(digits("${s.date.dayOfMonth}"), style = Type.h2.copy(fontWeight = FontWeight.ExtraBold), color = if (s.status == "done") P.ink2 else P.primary)
                Text(Fmt.monthShort(s.date.monthValue), style = Type.tiny, color = P.ink2, maxLines = 1)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(listTitle(s), style = Type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text((Repo.profile(s.profileId)?.let { it.icon + " " + it.name } ?: "") + " · " + (Repo.area(s.areaId)?.name ?: "") + " · " + Fmt.dayName(s.date),
                    style = Type.small, color = P.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(P.surface2)) {
                    if (s.items.isNotEmpty() && bought > 0) Box(Modifier.fillMaxWidth(bought.toFloat() / s.items.size).height(6.dp).clip(CircleShape).background(P.primary))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(Fmt.money(Math.round(if (s.spent > 0) s.spent else listEstimate(s)).toDouble()), style = Type.title.copy(fontWeight = FontWeight.ExtraBold))
                Text(digits("$bought/${s.items.size}") + t(" কেনা", " bought"), style = Type.tiny, color = P.ink2)
            }
        }
    }
}

/** One saved list: tick items as you buy them, note what you paid, finish the bazar. */
@Composable
fun ListDetailScreen(nav: Nav, id: String) {
    val s = Repo.list(id) ?: return
    var buying by remember { mutableStateOf<ListItem?>(null) }
    var editLine by remember { mutableStateOf<ListItem?>(null) }
    var edit by remember { mutableStateOf(false) }
    var export by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    var addFree by remember { mutableStateOf(false) }
    var finding by remember { mutableStateOf(false) }
    val bought = s.items.count { it.bought }
    val todo = s.items.filter { !it.bought }
    val got = s.items.filter { it.bought }
    Column(Modifier.fillMaxSize()) {
        TopBar(listTitle(s), Fmt.friendly(s.date) + " · " + (Repo.area(s.areaId)?.name ?: ""), onBack = { nav.back() }) {
            RoundIcon(Icons.Outlined.Share, { export = true }, size = 42.dp, desc = t("পাঠান", "Share"))
            RoundIcon(Icons.Outlined.Edit, { edit = true }, size = 42.dp, desc = t("বদলান", "Edit"))
        }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            item {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProgressRing(bought, s.items.size, 68.dp)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (s.status == "done") t("বাজার শেষ", "Bazar finished") else if (bought == 0) t("বাজারে গিয়ে টিক দিন", "Tick items as you buy")
                                 else t("বাকি ", "") + digits("${todo.size}") + t("টা", " left"), style = Type.title)
                            Text((Repo.profile(s.profileId)?.let { it.icon + " " + it.name } ?: ""), style = Type.small, color = P.ink2)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(t("খরচ", "Spent"), style = Type.tiny, color = P.ink2)
                            RollingText(Fmt.money(s.spent), Type.h2.copy(fontWeight = FontWeight.ExtraBold), P.primary)
                            val rest = todo.sumOf { lineEstimate(it, s.areaId) ?: 0.0 }
                            if (rest > 0) Text(t("বাকি ≈ ", "Left ≈ ") + Fmt.money(Math.round(rest).toDouble()), style = Type.tiny, color = P.ink3)
                        }
                    }
                }
            }
            if (todo.isNotEmpty()) {
                item { SectionHeader(t("কেনা বাকি", "To buy"), sub = t("গোল ঘরে চাপ দিন যখন কিনবেন", "Tap the circle when you buy it")) }
                item {
                    Panel(pad = PaddingValues(vertical = 4.dp)) {
                        todo.forEachIndexed { i, l ->
                            if (i > 0) Hairline(Modifier.padding(start = 64.dp))
                            CheckRow(s, l, onCheck = { buying = l }, onClick = { if (l.itemId != null && s.status != "done") nav.pick(l.itemId, s.id) else editLine = l })
                        }
                    }
                }
            }
            if (got.isNotEmpty()) {
                item { SectionHeader(t("কেনা হয়েছে", "Bought")) }
                item {
                    Panel(pad = PaddingValues(vertical = 4.dp)) {
                        got.forEachIndexed { i, l ->
                            if (i > 0) Hairline(Modifier.padding(start = 64.dp))
                            CheckRow(s, l, onCheck = { Repo.unmark(s.id, l.id) }, onClick = { buying = l })
                        }
                    }
                }
            }
            if (s.status != "done") item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SoftButton(t("জিনিস যোগ", "Add item"), { finding = true },
                        Modifier.weight(1f), icon = Icons.Filled.Add, color = P.ink, bg = P.surface)
                    SoftButton(t("লিখে যোগ", "Type item"), { addFree = true }, Modifier.weight(1f), icon = Icons.Outlined.Edit, color = P.ink, bg = P.surface)
                }
            }
            item {
                if (s.status == "done") PrimaryButton(t("আবার খুলুন", "Reopen"), { Repo.reopen(s.id) }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Replay, color = P.surface2, onColor = P.ink)
                else PrimaryButton(t("বাজার শেষ", "Finish bazar"), { Repo.finish(s.id); Toaster.show(t("বাজার শেষ, খরচ হিসাবে উঠেছে", "Bazar finished; spending recorded")) }, Modifier.fillMaxWidth(), icon = Icons.Filled.Check)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SoftButton(t("নতুন লিস্টে কপি", "Copy to new list"), { Repo.copyToCart(s.id); Toaster.show(t("নতুন লিস্টে কপি হয়েছে", "Copied to the new list")) },
                        Modifier.weight(1f), icon = Icons.Outlined.ContentCopy, color = P.ink, bg = P.surface)
                    SoftButton(t("মুছুন", "Delete"), { delete = true }, Modifier.weight(1f), icon = Icons.Outlined.Delete, color = P.bad, bg = P.badSoft)
                }
            }
        }
    }
    buying?.let { l -> BoughtDialog(s, l) { buying = null } }
    editLine?.let { l -> LineQtyDialog(s.id, l) { editLine = null } }
    if (edit) EditListDialog(s) { edit = false }
    if (export) ExportDialog(s) { export = false }
    if (addFree) FreeLineDialogHost(s.id) { addFree = false }
    if (finding) FindItemDialog({ finding = false }) { nav.pick(it, s.id) }
    if (delete) ConfirmDialog(t("লিস্ট মুছবেন?", "Delete this list?"), t("এই লিস্ট আর এর খরচের হিসাব মুছে যাবে।", "This list and its spending will be removed."),
        t("মুছুন", "Delete"), { Repo.deleteList(s.id); nav.back() }, { delete = false }, danger = true)
}

@Composable
private fun CheckRow(s: ShopList, l: ListItem, onCheck: () -> Unit, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(32.dp).press(onClick = onCheck).clip(CircleShape)
                .background(if (l.bought) P.primary else Color.Transparent).border(2.dp, if (l.bought) P.primary else P.ink3, CircleShape),
            contentAlignment = Alignment.Center
        ) { if (l.bought) Icon(Icons.Filled.Check, t("কেনা", "Bought"), tint = P.onPrimary, modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.width(12.dp))
        Thumb(l.item, size = 40.dp, radius = 12.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(l.name, style = Type.title.copy(fontSize = 15.sp, textDecoration = if (l.bought) TextDecoration.LineThrough else null),
                color = if (l.bought) P.ink2 else P.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(qtyText(l.qty, l.unit), style = Type.small, color = P.ink2)
        }
        if (l.bought) Text(l.paid?.let { Fmt.money(it) } ?: t("দাম দেননি", "no price"), style = Type.small.copy(fontWeight = FontWeight.Bold), color = if (l.paid != null) P.primary else P.ink3)
        else lineEstimate(l, s.areaId)?.let { Text("≈ " + Fmt.money(Math.round(it).toDouble()), style = Type.small, color = P.ink2) }
    }
}

/** "কত দিলেন?" Records what was paid; the amount also teaches the app his area's price. Paying nothing is fine. */
@Composable
private fun BoughtDialog(s: ShopList, l: ListItem, onDone: () -> Unit) {
    var paid by remember { mutableStateOf(l.paid?.let { Fmt.num(it) } ?: "") }
    val startQty = remember { Fmt.num(l.qty) }
    var qty by remember { mutableStateOf(startQty) }
    AlertDialog(
        onDismissRequest = onDone, containerColor = P.surface,
        title = { Text(l.name, style = Type.h2) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t("কত দিলেন? না দিলেও চলবে।", "How much did you pay? You can skip this."), style = Type.small, color = P.ink2)
                Field(paid, { paid = it }, t("মোট টাকা (৳)", "Total paid (৳)"), number = true)
                Field(qty, { qty = it }, t("কতটুকু কিনলেন", "Amount bought") + " (" + Units.name(l.unit) + ")", number = true)
                val p = parseNum(paid); val q = parseNum(qty)
                if (p != null && q != null && q > 0 && l.itemId != null) Text(t("মানে প্রতি " + Units.name(l.unit) + " ", "That's ") + Fmt.money(p / q) + t("", " per " + Units.name(l.unit)),
                    style = Type.small.copy(fontWeight = FontWeight.SemiBold), color = P.primary)
            }
        },
        confirmButton = {
            TextButton({
                val p = parseNum(paid); val q = if (qty == startQty) l.qty else parseNum(qty)
                Repo.markBought(s.id, l.id, p?.takeIf { it > 0 }, q?.takeIf { it > 0 } ?: l.qty); onDone()
            }) { Text(t("কেনা হয়েছে", "Bought"), color = P.primary, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onDone) { Text(t("বাতিল", "Cancel"), color = P.ink2) } }
    )
}

/** Change the amount of a line (or remove it). Catalogue items in the cart open the amount sheet instead. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LineQtyDialog(listId: String, l: ListItem, onDone: () -> Unit) {
    var q by remember { mutableStateOf(l.qty) }
    AlertDialog(
        onDismissRequest = onDone, containerColor = P.surface,
        title = { Text(l.name, style = Type.h2) },
        text = {
            Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(qtyText(q, l.unit), style = Type.h1.copy(fontWeight = FontWeight.ExtraBold))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    qtyChoices(l.unit).forEach { c -> Chip(qtyText(c, l.unit), c == q, { q = c }) }
                }
                Text(t("লিস্ট থেকে সরান", "Remove from list"), color = P.bad, style = Type.small.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { Repo.removeLine(listId, l.id); onDone() }.padding(vertical = 6.dp))
            }
        },
        confirmButton = { TextButton({ Repo.setLineQty(listId, l.id, q); onDone() }) { Text(t("ঠিক আছে", "OK"), color = P.primary, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onDone) { Text(t("বাতিল", "Cancel"), color = P.ink2) } }
    )
}

/** Something not in the catalogue: a chair, a gift, a bucket of a particular size. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FreeLineDialogHost(listId: String?, onDone: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("pc") }
    var qty by remember { mutableStateOf("1") }
    AlertDialog(
        onDismissRequest = onDone, containerColor = P.surface,
        title = { Text(t("লিখে যোগ করুন", "Type an item"), style = Type.h2) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(text, { text = it }, t("কী লাগবে", "What you need"))
                Field(qty, { qty = it }, t("কতটুকু", "How much"), number = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Units.ALL.forEach { u -> Chip(Units.name(u), u == unit, { unit = u }) }
                }
            }
        },
        confirmButton = {
            TextButton({
                val q = parseNum(qty)?.takeIf { it > 0 } ?: 1.0
                if (text.isNotBlank()) { Repo.addFreeLine(listId, text, unit, q); onDone() }
            }) { Text(t("যোগ করুন", "Add"), color = P.primary, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onDone) { Text(t("বাতিল", "Cancel"), color = P.ink2) } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditListDialog(s: ShopList, onDone: () -> Unit) {
    var title by remember { mutableStateOf(s.title) }
    var profile by remember { mutableStateOf(s.profileId) }
    var area by remember { mutableStateOf(s.areaId) }
    var date by remember { mutableStateOf(s.date) }
    var pickDate by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDone, containerColor = P.surface,
        title = { Text(t("লিস্ট বদলান", "Edit list"), style = Type.h2) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(title, { title = it }, t("নাম", "Name"))
                SoftButton(Fmt.friendly(date), { pickDate = true }, icon = Icons.Outlined.CalendarMonth, color = P.ink, bg = P.surface2)
                Text(t("কার জন্য", "Who it's for"), style = Type.small, color = P.ink2)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Repo.profiles.forEach { p -> Chip(p.name, p.id == profile, { profile = p.id }, lead = p.icon) }
                }
                Text(t("কোথায়", "Where"), style = Type.small, color = P.ink2)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Repo.areas.forEach { a -> Chip(a.name, a.id == area, { area = a.id }) }
                }
            }
        },
        confirmButton = {
            TextButton({ Repo.upsertList(s.copy(title = title.trim(), profileId = profile, areaId = area, date = date)); Repo.retagListPrices(s.id); onDone() }) {
                Text(t("রাখুন", "Save"), color = P.primary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onDone) { Text(t("বাতিল", "Cancel"), color = P.ink2) } }
    )
    if (pickDate) DateDialog(date, { date = it }, { pickDate = false })
}

/** With or without prices; then send the picture, save it to the gallery, or send a PDF. */
@Composable
fun ExportDialog(s: ShopList, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var withPrices by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDone, containerColor = P.surface,
        title = { Text(t("লিস্ট পাঠান", "Send the list"), style = Type.h2) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Segmented(listOf(t("দাম সহ", "With prices"), t("দাম ছাড়া", "Without prices")), if (withPrices) 0 else 1, { withPrices = it == 0 })
                Text(if (withPrices) t("কেনা জিনিসে আপনার দেওয়া দাম, বাকিগুলোতে আনুমানিক দাম থাকবে।", "Bought items show what you paid; the rest show an estimate.")
                     else t("শুধু জিনিস আর পরিমাণ, যিনি বাজার করবেন তাঁকে পাঠানোর জন্য।", "Only items and amounts, for whoever does the shopping."),
                    style = Type.small, color = P.ink2)
                PrimaryButton(t("ছবি পাঠান", "Send picture"), { Export.share(ctx, Export.png(ctx, s, withPrices), "image/png"); onDone() }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Image)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SoftButton(t("গ্যালারিতে", "To gallery"), {
                        val ok = Export.saveToGallery(ctx, s, withPrices)
                        Toaster.show(if (ok) t("ছবি গ্যালারিতে রাখা হয়েছে (Pictures/SYED Bazar)", "Saved to gallery (Pictures/SYED Bazar)") else t("রাখা গেল না", "Could not save"))
                        onDone()
                    }, Modifier.weight(1f), icon = Icons.Outlined.Save, color = P.ink, bg = P.surface2)
                    SoftButton("PDF", { Export.share(ctx, Export.pdf(ctx, s, withPrices), "application/pdf"); onDone() },
                        Modifier.weight(1f), icon = Icons.Outlined.PictureAsPdf, color = P.ink, bg = P.surface2)
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onDone) { Text(t("বন্ধ", "Close"), color = P.ink2) } }
    )
}

/** Search the catalogue from inside a saved list; the picked item opens the amount sheet for that list. */
@Composable
private fun FindItemDialog(onDone: () -> Unit, onPick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    val voice = rememberVoice { q = it }
    val found = remember(q) { if (q.isBlank()) emptyList() else Catalog.search(q).take(25) }
    AlertDialog(
        onDismissRequest = onDone, containerColor = P.surface,
        title = { Text(t("কী যোগ করবেন?", "What to add?"), style = Type.h2) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Field(q, { q = it }, t("খুঁজুন", "Search"), Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    RoundIcon(Icons.Filled.Mic, voice, size = 46.dp, bg = P.primary, tint = P.onPrimary)
                }
                LazyColumn(Modifier.height(320.dp)) {
                    items(found, key = { it.id }) { item ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onDone(); onPick(item.id) }.padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Thumb(item, size = 40.dp, radius = 12.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.name, style = Type.title.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item.other, style = Type.tiny, color = P.ink3, maxLines = 1)
                            }
                            priceText(item.id, Repo.areaId)?.let { Text(it, style = Type.small.copy(fontWeight = FontWeight.Bold)) }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onDone) { Text(t("বন্ধ", "Close"), color = P.ink2) } }
    )
}
