package bd.shad.kitchen

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** What the Halal tab shows. Kept outside the screen so it stays when she switches tabs. */
object HalalUi {
    data class Result(
        val title: String,
        val subtitle: String = "",
        val verdict: Verdict? = null,
        /** For a single word or E-number: the matching entries instead of a verdict. */
        val matches: List<Finding>? = null,
        val text: String = "",
        val barcode: String = "",
        val source: String = "",
        val warning: String = ""
    )

    var input by mutableStateOf("")
    var result by mutableStateOf<Result?>(null)
    var busy by mutableStateOf("")

    fun checkText(raw: String, title: String = "", source: String = "") {
        val t = raw.trim()
        if (t.isEmpty()) { result = null; return }
        // A single word or number: show what the list says about it.
        val single = !t.contains(',') && !t.contains('\n') && !t.contains(';') && t.length <= 40 && t.split(Regex("""\s+""")).size <= 4
        if (single && title.isBlank()) {
            val m = HalalCheck.lookup(t)
            result = Result(title = t, matches = m, text = t)
            return
        }
        val v = HalalCheck.analyze(t)
        val name = title.ifBlank { "Ingredient list" }
        result = Result(name, verdict = v, text = t, source = source)
        Repo.addHalal(HalalRecord(newId(), System.currentTimeMillis(), name, "", t, emptyList(), emptyList(), v.status))
    }

    fun showProduct(p: Product) {
        val v = HalalCheck.analyze(p.ingredients, p.additives, p.labels)
        val warning = if (p.ingredients.isBlank() && p.additives.isEmpty())
            "The food database has no ingredient list for this product. Use Read label to check the pack itself." else ""
        val title = listOf(p.brand, p.name).filter { it.isNotBlank() }.distinct().joinToString(" ").ifBlank { p.name }
        result = Result(title, "Barcode ${p.code}", v, text = p.ingredients, barcode = p.code,
            source = "Ingredients from Open Food Facts. A pack sold here may differ, so compare with the label.", warning = warning)
        Repo.addHalal(HalalRecord(newId(), System.currentTimeMillis(), title, p.code, p.ingredients, p.additives, p.labels,
            if (warning.isNotBlank() && !v.labelledHalal) HalalStatus.UNKNOWN else v.status))
    }

    fun reopen(rec: HalalRecord) {
        val v = HalalCheck.analyze(rec.text, rec.additives, rec.labels)
        result = Result(rec.title, if (rec.barcode.isNotBlank()) "Barcode ${rec.barcode}" else "Checked ${Fmt.ago(rec.at)}", v,
            text = rec.text, barcode = rec.barcode,
            warning = if (rec.text.isBlank() && rec.additives.isEmpty()) "No ingredient list was found for this product." else "")
    }
}

