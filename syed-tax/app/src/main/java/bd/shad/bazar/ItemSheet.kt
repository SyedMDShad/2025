package bd.shad.bazar

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * The amount sheet: opens when an item is tapped anywhere in the app.
 * Shows its price for the chosen area, lets him pick how much (quick choices, + and −, or typed grams),
 * and adds it to the cart, or to a saved list when one is given.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ItemSheet(nav: Nav, itemId: String, listId: String?, onDone: () -> Unit) {
    val item = Catalog.item(itemId) ?: return
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val list = listId?.let { Repo.list(it) }
    val areaId = list?.areaId ?: Repo.areaId
    val existing = (list ?: Repo.lists.firstOrNull { it.status == "draft" })?.items?.firstOrNull { it.itemId == item.id && !it.bought }
    var qty by remember(itemId) { mutableDoubleStateOf(existing?.qty ?: defaultQty(item.unit)) }
    var typed by remember(itemId) { mutableStateOf("") }
    var inSmall by remember(itemId) { mutableStateOf(false) }
    val small = item.unit == "kg" || item.unit == "L"
    val smallName = if (item.unit == "kg") t("গ্রাম", "g") else t("মিলি", "ml")
    fun close(after: () -> Unit = {}) { scope.launch { state.hide() }.invokeOnCompletion { onDone(); after() } }

    ModalBottomSheet(onDismissRequest = onDone, sheetState = state, containerColor = P.bg, dragHandle = {
        Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(width = 42.dp, height = 5.dp).clip(CircleShape).background(P.line))
    }) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding()
                .padding(horizontal = 18.dp).padding(bottom = 16.dp).animateContentSize()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Thumb(item, size = 76.dp, radius = 20.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.name, style = Type.h2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(item.other, style = Type.small, color = P.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Tag((Catalog.category(item.cat)?.let { it.icon + " " + it.name } ?: ""), P.ink2, P.surface2)
                }
            }
            Spacer(Modifier.height(16.dp))
            PriceBox(item, areaId)
            Spacer(Modifier.height(18.dp))

            Text(t("কতটুকু লাগবে?", "How much?"), style = Type.title)
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(P.surface).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoundIcon(Icons.Filled.Remove, {
                    val s = qtyStep(item.unit, qty - 0.001); if (qty - s > 0.0001) qty -= s; typed = ""
                }, size = 48.dp, bg = P.surface2, desc = t("কম", "Less"))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    RollingText(qtyText(qty, item.unit), Type.h1.copy(fontWeight = FontWeight.ExtraBold))
                }
                RoundIcon(Icons.Filled.Add, { qty += qtyStep(item.unit, qty); typed = "" }, size = 48.dp, bg = P.primary, tint = P.onPrimary, desc = t("বেশি", "More"))
            }
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                qtyChoices(item.unit).forEach { q -> Chip(qtyText(q, item.unit), q == qty, { qty = q; typed = "" }) }
                Chip(t("দ্বিগুণ ×২", "Double ×2"), false, { qty *= 2; typed = "" })
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Field(typed, {
                    typed = it
                    parseNum(it)?.takeIf { v -> v > 0 }?.let { v -> qty = if (inSmall) v / 1000 else v }
                }, t("নিজে লিখুন", "Type amount") + " (" + (if (inSmall) smallName else Units.name(item.unit)) + ")", Modifier.weight(1f), number = true)
                if (small) {
                    Spacer(Modifier.width(8.dp))
                    Chip(smallName, inSmall, {
                        inSmall = !inSmall
                        parseNum(typed)?.takeIf { it > 0 }?.let { v -> qty = if (inSmall) v / 1000 else v }
                    })
                }
            }

            val unitPrice = Prices.estimate(item.id, areaId)
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(P.surface2).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t("আনুমানিক দাম", "Estimated cost"), style = Type.small, color = P.ink2)
                    Text(qtyText(qty, item.unit) + (if (unitPrice != null) " × " + Fmt.money(Math.round(unitPrice).toDouble()) else ""), style = Type.tiny, color = P.ink3)
                }
                if (unitPrice != null) RollingText(Fmt.money(Math.round(unitPrice * qty).toDouble()), Type.h1.copy(fontWeight = FontWeight.ExtraBold), P.primary)
                else Text("—", style = Type.h1, color = P.ink3)
            }
            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                if (existing != null) t("পরিমাণ বদলান", "Update amount") else if (list != null) t("এই লিস্টে যোগ করুন", "Add to this list") else t("লিস্টে যোগ করুন", "Add to list"),
                {
                    if (list != null) Repo.putInList(list.id, item, qty) else Repo.putCart(item, qty)
                    Toaster.show(item.name + " · " + qtyText(qty, item.unit) + t(" লিস্টে আছে", " is on the list"))
                    close()
                },
                Modifier.fillMaxWidth(), icon = Icons.Filled.Check
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (existing != null) SoftButton(t("লিস্ট থেকে সরান", "Remove"), {
                    if (list != null) Repo.putInList(list.id, item, 0.0) else Repo.setCartQty(item.id, 0.0)
                    close()
                }, Modifier.weight(1f), color = P.bad, bg = P.badSoft)
                SoftButton(t("দামের বিস্তারিত", "Price details"), { close { nav.open(Screen.ItemDetail(item.id)) } },
                    Modifier.weight(1f), icon = Icons.AutoMirrored.Filled.ArrowForward, color = P.ink, bg = P.surface)
            }
        }
    }
}

