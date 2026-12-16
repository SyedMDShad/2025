package bd.shad.floorplan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun Gap(h: Int = 12) = Spacer(Modifier.height(h.dp))

@Composable
fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
}

@Composable
fun ConfirmDialog(title: String, text: String, yes: String, onYes: () -> Unit, onNo: () -> Unit) {
    GlassDialog(onNo) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Gap(8)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Gap(18)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("Cancel", onNo, Modifier.weight(1f))
            GhostButton(yes, onYes, Modifier.weight(1f), color = Bad)
        }
    }
}

/**
 * A small field for a length. It accepts 12'6", 12 6, 12.5, 3.2 m, 150 cm and so on.
 * While you type, the plan changes as soon as the text is a valid length.
 */
@Composable
fun LengthField(label: String, inches: Double, units: Units, onChange: (Double) -> Unit, modifier: Modifier = Modifier, min: Double = 1.0) {
    var focused by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(Fmt.edit(inches, units)) }
    var bad by remember { mutableStateOf(false) }
    LaunchedEffect(inches, units, focused) { if (!focused) { text = Fmt.edit(inches, units); bad = false } }
    val shape = RoundedCornerShape(14.dp)
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp), maxLines = 1)
        Row(
            Modifier.fillMaxWidth().clip(shape).background(Glass.strongFill())
                .border(1.dp, if (bad) SolidColor(Bad) else Glass.edge(), shape).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = text,
                onValueChange = { s ->
                    text = s
                    val v = Fmt.parseLen(s, units)
                    bad = v == null || v < min
                    if (v != null && v >= min) onChange(v)
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(keyboardType = if (units == Units.FEET) KeyboardType.Text else KeyboardType.Decimal),
                modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label }
            )
            if (units == Units.METRES) Text("m", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A plain text field that writes every change straight away. */
@Composable
fun SmallTextField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, number: Boolean = false) {
    val shape = RoundedCornerShape(14.dp)
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp), maxLines = 1)
        Box(Modifier.fillMaxWidth().clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp)) {
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label }
            )
        }
    }
}

@Composable
fun HSpace(w: Int = 8) = Spacer(Modifier.width(w.dp))

