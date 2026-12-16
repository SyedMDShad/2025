package bd.shad.health

import androidx.compose.material3.*
import androidx.compose.runtime.*
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** Clock picker for a time of day, given and returned as minutes after midnight. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickDialog(title: String, minute: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val st = rememberTimePickerState(minute / 60, minute % 60, Fmt.use24)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(st) },
        confirmButton = { TextButton({ onPick(st.hour * 60 + st.minute); onDismiss() }) { Text("OK") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } }
    )
}

/** Calendar picker for a day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickDialog(day: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit, clearText: String = "", onClear: () -> Unit = {}) {
    val st = rememberDatePickerState(initialSelectedDateMillis = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                st.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = {
            if (clearText.isNotBlank()) TextButton({ onClear(); onDismiss() }) { Text(clearText) }
            else TextButton(onDismiss) { Text("Cancel") }
        }
    ) { DatePicker(st) }
}

/** Picks a day and then a time; returns the moment in milliseconds. */
@Composable
fun DateTimePick(at: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    var day by remember { mutableStateOf<LocalDate?>(null) }
    val z = Instant.ofEpochMilli(at).atZone(Fmt.zone)
    val d = day
    if (d == null) DatePickDialog(z.toLocalDate(), { day = it }, { if (day == null) onDismiss() })
    else TimePickDialog("Time", z.hour * 60 + z.minute, { m ->
        onPick(d.atTime(LocalTime.of(m / 60, m % 60)).atZone(Fmt.zone).toInstant().toEpochMilli())
    }, onDismiss)
}