/** The price block: big range, unit, where it came from and when; or an honest note when there is none. */
@Composable
fun PriceBox(item: Item, areaId: String) {
    val r = Prices.range(item.id, areaId)
    val area = Repo.area(areaId)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(P.surface).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("দাম · ", "Price · ") + (area?.name ?: ""), style = Type.small, color = P.ink2, modifier = Modifier.weight(1f))
            if (r != null) Tag(Prices.fromLabel(r.from), sourceColor(r.from))
        }
        if (r != null) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(Fmt.range(r.lo, r.hi), style = Type.bigPrice)
                Text(" / " + Units.name(item.unit), style = Type.body, color = P.ink2, modifier = Modifier.padding(bottom = 6.dp))
            }
            Text(rangeNote(r), style = Type.small, color = P.ink3)
        } else {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Outlined.Info, null, tint = P.ink3, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                Spacer(Modifier.width(8.dp))
                Text(t("এই জিনিসের দাম স্বপ্নে বা সরকারি তালিকায় পাওয়া যায়নি, তাই আন্দাজে কোনো দাম দেখানো হচ্ছে না। কেনার পর যা দেবেন, সেটাই আপনার হিসাবে থাকবে।",
                    "Shwapno and the government list don't have this item, so no guessed price is shown. What you pay when you buy it goes into your spending."),
                    style = Type.small, color = P.ink2)
            }
        }
    }
}

fun rangeNote(r: PriceRange): String = when (r.from) {
    RangeFrom.MINE -> t("গত ৪৫ দিনে আপনি যে দামে কিনেছেন", "What you paid in the last 45 days")
    RangeFrom.AREA -> t("আপনার কেনা দাম আর সরকারি এলাকার দাম মিলিয়ে", "Your prices with the official area rate")
    RangeFrom.OFFICIAL -> t("কৃষি বিপণন অধিদপ্তরের এলাকার দাম", "Official area rate (DAM)")
    RangeFrom.ONLINE -> t("স্বপ্নের দাম, তোলা হয়েছে ", "Shwapno price, collected ") + Fmt.whenAgo(Prices.updated)
    RangeFrom.NATIONAL -> t("সরকারি জাতীয় গড় (কৃষি বিপণন অধিদপ্তর)", "Government national average (DAM)")
}
