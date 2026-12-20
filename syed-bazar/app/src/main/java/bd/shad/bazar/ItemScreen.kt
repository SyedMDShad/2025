package bd.shad.bazar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ItemScreen(nav: Nav, id: String) {
    val item = Catalog.item(id) ?: run { nav.back(); return }
    val v = Prices.version; val n = Repo.prices.size
    var adding by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf(false) }
    val unit = Units.name(item.unit)
    val shops = remember(id, v) { Prices.shops(id) }
    val online = remember(id, v) { Prices.onlineUnitPrices(id) }

    Column(Modifier.fillMaxSize()) {
        TopBar(item.name, item.other + " · " + t("প্রতি ", "per ") + unit, onBack = { nav.back() })
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            item {
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ItemPicture(item, 64)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t("আপনার লিস্টে", "In your list"), color = cs.onSurfaceVariant, fontSize = 13.sp)
                            Text(if (Repo.cartQty(id) > 0) qtyText(Repo.cartQty(id), item.unit) else t("নেই", "Not added"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        }
                        val q = Repo.cartQty(id)
                        if (q > 0) Stepper(q, { Repo.setCartQty(id, it) }, stepFor(item.unit), item.unit) { pick = true }
                        else SmallButton(t("+ লিস্টে যোগ", "+ Add to list"), { pick = true }, filled = true)
                    }
                }
            }
            item { SectionTitle(t("এলাকা অনুযায়ী দাম", "Price by area") + " (" + t("প্রতি ", "per ") + unit + ")") }
            items(Repo.areas.size) { i ->
                val a = Repo.areas[i]
                val mine = Repo.pricesFor(id, a.id)
                val off = Prices.official(id, a.id)
                val r = Prices.range(id, a.id)
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("📍 " + a.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Muted(a.kindName + if (a.note.isNotBlank()) " · " + a.note else "", size = 12)
                        }
                        if (r != null) Column(horizontalAlignment = Alignment.End) {
                            Text(Fmt.range(r.lo, r.hi), fontWeight = FontWeight.Bold, fontSize = 17.sp, color = cs.primary)
                            Tag(Prices.fromLabel(r.from), when (r.from) { RangeFrom.ONLINE -> C.Sky; RangeFrom.NATIONAL -> C.Plum; else -> C.Mango })
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (mine.isNotEmpty()) KeyValue(t("আপনার শেষ দাম", "Your last price") + " (" + Fmt.friendly(mine.first().date) + ")", Fmt.money(mine.first().price), color = C.Mango)
                    if (mine.size > 1) KeyValue(t("আপনার গড় (শেষ ${digits(minOf(mine.size, 10).toString())} বার)", "Your average (last ${minOf(mine.size, 10)})"), Fmt.money(mine.take(10).map { it.price }.average()))
                    if (off != null) KeyValue(t("সরকারি বাজারদর", "Official market rate") + " (" + runCatching { Fmt.dateShort(java.time.LocalDate.parse(off.date)) }.getOrDefault(off.date) + ")", Fmt.range(off.lo, off.hi))
                    if (mine.isEmpty() && off == null && r == null) Muted(t("এই এলাকার দাম এখনো নেই। আপনি দাম লিখলে বা বাজারে কেনার সময় দাম দিলে এখানে থাকবে।", "No price for this area yet. Prices you enter or pay at the market will show here."))
                    else if (mine.isEmpty() && off == null) Muted(t("এই এলাকার নিজের দাম এখনো নেই, তাই পাশে ", "No price of this area's own yet, so it shows the ") + (r?.let { Prices.fromLabel(it.from) } ?: "") + t(" দাম দেখাচ্ছে। আপনি দাম লিখলে বা বাজারে কেনার সময় দাম দিলে এখানে এলাকার দাম জমবে।", " price. Prices you enter or pay at the market build this area's own price here."))
                }
            }
            item {
                BigButton(t("আমার এলাকার দাম লিখুন", "Enter my area's price"), { adding = true }, color = C.Mango)
            }
            item {
                val nat = Prices.nationalAvg(id)
                if (nat != null) {
                    SectionTitle(t("সরকারি জাতীয় গড় (কৃষি বিপণন অধিদপ্তর)", "Official national average (DAM)"))
                    Card { KeyValue(t("সারা দেশের খুচরা দাম", "Retail price across the country") + " / " + unit, Fmt.range(nat.lo, nat.hi), strong = true, color = C.Mango) }
                }
                SectionTitle(t("অনলাইন দোকানে (শহরের দাম)", "Online shops (city prices)"))
                if (online.isNotEmpty()) Card {
                    KeyValue(t("অনলাইন গড় সীমা", "Online range") + " / " + unit, Fmt.range(online.min(), online.max()), strong = true, color = C.Sky)
                }
            }
            if (shops.isEmpty()) item { Card { Muted(t("কোনো অনলাইন দোকানে এই জিনিসটার দাম পাওয়া যায়নি।", "No online shop had a price for this item.")) } }
            val byShop = shops.groupBy { it.shop }
            byShop.forEach { (shop, rows) ->
                item(key = "shop-$shop") {
                    Card {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(SHOP_NAMES[shop] ?: shop, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            val tm = rows.maxOf { it.time }
                            if (rows.any { it.old }) Tag(t("পুরনো দাম", "Old price"), C.Chili) else if (tm > 0) Muted(Fmt.whenAgo(tm), size = 12)
                        }
                        rows.forEachIndexed { i, s ->
                            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp), color = cs.outline)
                            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(s.name, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(Fmt.money(s.price), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    if (s.unitPrice != null && item.unit !in listOf("pc", "pack", "bundle", "set")) Muted(Fmt.money(s.unitPrice) + "/" + unit, size = 12)
                                }
                            }
                        }
                    }
                }
            }
            val all = Repo.pricesFor(id)
            if (all.isNotEmpty()) {
                item { SectionTitle(t("আপনার লেখা সব দাম", "All prices you entered")) }
                items(all.size) { i ->
                    val p = all[i]
                    Card(pad = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(Fmt.money(p.price) + " / " + unit, fontWeight = FontWeight.SemiBold)
                                Muted((Repo.area(p.areaId)?.name ?: "") + " · " + Fmt.friendly(p.date) + if (p.fromList) " · " + t("বাজার থেকে", "from a bazar") else "", size = 12)
                            }
                            if (!p.fromList) Icon(Icons.Filled.Delete, t("মুছুন", "Delete"), tint = C.Chili, modifier = Modifier.clickable { Repo.deletePrice(p.id) }.padding(6.dp))
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
    if (adding) AddPriceDialog(item) { adding = false }
    if (pick) QtyDialog(item.name, item.unit, Repo.cartQty(id), onPick = { Repo.putCart(item, it) },
        onRemove = if (Repo.cartQty(id) > 0) ({ Repo.setCartQty(id, 0.0) }) else null) { pick = false }
}

@Composable
fun AddPriceDialog(item: Item, onDone: () -> Unit) {
    var price by remember { mutableStateOf("") }
    var areaId by remember { mutableStateOf(Repo.areaId) }
    var date by remember { mutableStateOf(Clock.today()) }
    var pickDate by remember { mutableStateOf(false) }
    val p = parseNum(price)
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(item.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NumField(price, { price = it }, t("দাম (টাকা) প্রতি ", "Price (Tk) per ") + Units.name(item.unit), Modifier.fillMaxWidth())
                Text(t("এলাকা", "Area"), fontSize = 13.sp, color = cs.onSurfaceVariant)
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(Repo.areas.size) { i -> val a = Repo.areas[i]; Pill(a.name, a.id == areaId, { areaId = a.id }) }
                }
                Text("📅 " + Fmt.date(date), color = cs.primary, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { pickDate = true }.padding(vertical = 6.dp))
            }
        },
        confirmButton = {
            TextButton({ if (p != null && p > 0) { Repo.addPrice(PriceEntry(itemId = item.id, areaId = areaId, price = p, date = date)); onDone() } }, enabled = p != null && p > 0) { Text(t("রাখুন", "Save")) }
        },
        dismissButton = { TextButton(onDone) { Text(t("বাতিল", "Cancel")) } }
    )
    if (pickDate) DateDialog(date, { date = it }) { pickDate = false }
}