@Composable
fun HalalScreen(onENumbers: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var photoUri by rememberSaveable { mutableStateOf<String?>(null) }
    var askClear by remember { mutableStateOf(false) }

    fun lookupBarcode(code: String) {
        if (!Prefs.onlineLookup) {
            HalalUi.result = HalalUi.Result("Barcode $code", warning = "Online lookup is off in Settings. Use Read label to check the ingredients on the pack.")
            return
        }
        HalalUi.busy = "Looking up barcode $code…"
        scope.launch {
            val r = withContext(Dispatchers.IO) { FoodFacts.lookup(code) }
            HalalUi.busy = ""
            when (r) {
                is FoodFacts.Result.Found -> HalalUi.showProduct(r.product)
                FoodFacts.Result.NotFound -> HalalUi.result = HalalUi.Result("Barcode $code",
                    warning = "This product is not in the free food database. Many local products aren't. Use Read label to check the ingredients on the pack.")
                is FoodFacts.Result.Failed -> HalalUi.result = HalalUi.Result("Barcode $code", warning = r.why + " You can still use Read label, which works offline.")
            }
        }
    }

    fun readPhoto(uri: Uri) {
        HalalUi.busy = "Reading the label…"
        scope.launch {
            val text = Lens.readText(ctx, uri)
            HalalUi.busy = ""
            if (text == null) {
                HalalUi.result = HalalUi.Result("Label photo", warning = "No text could be read. Take the photo closer, in good light, with only the ingredient list in view.")
            } else {
                HalalUi.input = text
                HalalUi.checkText(text, "Label photo", "Read from your photo. Check the text below matches the pack; fix it and tap Check if needed.")
            }
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = photoUri
        if (ok && u != null) readPhoto(Uri.parse(u))
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) readPhoto(uri) }

    fun takeLabelPhoto() {
        val f = File(File(ctx.cacheDir, "shots").apply { mkdirs() }, "label.jpg")
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        photoUri = uri.toString()
        runCatching { camera.launch(uri) }.onFailure {
            HalalUi.result = HalalUi.Result("Label photo", warning = "No camera app was found. Pick a photo of the label from your gallery instead.")
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle("Halal Check", "Food and E-numbers") { GlassCircleButton(Icons.AutoMirrored.Filled.MenuBook, "E-number list", onENumbers) }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigAction(Icons.Filled.QrCodeScanner, "Scan barcode", Modifier.weight(1f)) {
                scope.launch {
                    when (val s = Lens.scanBarcode(ctx)) {
                        is Lens.Scan.Code -> { HalalUi.input = s.value; if (FoodFacts.isBarcode(s.value)) lookupBarcode(s.value) else HalalUi.checkText(s.value) }
                        is Lens.Scan.Failed -> HalalUi.result = HalalUi.Result("Scanner", warning = s.why)
                        Lens.Scan.Cancelled -> {}
                    }
                }
            }
            BigAction(Icons.Filled.DocumentScanner, "Read label", Modifier.weight(1f)) { takeLabelPhoto() }
        }
        Spacer(Modifier.height(12.dp))

        GlassCard {
            GlassField(HalalUi.input, { HalalUi.input = it }, "", placeholder = "Type an E-number (E471), an ingredient (gelatin), a barcode, or paste the ingredient list",
                singleLine = false, minLines = 3)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Check", {
                    val t = HalalUi.input.trim()
                    if (FoodFacts.isBarcode(t)) lookupBarcode(t) else HalalUi.checkText(t)
                }, Modifier.weight(1f), enabled = HalalUi.input.isNotBlank() && HalalUi.busy.isEmpty(), icon = Icons.Filled.Search)
                GhostButton("Photo", { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    Modifier.weight(0.7f), icon = Icons.Filled.Image)
            }
            if (HalalUi.input.isNotBlank()) {
                Text("Clear", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(10.dp)).clickable { HalalUi.input = ""; HalalUi.result = null }
                        .padding(horizontal = 6.dp, vertical = 4.dp))
            }
        }

        if (HalalUi.busy.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 2.5.dp)
                Spacer(Modifier.width(10.dp))
                Text(HalalUi.busy, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        HalalUi.result?.let { ResultCard(it) }

        Spacer(Modifier.height(14.dp))
        Disclaimer()

        if (Repo.halal.isNotEmpty()) {
            SectionLabel("Checked before") {
                Text("Clear", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { askClear = true }.padding(horizontal = 8.dp, vertical = 2.dp))
            }
            GlassCard(padding = 6.dp) {
                Repo.halal.take(25).forEachIndexed { i, rec ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { HalalUi.input = rec.text; HalalUi.reopen(rec) }
                        .padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(rec.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            SmallNote(listOf(if (rec.barcode.isNotBlank()) rec.barcode else "", Fmt.ago(rec.at)).filter { it.isNotBlank() }.joinToString(" · "))
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusPill(rec.status)
                    }
                    if (i < minOf(Repo.halal.size, 25) - 1) SoftDivider(Modifier.padding(horizontal = 10.dp))
                }
            }
        }
        TabBarSpace()
    }

    if (askClear) {
        GlassDialog(onDismiss = { askClear = false }) {
            Text("Clear all past checks?", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(16.dp))
            PrimaryButton("Clear", { Repo.clearHalal(); askClear = false })
            Spacer(Modifier.height(8.dp))
            GhostButton("Keep them", { askClear = false })
        }
    }
}

