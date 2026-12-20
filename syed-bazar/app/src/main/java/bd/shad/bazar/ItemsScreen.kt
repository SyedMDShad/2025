package bd.shad.bazar

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Voice search: the phone's own speech typing, Bangla first in Bangla mode, English first in English mode. */
@Composable
fun rememberVoice(onText: (String) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onText)
    }
    return {
        val lang = if (Lang.bangla) "bn-BD" else "en-US"
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
            .putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf(if (Lang.bangla) "en-US" else "bn-BD"))
            .putExtra(RecognizerIntent.EXTRA_PROMPT, t("কী লাগবে বলুন", "Say what you need"))
        runCatching { launcher.launch(i) }.onFailure {
            android.widget.Toast.makeText(ctx, t("এই ফোনে ভয়েস টাইপিং নেই। Google অ্যাপ চালু আছে কিনা দেখুন।", "Voice typing is not available. Check that the Google app is on."), android.widget.Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
fun SearchBox(query: String, onQuery: (String) -> Unit, hint: String, onMic: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.96f)).padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Search, null, tint = C.Deep.copy(alpha = 0.6f))
        Box(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 15.dp)) {
            if (query.isEmpty()) Text(hint, color = Color(0xFF7C8A83), fontSize = 16.sp, maxLines = 1)
            BasicTextField(query, onQuery, singleLine = true, textStyle = TextStyle(fontSize = 16.sp, color = Color(0xFF13211B)),
                cursorBrush = SolidColor(C.Leaf), modifier = Modifier.fillMaxWidth())
        }
        if (query.isNotEmpty()) Icon(Icons.Filled.Close, t("মুছুন", "Clear"), tint = Color(0xFF7C8A83),
            modifier = Modifier.clip(CircleShape).clickable { onQuery("") }.padding(8.dp))
        Box(Modifier.size(42.dp).clip(CircleShape).background(C.Leaf).clickable(onClick = onMic), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Mic, t("বলে খুঁজুন", "Speak to search"), tint = Color.White)
        }
    }
}

@Composable
fun ItemsScreen(nav: Nav) {
    var query by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf<String?>(null) }
    val mic = rememberVoice { query = it; cat = null }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val v = Prices.version
    val results = remember(query, cat, Catalog.items.size, v) { Catalog.search(query, cat) }
    LaunchedEffect(query, cat) { listState.scrollToItem(0) }
    val area = Repo.currentArea

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(headerBrush()).statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("SYED Bazar", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (Prices.busy) t("দাম আনছে…", "Getting prices…") else t("দাম তোলা হয়েছে: ", "Prices collected: ") + Fmt.whenAgo(Prices.updated),
                        color = C.Mint, fontSize = 12.sp
                    )
                    if (!Prices.busy && Prices.checked > 0) Text(t("শেষ মিলিয়ে দেখা: ", "Last checked: ") + Fmt.whenAgo(Prices.checked), color = C.Mint.copy(alpha = 0.8f), fontSize = 11.sp)
                }
                Text(t("↻ দাম", "↻ Prices"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.16f)).clickable(enabled = !Prices.busy) {
                        scope.launch {
                            Prices.busy = true
                            val err = withContext(Dispatchers.IO) { Prices.refresh(ctx) }
                            Prices.busy = false
                            android.widget.Toast.makeText(ctx, err ?: Prices.lastResult, android.widget.Toast.LENGTH_LONG).show()
                        }
                    }.padding(horizontal = 12.dp, vertical = 7.dp))
            }
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Repo.areas, key = { it.id }) { a ->
                    val sel = a.id == area.id
                    Text("📍 " + a.name, color = if (sel) C.Deep else Color.White, fontSize = 14.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) C.Mint else Color.White.copy(alpha = 0.14f))
                            .clickable { Repo.selectArea(a.id) }.padding(horizontal = 14.dp, vertical = 7.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            SearchBox(query, { query = it }, t("ডিম, তেল, চাল… লিখুন বা বলুন", "Egg, oil, rice… type or speak"), mic)
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Pill(t("সব", "All"), cat == null, { cat = null }, icon = "✨") }
            items(Catalog.categories, key = { it.id }) { c -> Pill(c.name, cat == c.id, { cat = if (cat == c.id) null else c.id }, icon = c.icon) }
        }
        LazyColumn(state = listState, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            if (results.isEmpty()) {
                item {
                    Card {
                        Text(t("“$query” তালিকায় নেই", "“$query” is not in the list"), fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        if (query.isNotBlank()) SmallButton(t("এই নামে লিস্টে যোগ করুন", "Add to list with this name"), {
                            val c = Repo.cart
                            Repo.upsertList(c.copy(items = c.items + ListItem(text = query.trim(), unit = "pc", qty = 1.0)))
                            android.widget.Toast.makeText(ctx, t("লিস্টে যোগ হয়েছে", "Added to list"), android.widget.Toast.LENGTH_SHORT).show()
                            query = ""
                        }, filled = true)
                    }
                }
            }
            var lastCat: String? = null
            results.forEach { it ->
                if (query.isNotBlank() && cat == null && it.cat != lastCat) {
                    val c = Catalog.category(it.cat)
                    item(key = "h-" + it.cat + "-" + it.id) { Text((c?.icon ?: "") + "  " + (c?.name ?: ""), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = cs.primary, modifier = Modifier.padding(start = 6.dp, top = 6.dp)) }
                }
                lastCat = it.cat
                item(key = it.id) { ItemRow(it, area.id, onOpen = { nav.open(Screen.ItemDetail(it.id)) }) }
            }
        }
    }
}

