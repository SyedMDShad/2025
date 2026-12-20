package bd.shad.bazar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A quantity in the item's unit, written the way people say it: 0.5 kg is "500 গ্রাম", 0.25 L is "250 মিলি". */
fun qtyText(qty: Double, unit: String): String = when {
    unit == "kg" && qty < 1 -> Fmt.num(qty * 1000) + " " + t("গ্রাম", "g")
    unit == "L" && qty < 1 -> Fmt.num(qty * 1000) + " " + t("মিলি", "ml")
    else -> Fmt.num(qty) + " " + Units.name(unit)
}

/** The quick choices offered for each unit. */
fun qtyChoices(unit: String): List<Double> = when (unit) {
    "kg" -> listOf(0.1, 0.25, 0.5, 0.75, 1.0, 1.5, 2.0, 3.0, 4.0, 5.0, 10.0, 20.0, 25.0, 50.0)
    "L" -> listOf(0.1, 0.2, 0.25, 0.5, 1.0, 1.5, 2.0, 3.0, 5.0, 8.0, 10.0)
    "hali", "dozen" -> listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 10.0, 15.0, 30.0)
    else -> listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0, 12.0, 20.0)
}

/**
 * Pick how much to buy: tap a quick choice, double it, or type any amount (grams or ml are fine for kg and litre items).
 * Prices always stay per kg, litre or piece.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QtyDialog(title: String, unit: String, start: Double, onPick: (Double) -> Unit, onRemove: (() -> Unit)? = null, onDone: () -> Unit) {
    var value by remember { mutableStateOf(if (start > 0) start else 1.0) }
    var typed by remember { mutableStateOf("") }
    val small = unit == "kg" || unit == "L"
    var inSmall by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(qtyText(value, unit), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = cs.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    qtyChoices(unit).forEach { q -> Pill(qtyText(q, unit), q == value, { value = q; typed = "" }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SmallButton(t("দ্বিগুণ ×২", "Double ×2"), { value *= 2; typed = "" })
                    SmallButton(t("অর্ধেক ÷২", "Half ÷2"), { value /= 2; typed = "" })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NumField(typed, { typed = it; parseNum(it)?.takeIf { v -> v > 0 }?.let { v -> value = if (inSmall) v / 1000 else v } },
                        t("নিজে লিখুন", "Type amount") + " (" + (if (inSmall) (if (unit == "kg") t("গ্রাম", "g") else t("মিলি", "ml")) else Units.name(unit)) + ")",
                        Modifier.weight(1f))
                    if (small) Pill(if (unit == "kg") t("গ্রাম", "g") else t("মিলি", "ml"), inSmall, {
                        inSmall = !inSmall
                        parseNum(typed)?.takeIf { it > 0 }?.let { v -> value = if (inSmall) v / 1000 else v }
                    })
                }
                if (onRemove != null) Text(t("লিস্ট থেকে সরান", "Remove from list"), color = C.Chili,
                    modifier = Modifier.fillMaxWidth().padding6().clickableNoRipple { onRemove(); onDone() })
            }
        },
        confirmButton = { TextButton({ if (value > 0) onPick(value); onDone() }) { Text(t("ঠিক আছে", "OK")) } },
        dismissButton = { TextButton(onDone) { Text(t("বাতিল", "Cancel")) } }
    )
}

private fun Modifier.padding6(): Modifier = this.then(Modifier.padding(vertical = 6.dp))
private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.then(Modifier.clickable(onClick = onClick))
