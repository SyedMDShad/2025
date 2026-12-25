package bd.shad.bazar

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** A short message that floats above the tab bar for a few seconds. */
object Toaster {
    var msg by mutableStateOf<String?>(null)
    var stamp by mutableStateOf(0L)
    fun show(s: String) { msg = s; stamp = System.nanoTime() }
}

@Composable
fun TopBar(title: String, sub: String? = null, onBack: () -> Unit, right: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RoundIcon(Icons.AutoMirrored.Filled.ArrowBack, onBack, size = 42.dp, desc = t("ফিরে যান", "Back"))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.h2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = Type.small, color = P.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { right() }
    }
}

@Composable
fun Field(value: String, onValue: (String) -> Unit, label: String, modifier: Modifier = Modifier.fillMaxWidth(), number: Boolean = false) {
    OutlinedTextField(
        value, onValue, label = { Text(label) }, singleLine = true, modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = P.primary, unfocusedBorderColor = P.line, focusedLabelColor = P.primary,
            unfocusedLabelColor = P.ink2, cursorColor = P.primary, focusedTextColor = P.ink, unfocusedTextColor = P.ink,
            focusedContainerColor = P.surface, unfocusedContainerColor = P.surface,
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val st = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                st.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text(t("ঠিক আছে", "OK"), color = P.primary, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onDismiss) { Text(t("বাতিল", "Cancel"), color = P.ink2) } }
    ) { DatePicker(st) }
}

@Composable
fun ConfirmDialog(title: String, body: String, yes: String, onYes: () -> Unit, onDismiss: () -> Unit, danger: Boolean = false) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.surface,
        title = { Text(title, style = Type.h2) },
        text = { Text(body, style = Type.body, color = P.ink2) },
        confirmButton = { TextButton({ onYes(); onDismiss() }) { Text(yes, color = if (danger) P.bad else P.primary, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onDismiss) { Text(t("বাতিল", "Cancel"), color = P.ink2) } }
    )
}

/** A ring that fills as items get bought. */
@Composable
fun ProgressRing(done: Int, total: Int, size: Dp = 64.dp, stroke: Dp = 7.dp) {
    val frac = if (total == 0) 0f else done.toFloat() / total
    val track = P.surface2; val fill = P.primary
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx(); val d = this.size.minDimension - w
            val tl = Offset(w / 2, w / 2)
            drawArc(track, 0f, 360f, false, tl, Size(d, d), style = Stroke(w))
            if (frac > 0f) drawArc(fill, -90f, 360f * frac, false, tl, Size(d, d), style = Stroke(w, cap = StrokeCap.Round))
        }
        Text(digits("$done/$total"), style = Type.tiny.copy(fontWeight = FontWeight.ExtraBold), color = P.ink)
    }
}

/** Opens the phone's speech recogniser in Bangla (or English) and hands back what was said. */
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
            Toaster.show(t("এই ফোনে কথা বলে খোঁজা চালু নেই।", "Voice search isn't available on this phone."))
        }
        Unit
    }
}

// ---------- quantities ----------

/** A quantity the way people say it: 0.5 kg is "৫০০ গ্রাম", 0.25 L is "২৫০ মিলি". */
fun qtyText(qty: Double, unit: String): String = when {
    unit == "kg" && qty < 1 -> Fmt.num(qty * 1000) + " " + t("গ্রাম", "g")
    unit == "L" && qty < 1 -> Fmt.num(qty * 1000) + " " + t("মিলি", "ml")
    else -> Fmt.num(qty) + " " + Units.name(unit)
}

/** The quick choices offered for each unit. */
fun qtyChoices(unit: String): List<Double> = when (unit) {
    "kg" -> listOf(0.25, 0.5, 1.0, 1.5, 2.0, 3.0, 5.0, 10.0)
    "L" -> listOf(0.25, 0.5, 1.0, 2.0, 5.0)
    "hali", "dozen" -> listOf(1.0, 2.0, 3.0, 5.0, 10.0)
    else -> listOf(1.0, 2.0, 3.0, 4.0, 5.0, 10.0)
}

/** How much one tap on + or − changes the amount. */
fun qtyStep(unit: String, qty: Double): Double = when (unit) {
    "kg", "L" -> if (qty < 1.0) 0.25 else if (qty < 5.0) 0.5 else 1.0
    else -> 1.0
}

fun defaultQty(unit: String): Double = 1.0

// ---------- prices on lists ----------

fun lineEstimate(l: ListItem, areaId: String): Double? = Prices.estimate(l.itemId, areaId)?.let { it * l.qty }

fun listEstimate(s: ShopList): Double = s.items.sumOf { it.paid ?: lineEstimate(it, s.areaId) ?: 0.0 }

fun listTitle(s: ShopList): String = s.title.ifBlank { (Repo.profile(s.profileId)?.name ?: "") + " " + t("বাজার", "bazar") }

/** "৳৫৫–৬০" for an item in an area, or null when no real price is known. */
fun priceText(itemId: String, areaId: String): String? = Prices.range(itemId, areaId)?.let { Fmt.range(it.lo, it.hi) }

@Composable
fun sourceColor(f: RangeFrom): Color = when (f) {
    RangeFrom.MINE, RangeFrom.AREA -> P.accent
    RangeFrom.OFFICIAL, RangeFrom.NATIONAL -> C.Sky
    RangeFrom.ONLINE -> P.primary
}

/** Price, its unit and where it came from; or a quiet "no price" note. */
@Composable
fun PriceLine(item: Item, areaId: String, big: Boolean = false) {
    val r = Prices.range(item.id, areaId)
    if (r == null) {
        Text(t("দাম পাওয়া যায়নি", "No price yet"), style = Type.small.copy(fontWeight = FontWeight.Medium), color = P.ink3)
        return
    }
    Row(verticalAlignment = Alignment.Bottom) {
        Text(Fmt.range(r.lo, r.hi), style = if (big) Type.bigPrice else Type.price, color = P.ink)
        Text(" /" + Units.name(item.unit), style = Type.small, color = P.ink2, modifier = Modifier.padding(bottom = if (big) 6.dp else 2.dp))
    }
}
