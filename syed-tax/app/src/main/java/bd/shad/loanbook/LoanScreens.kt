package bd.shad.loanbook

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private const val DAY_MS = 86_400_000L

@Composable
fun LoanScreen(id: String, nav: Nav) {
    val l = Repo.loan(id) ?: return  // just deleted: draw nothing
    val p = Repo.person(l.personId)
    val today = LedgerClock.today()
    var payDialog by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var askSettle by remember { mutableStateOf(false) }
    var delPay by remember { mutableStateOf<Payment?>(null) }
    val lent = l.kind == Kind.LENT

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        PageHeader(if (lent) "You gave" else "You took", p?.name ?: "", onBack = nav::back) {
            GlassCircleButton(Icons.Filled.Edit, "Edit loan", { nav.open(Page.EditLoan(id)) })
        }
        val shape = RoundedCornerShape(28.dp)
        Column(Modifier.fillMaxWidth().clip(shape).background(HeroBrush).border(1.dp, Glass.edge(), shape).padding(22.dp)) {
            Text(if (l.settled) "FULLY PAID BACK" else if (lent) "THEY STILL OWE YOU" else "YOU STILL OWE",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = CopperLight)
            Text(Fmt.tk(l.left), style = MaterialTheme.typography.headlineLarge,
                color = if (l.settled) Color.White else if (lent) Color(0xFF9FE3D0) else Color(0xFFFFB8A8), maxLines = 1)
            Spacer(Modifier.height(14.dp))
            val frac = if (l.amount > 0) (l.paid.toFloat() / l.amount).coerceIn(0f, 1f) else 0f
            LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = Copper, trackColor = Color.White.copy(alpha = 0.18f), drawStopIndicator = {}, gapSize = 0.dp)
            Spacer(Modifier.height(10.dp))
            Row {
                Column(Modifier.weight(1f)) {
                    Text("Amount", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
                    Text(Fmt.tk(l.amount), style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text("Paid back", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
                    Text(Fmt.tk(l.paid), style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
            }
            if (l.paid > l.amount) {
                Spacer(Modifier.height(8.dp))
                Text("${Fmt.tk(l.paid - l.amount)} more than the loan was paid back.", style = MaterialTheme.typography.bodySmall, color = Color(0xFFFFD2B8))
            }
        }

        Spacer(Modifier.height(14.dp))
        GlassCard(padding = 16.dp) {
            InfoLine("Person", p?.name ?: "Unknown", onClick = p?.let { { nav.open(Page.PersonPage(it.id)) } })
            SoftDivider(Modifier.padding(vertical = 10.dp))
            InfoLine("Date", Fmt.date(l.day))
            SoftDivider(Modifier.padding(vertical = 10.dp))
            InfoLine("Due date", l.due?.let { Fmt.date(it) + if (!l.settled) "  ·  " + Fmt.dueText(it, today) else "" } ?: "No due date",
                color = if (l.overdue(today)) OutColor else null)
            if (l.note.isNotBlank()) {
                SoftDivider(Modifier.padding(vertical = 10.dp))
                InfoLine("Note", l.note)
            }
        }

        if (!l.settled) {
            Spacer(Modifier.height(14.dp))
            PrimaryButton(if (lent) "They paid back" else "I paid back", { payDialog = true }, icon = Icons.Filled.Payments)
            Spacer(Modifier.height(10.dp))
            GhostButton("Mark fully paid", { askSettle = true }, icon = Icons.Filled.Check)
        }

        SectionLabel("Repayments")
        if (l.payments.isEmpty()) GlassCard(padding = 14.dp) { SmallNote("Nothing paid back yet.") }
        else GlassCard(padding = 6.dp) {
            l.payments.sortedWith(compareByDescending<Payment> { it.day }.thenByDescending { it.created }).forEachIndexed { i, pay ->
                if (i > 0) SoftDivider(Modifier.padding(horizontal = 12.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Fmt.tk(pay.amount), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface)
                        SmallNote(Fmt.date(pay.day) + if (pay.note.isNotBlank()) " · " + pay.note else "")
                    }
                    Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).clickable { delPay = pay }
                        .semantics { contentDescription = "Delete repayment" }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Close, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        GhostButton("Delete loan", { askDelete = true }, icon = Icons.Filled.Delete, color = OutColor)
        Spacer(Modifier.height(40.dp))
    }

    if (payDialog) PaymentDialog(l, onDismiss = { payDialog = false }) { pay -> Repo.addPayment(l.id, pay); payDialog = false }
    if (askSettle) ConfirmDialog("Mark fully paid?",
        "This adds a repayment of ${Fmt.tk(l.left)} dated today, so nothing is left.", "Mark paid", onDismiss = { askSettle = false }) {
        Repo.addPayment(l.id, Payment(amount = l.left, day = today, note = "Settled")); askSettle = false
    }
    if (askDelete) ConfirmDialog("Delete this loan?",
        "The loan of ${Fmt.tk(l.amount)} and its ${l.payments.size} repayment" + (if (l.payments.size == 1) "" else "s") + " will be deleted. It cannot be undone.",
        "Delete", onDismiss = { askDelete = false }) {
        askDelete = false
        Repo.deleteLoan(l.id)
        nav.stack.removeAll { (it is Page.LoanPage && it.id == l.id) || (it is Page.EditLoan && it.id == l.id) }
    }
    delPay?.let { pay ->
        ConfirmDialog("Delete this repayment?", "${Fmt.tk(pay.amount)} on ${Fmt.date(pay.day)} will be removed.", "Delete",
            onDismiss = { delPay = null }) { Repo.deletePayment(l.id, pay.id); delPay = null }
    }
}

@Composable
private fun InfoLine(label: String, value: String, color: Color? = null, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier), verticalAlignment = Alignment.Top) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(90.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = color ?: if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
    }
}

@Composable
fun PaymentDialog(l: Loan, onDismiss: () -> Unit, onSave: (Payment) -> Unit) {
    var amount by remember { mutableStateOf(Fmt.plain(l.left)) }
    var day by remember { mutableLongStateOf(LedgerClock.today()) }
    var note by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    GlassDialog(onDismiss) {
        Text(if (l.kind == Kind.LENT) "They paid back" else "I paid back", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        SmallNote("${Fmt.tk(l.left)} is left on this loan.", Modifier.padding(top = 4.dp, bottom = 14.dp))
        GlassField(amount, { amount = it; err = "" }, "Amount", number = true, suffix = "Tk")
        Spacer(Modifier.height(12.dp))
        DateField("Date", day, { day = it })
        Spacer(Modifier.height(12.dp))
        GlassField(note, { note = it }, "Note (optional)", placeholder = "Cash, bKash, Nagad…")
        if (err.isNotBlank()) SmallNote(err, Modifier.padding(top = 8.dp), color = OutColor)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("Cancel", onDismiss, Modifier.weight(1f))
            PrimaryButton("Save", {
                val a = Fmt.parse(amount)
                when {
                    a == null || a <= 0 -> err = "Please write the amount."
                    a > l.left -> err = "That is more than the ${Fmt.tk(l.left)} left."
                    else -> onSave(Payment(amount = a, day = day, note = note.trim()))
                }
            }, Modifier.weight(1f))
        }
    }
}

/** A box that shows a date and opens a calendar when pressed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, day: Long?, onPick: (Long) -> Unit, modifier: Modifier = Modifier, empty: String = "Pick a date", onClear: (() -> Unit)? = null) {
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        Row(
            Modifier.fillMaxWidth().clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape)
                .clickable { open = true }.padding(horizontal = 14.dp, vertical = 13.dp).semantics { contentDescription = label },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.CalendarMonth, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(day?.let { Fmt.date(it) } ?: empty, style = MaterialTheme.typography.bodyLarge,
                color = if (day != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (day != null && onClear != null) {
                Icon(Icons.Filled.Close, "Clear $label", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClear))
            }
        }
    }
    if (open) {
        val state = rememberDatePickerState(initialSelectedDateMillis = (day ?: LedgerClock.today()) * DAY_MS)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton({ state.selectedDateMillis?.let { onPick(Math.floorDiv(it, DAY_MS)) }; open = false }) { Text("OK") } },
            dismissButton = { TextButton({ open = false }) { Text("Cancel") } }
        ) { DatePicker(state) }
    }
}

@Composable
fun EditLoanScreen(id: String?, personId: String?, kindIn: Kind, nav: Nav) {
    val old = id?.let { Repo.loan(it) }
    val fixedPerson = (old?.personId ?: personId)?.let { Repo.person(it) }
    var kind by remember { mutableStateOf(old?.kind ?: kindIn) }
    var name by remember { mutableStateOf(fixedPerson?.name ?: "") }
    var phone by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf(old?.let { Fmt.plain(it.amount) } ?: "") }
    var day by remember { mutableLongStateOf(old?.day ?: LedgerClock.today()) }
    var due by remember { mutableStateOf(old?.due) }
    var note by remember { mutableStateOf(old?.note ?: "") }
    var err by remember { mutableStateOf("") }
    var pickedPerson by remember { mutableStateOf(fixedPerson) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 18.dp)) {
        PageHeader(if (old == null) "New loan" else "Edit loan", onBack = nav::back)
        Segmented(listOf("I gave money", "I took money"), kind.ordinal, { kind = Kind.entries[it] })
        SmallNote(if (kind == Kind.LENT) "You gave money. They have to pay you back." else "You took money. You have to pay them back.",
            Modifier.padding(start = 6.dp, top = 8.dp, bottom = 12.dp))
        GlassCard {
            if (pickedPerson != null) {
                Text("Person", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(pickedPerson!!.name, size = 38.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(pickedPerson!!.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (old == null && personId == null) Text("Change", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { pickedPerson = null; name = "" }.padding(6.dp))
                }
            } else {
                GlassField(name, { name = it; err = "" }, "Person", placeholder = "Name")
                val sugg = if (name.isBlank()) Repo.people.sortedByDescending { pp -> Repo.loans.filter { it.personId == pp.id }.maxOfOrNull { it.created } ?: pp.created }.take(6)
                else Repo.people.filter { it.name.contains(name.trim(), ignoreCase = true) }.take(6)
                if (sugg.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        sugg.forEach { s -> GlassChip(s.name, false, { pickedPerson = s; name = s.name }) }
                    }
                }
                if (name.isNotBlank() && Repo.people.none { it.name.equals(name.trim(), ignoreCase = true) }) {
                    Spacer(Modifier.height(12.dp))
                    GlassField(phone, { phone = it }, "Phone (optional)", placeholder = "01XXXXXXXXX", phone = true)
                    SmallNote("${name.trim()} will be added to your people.", Modifier.padding(start = 4.dp, top = 6.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            GlassField(amount, { amount = it; err = "" }, "Amount", placeholder = "0", number = true, suffix = "Tk")
            Spacer(Modifier.height(14.dp))
            DateField("Date", day, { day = it })
            Spacer(Modifier.height(14.dp))
            DateField("Due date (optional)", due, { due = it }, empty = "No due date", onClear = { due = null })
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                listOf("1 week" to 7L, "2 weeks" to 14L, "1 month" to 30L, "3 months" to 91L).forEach { (t, d) ->
                    GlassChip(t, due == day + d, { due = day + d })
                }
            }
            Spacer(Modifier.height(14.dp))
            GlassField(note, { note = it }, "Note (optional)", placeholder = "What it was for", singleLine = false)
        }
        if (err.isNotBlank()) SmallNote(err, Modifier.padding(start = 6.dp, top = 10.dp), color = OutColor)
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Save", {
            val a = Fmt.parse(amount)
            val n = name.trim()
            when {
                pickedPerson == null && n.isEmpty() -> err = "Please write who it is."
                a == null || a <= 0 -> err = "Please write the amount."
                old != null && a < old.paid -> err = "The amount cannot be less than the ${Fmt.tk(old.paid)} already paid back."
                due != null && due!! < day -> err = "The due date is before the loan date."
                else -> {
                    val person = pickedPerson ?: Repo.personByName(n, phone)
                    val loan = (old ?: Loan(personId = person.id, kind = kind, amount = a, day = day))
                        .copy(personId = person.id, kind = kind, amount = a, day = day, due = due, note = note.trim())
                    Repo.upsertLoan(loan)
                    if (old == null) nav.replace(Page.LoanPage(loan.id)) else nav.back()
                }
            }
        })
        Spacer(Modifier.height(40.dp))
    }
}