@Composable
private fun BigAction(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(modifier.clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape).clickable(onClick = onClick).padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Bubble(icon, size = 46.dp, herb = icon == Icons.Filled.QrCodeScanner)
        Spacer(Modifier.height(8.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun ResultCard(r: HalalUi.Result) {
    Spacer(Modifier.height(16.dp))
    GlassCard(strong = true) {
        Text(r.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (r.subtitle.isNotBlank()) SmallNote(r.subtitle)
        val v = r.verdict
        if (v != null) {
            Spacer(Modifier.height(12.dp))
            val c = v.status.color()
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.copy(alpha = 0.12f)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(when (v.status) {
                    HalalStatus.HALAL -> Icons.Filled.CheckCircle
                    HalalStatus.HARAM -> Icons.Filled.Cancel
                    HalalStatus.DOUBTFUL -> Icons.Filled.Warning
                    HalalStatus.UNKNOWN -> Icons.AutoMirrored.Filled.HelpOutline
                }, null, tint = c, modifier = Modifier.size(34.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(v.headline, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = c)
                    Text(v.explain, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        if (r.warning.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Filled.Info, null, tint = DoubtColor, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(r.warning, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        val items = r.matches ?: v?.findings ?: emptyList()
        if (r.matches != null && items.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            SmallNote("This is not in the offline list. If it is a plant, mineral or plain chemical name it is usually fine; if unsure, ask a scholar or check for a halal logo.")
        }
        if (items.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(if (r.matches != null) "WHAT THE LIST SAYS" else "WHAT WAS FOUND", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            items.forEach { f -> FindingRow(f) }
        } else if (v != null && v.status == HalalStatus.HALAL && r.warning.isBlank()) {
            Spacer(Modifier.height(8.dp))
            SmallNote("No E-numbers or animal and alcohol ingredients were found.")
        }
        if (r.source.isNotBlank()) { Spacer(Modifier.height(10.dp)); SmallNote(r.source) }
    }
}

@Composable
fun FindingRow(f: Finding) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(f.title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            StatusPill(f.status)
        }
        if (f.note.isNotBlank()) Text(f.note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun Disclaimer() {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(DoubtColor.copy(alpha = 0.10f)).padding(14.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Filled.Info, null, tint = DoubtColor, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text("This is guidance only. The halal logo on the pack, the maker, or a trusted scholar has the final word. Makers change recipes, and the same E-number can come from plant or animal sources.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

// ------------------------------------------------------------------ E-number list

@Composable
fun ENumbersScreen(onBack: () -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val filters = listOf("All", "Haram", "Doubtful", "Halal")
    val all = remember { HalalDb.eNumbers.values.sortedBy { it.code.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 } }
    val shown = all.filter { e ->
        (q.isBlank() || e.code.contains(q.trim(), true) || e.name.contains(q.trim(), true)) && when (filter) {
            1 -> e.status == HalalStatus.HARAM
            2 -> e.status == HalalStatus.DOUBTFUL
            3 -> e.status == HalalStatus.HALAL
            else -> true
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp)) {
        item {
            PageHeader("E-number list", "${all.size} food additives, offline", onBack = onBack)
            GlassField(q, { q = it }, "", placeholder = "Search number or name")
            Spacer(Modifier.height(12.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                filters.forEachIndexed { i, f -> GlassChip(f, i == filter, { filter = i }) }
            }
            Spacer(Modifier.height(12.dp))
            SmallNote("Doubtful means it can be made from animals or with alcohol. In a product with a trusted halal logo it is normally from a halal source.")
            Spacer(Modifier.height(10.dp))
        }
        items(shown, key = { it.code }) { e ->
            GlassCard(padding = 12.dp, shape = RoundedCornerShape(18.dp)) {
                FindingRow(Finding(e.code, "${e.code} ${e.name}", e.status, e.note))
            }
            Spacer(Modifier.height(8.dp))
        }
        if (shown.isEmpty()) item { EmptyState(Icons.Filled.Search, "Nothing found", "Try only the number, like 471.") }
        item { Spacer(Modifier.height(40.dp)) }
    }
}
