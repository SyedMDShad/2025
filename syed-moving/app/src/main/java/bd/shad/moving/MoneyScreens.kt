package bd.shad.moving

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

fun kindIcon(k: String): ImageVector = when (k) {
    "Truck / pickup" -> Icons.Filled.LocalShipping
    "Labour" -> Icons.Filled.Engineering
    "Packing material" -> Icons.Filled.Inventory2
    "House advance", "Rent" -> Icons.Filled.Home
    "Utilities" -> Icons.Filled.Bolt
    "Technician" -> Icons.Filled.Build
    "Food & tips" -> Icons.Filled.Restaurant
    "Transport" -> Icons.Filled.DirectionsCar
    else -> Icons.Filled.Payments
}

@Composable
fun MoneyScreen(nav: Nav) {
    val move = Repo.current() ?: return NoMoveYet(nav, "Costs")
    val today = Clock.today()
    val list = Repo.expenses.filter { it.moveId == move.id }.sortedWith(compareByDescending<Expense> { it.day }.thenByDescending { it.created })
    val spent = list.sumOf { it.amount }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle("Costs", move.name) { GlassCircleButton(Icons.Filled.Add, "Add cost", { nav.open(Page.EditExpense(null)) }) }
        GlassCard(strong = true) {
            Text("SPENT ON THIS MOVE", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
            Text(Fmt.tk(spent), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onSurface)
            if (move.budget > 0) {
                Spacer(Modifier.height(10.dp))
                Bar(spent.toFloat() / move.budget, color = if (spent > move.budget) DangerColor else DoneColor)
                Spacer(Modifier.height(6.dp))
                val left = move.budget - spent
                SmallNote("Budget ${Fmt.tk(move.budget)} · " + if (left >= 0) "${Fmt.tk(left)} left" else "${Fmt.tk(-left)} over budget",
                    color = if (left < 0) DangerColor else androidx.compose.ui.graphics.Color.Unspecified)
            } else {
                Text("Set a budget", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clickable { nav.open(Page.EditMove(move.id)) }.padding(top = 8.dp))
            }
        }
        val byKind = Plan.spentByKind(move.id, Repo.expenses)
        if (byKind.isNotEmpty()) {
            SectionLabel("By kind")
            GlassCard {
                byKind.forEachIndexed { i, (k, v) ->
                    if (i > 0) Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Bubble(kindIcon(k), size = 30.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(k, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        Text(Fmt.tk(v), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(Modifier.height(6.dp))
                    Bar(if (spent == 0L) 0f else v.toFloat() / spent)
                }
            }
        }
        SectionLabel("All costs")
        if (list.isEmpty()) {
            EmptyState(Icons.Filled.Payments, "No costs yet", "Write down the truck, labour, advance, boxes and tips as you pay.") {
                PrimaryButton("Add a cost", { nav.open(Page.EditExpense(null)) }, icon = Icons.Filled.Add)
            }
        } else GlassCard(padding = 8.dp) {
            list.forEachIndexed { i, e ->
                if (i > 0) SoftDivider(Modifier.padding(start = 60.dp))
                Row(Modifier.fillMaxWidth().clickable { nav.open(Page.EditExpense(e.id)) }.padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Bubble(kindIcon(e.kind), size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        SmallNote(e.kind + " · " + Fmt.shortDate(e.day, today) + if (e.note.isNotBlank()) " · " + e.note else "")
                    }
                    Text(Fmt.tk(e.amount), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        TabBarSpace()
    }
}

@Composable
fun EditExpenseScreen(id: String?, nav: Nav) {
    val old = Repo.expense(id)
    val move = Repo.move(old?.moveId) ?: Repo.current()
    if (move == null) { NoMoveYet(nav, "Cost"); return }
    var title by remember { mutableStateOf(old?.title ?: "") }
    var kind by remember { mutableStateOf(old?.kind ?: ExpenseKinds.first()) }
    var amount by remember { mutableStateOf(old?.amount?.let { Fmt.plain(it) } ?: "") }
    var day by remember { mutableStateOf(old?.day ?: Clock.today()) }
    var note by remember { mutableStateOf(old?.note ?: "") }
    var pickDay by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).imePadding()) {
        PageHeader(if (old == null) "New cost" else "Edit cost", move.name, onBack = { nav.back() })
        GlassCard {
            GlassField(amount, { amount = it }, "Amount", placeholder = "0", number = true, suffix = "Tk")
            Spacer(Modifier.height(14.dp))
            Text("Kind", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            ChipRow(ExpenseKinds, kind, { kind = it })
            Spacer(Modifier.height(14.dp))
            GlassField(title, { title = it }, "What for (optional)", placeholder = kind)
            Spacer(Modifier.height(14.dp))
            PickField("Day", Fmt.longDate(day), "", { pickDay = true }, icon = Icons.Filled.Event)
            Spacer(Modifier.height(14.dp))
            GlassField(note, { note = it }, "Note (optional)", placeholder = "Paid to, paid by, bKash or cash…")
        }
        if (err.isNotBlank()) SmallNote(err, Modifier.padding(top = 10.dp), color = DangerColor)
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Save", {
            val a = Fmt.parse(amount)
            if (a == null || a == 0L) err = "Write the amount in Taka."
            else {
                Repo.upsertExpense((old ?: Expense(moveId = move.id, title = "", amount = 0, day = day)).copy(
                    title = title.trim().ifBlank { kind }, kind = kind, amount = a, day = day, note = note.trim()))
                nav.back()
            }
        }, icon = Icons.Filled.Check)
        if (old != null) {
            Spacer(Modifier.height(10.dp))
            GhostButton("Delete cost", { askDelete = true }, icon = Icons.Filled.Delete, color = DangerColor)
        }
        Spacer(Modifier.height(40.dp))
    }
    if (pickDay) DayPicker(day, { pickDay = false }) { day = it }
    if (askDelete && old != null) ConfirmDialog("Delete this cost?", "${old.title}, ${Fmt.tk(old.amount)}", "Delete", { askDelete = false }) {
        askDelete = false; Repo.deleteExpense(old.id); nav.back()
    }
}
