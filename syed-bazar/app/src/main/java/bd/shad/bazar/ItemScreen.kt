package bd.shad.bazar

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Everything known about one item's price: each of his areas, Shwapno's products, the government average, and his own prices. */
@Composable
fun ItemScreen(nav: Nav, id: String) {
    val item = Catalog.item(id) ?: return
    var adding by remember { mutableStateOf(false) }
    @Suppress("UNUSED_VARIABLE") val v = Prices.version
    Column(Modifier.fillMaxSize()) {
        TopBar(item.name, item.other, onBack = { nav.back() })
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)
        ) {
            item {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(catTint(item.cat)).padding(22.dp), contentAlignment = Alignment.Center) {
                    Thumb(item, size = 150.dp, radius = 28.dp, emojiSize = 80)
                }
            }
            item { SectionHeader(t("আপনার এলাকাগুলোয় দাম", "Price in your areas"), sub = t("প্রতি ", "Per ") + Units.name(item.unit)) }
            items(Repo.areas, key = { it.id }) { a ->
                val r = Prices.range(item.id, a.id)
                Panel(pad = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(a.name, style = Type.title)
                                if (a.id == Repo.areaId) { Spacer(Modifier.width(6.dp)); Dot(P.primary, 7.dp) }
                            }
                            Text(a.kindName, style = Type.small, color = P.ink2)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            if (r != null) {
                                Text(Fmt.range(r.lo, r.hi), style = Type.price)
                                Tag(Prices.fromLabel(r.from), sourceColor(r.from))
                            } else Text(t("দাম নেই", "No price"), style = Type.small, color = P.ink3)
                        }
                    }
                }
            }
            val nat = Prices.nationalAvg(item.id)
            if (nat != null) {
                item { SectionHeader(t("সরকারি জাতীয় গড়", "Government national average"), sub = t("কৃষি বিপণন অধিদপ্তর, প্রতিদিনের খুচরা দাম", "Dept. of Agricultural Marketing, daily retail")) }
                item {
                    Panel(pad = PaddingValues(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("🏛️ " + t("সারা দেশ", "Whole country"), style = Type.title, modifier = Modifier.weight(1f))
                            Text(Fmt.range(nat.lo, nat.hi), style = Type.price, color = C.Sky)
                        }
                    }
                }
            }
            val shops = Prices.shops(item.id)
            item {
                SectionHeader(t("স্বপ্নে যা পাওয়া গেছে", "Found at Shwapno"),
                    sub = if (shops.isEmpty()) null else t("তোলা হয়েছে ", "Collected ") + Fmt.whenAgo(Prices.updated))
            }
            if (shops.isEmpty()) item {
                Panel(color = P.surface2) {
                    Text(t("স্বপ্নে এই জিনিসটা পাওয়া যায়নি, বা যা পাওয়া গেছে তা এই জিনিস না (যেমন প্যাকেটের চিপস)। ভুল দাম দেখানোর চেয়ে ফাঁকা রাখা হয়েছে।",
                        "Shwapno doesn't sell this, or what it sells isn't the same thing (like a packet of chips). It's left blank rather than showing a wrong price."),
                        style = Type.small, color = P.ink2)
                }
            } else items(shops.take(6)) { s ->
                Panel(pad = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.name, style = Type.small.copy(fontWeight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(t("প্যাকেট/দাম ", "Price ") + Fmt.money(s.price), style = Type.tiny, color = P.ink3)
                        }
                        Spacer(Modifier.width(10.dp))
                        if (s.unitPrice != null) Column(horizontalAlignment = Alignment.End) {
                            Text(Fmt.money(Math.round(s.unitPrice).toDouble()), style = Type.price, color = P.primary)
                            Text("/" + Units.name(item.unit), style = Type.tiny, color = P.ink2)
                        }
                    }
                }
            }
            val mine = Repo.pricesFor(item.id)
            item {
                SectionHeader(t("আপনার দেওয়া দাম", "Prices you paid"),
                    sub = t("লিস্টে কেনা দাম দিলে নিজে থেকেই এখানে আসে", "Fills itself when you tick items bought on a list"),
                    action = t("+ যোগ করুন", "+ Add"), onAction = { adding = true })
            }
            if (mine.isEmpty()) item { Muted(t("এখনো নেই। দেওয়া ইচ্ছা হলে দিন, না দিলেও অ্যাপ চলবে।", "None yet. This is optional; the app works without it."), Modifier.padding(horizontal = 4.dp)) }
            items(mine.take(20), key = { it.id }) { e ->
                Panel(pad = PaddingValues(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Fmt.money(e.price) + " / " + Units.name(item.unit), style = Type.title)
                            Text(Fmt.friendly(e.date) + " · " + (Repo.area(e.areaId)?.name ?: "") + (if (e.fromList) t(" · লিস্ট থেকে", " · from a list") else ""),
                                style = Type.small, color = P.ink2)
                        }
                        if (!e.fromList) RoundIcon(Icons.Outlined.Delete, { Repo.deletePrice(e.id) }, size = 38.dp, bg = P.surface, tint = P.bad, desc = t("মুছুন", "Delete"))
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().background(P.bg).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
            PrimaryButton(t("লিস্টে যোগ করুন", "Add to list"), { nav.pick(item.id) }, Modifier.fillMaxWidth(), icon = Icons.Filled.Add)
        }
    }
    if (adding) AddPriceDialog(item) { adding = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddPriceDialog(item: Item, onDone: () -> Unit) {
    var price by remember { mutableStateOf("") }
    var area by remember { mutableStateOf(Repo.areaId) }
    var date by remember { mutableStateOf(Clock.today()) }
    var pickDate by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDone, containerColor = P.surface,
        title = { Text(t("নিজের দেখা দাম", "A price you saw"), style = Type.h2) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(price, { price = it }, t("দাম, প্রতি ", "Price per ") + Units.name(item.unit) + " (৳)", number = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Repo.areas.forEach { a -> Chip(a.name, a.id == area, { area = a.id }) }
                }
                SoftButton(Fmt.friendly(date), { pickDate = true }, icon = Icons.Outlined.Edit, color = P.ink, bg = P.surface2)
            }
        },
        confirmButton = {
            TextButton({
                val p = parseNum(price)
                if (p != null && p > 0) { Repo.addPrice(PriceEntry(itemId = item.id, areaId = area, price = p, date = date)); onDone() }
            }) { Text(t("রাখুন", "Save"), color = P.primary, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onDone) { Text(t("বাতিল", "Cancel"), color = P.ink2) } }
    )
    if (pickDate) DateDialog(date, { date = it }, { pickDate = false })
}