@Composable
fun ItemRow(item: Item, areaId: String, onOpen: () -> Unit) {
    val v = Prices.version; val n = Repo.prices.size
    val range = remember(item.id, areaId, v, n) { Prices.range(item.id, areaId) }
    val inCart = Repo.cartQty(item.id)
    var pick by remember { mutableStateOf(false) }
    Card(onClick = onOpen, pad = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ItemPicture(item, 48)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = cs.onSurface)
                Spacer(Modifier.height(2.dp))
                if (range != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Fmt.range(range.lo, range.hi) + " / " + Units.name(item.unit), fontWeight = FontWeight.Bold, color = cs.primary, fontSize = 14.sp)
                        Spacer(Modifier.width(6.dp))
                        Tag(Prices.fromLabel(range.from), when (range.from) { RangeFrom.ONLINE -> C.Sky; RangeFrom.NATIONAL -> C.Plum; else -> C.Mango })
                    }
                } else Muted(t("দাম এখনো নেই", "No price yet") + " · " + Units.name(item.unit))
            }
            Spacer(Modifier.width(8.dp))
            if (inCart <= 0) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(cs.primary).clickable { pick = true }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Add, t("লিস্টে যোগ", "Add to list"), tint = cs.onPrimary)
                }
            } else Stepper(inCart, onChange = { Repo.setCartQty(item.id, it) }, step = stepFor(item.unit), unit = item.unit, onTap = { pick = true })
        }
    }
    if (pick) QtyDialog(item.name, item.unit, inCart, onPick = { Repo.putCart(item, it) },
        onRemove = if (inCart > 0) ({ Repo.setCartQty(item.id, 0.0) }) else null) { pick = false }
}

fun stepFor(unit: String): Double = if (unit == "kg" || unit == "L") 0.5 else 1.0

@Composable
fun Stepper(value: Double, onChange: (Double) -> Unit, step: Double = 1.0, unit: String = "pc", onTap: (() -> Unit)? = null) {
    Row(Modifier.clip(RoundedCornerShape(50)).background(cs.primary.copy(alpha = 0.12f)), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Remove, t("কমান", "Less"), tint = cs.primary, modifier = Modifier.clip(CircleShape).clickable { onChange((value - step).coerceAtLeast(0.0)) }.padding(8.dp))
        Text(qtyText(value, unit).let { if (unit == "kg" || unit == "L" || value >= 100) it else Fmt.qty(value) }, fontWeight = FontWeight.Bold, color = cs.primary, fontSize = 13.sp,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).then(if (onTap != null) Modifier.clickable(onClick = onTap) else Modifier).padding(horizontal = 2.dp, vertical = 4.dp))
        Icon(Icons.Filled.Add, t("বাড়ান", "More"), tint = cs.primary, modifier = Modifier.clip(CircleShape).clickable { onChange(value + step) }.padding(8.dp))
    }
}
