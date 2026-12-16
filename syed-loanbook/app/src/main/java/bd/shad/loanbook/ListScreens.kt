package bd.shad.loanbook

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** True when the search words match any of the texts (case does not matter; amounts match too). */
fun matches(q: String, vararg texts: String): Boolean {
    val words = q.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return true
    val hay = texts.joinToString(" ").lowercase()
    return words.all { w -> hay.contains(w) || hay.contains(w.replace(",", "")) }
}

@Composable
fun SearchBox(value: String, onChange: (String) -> Unit, hint: String) {
    GlassField(value, onChange, label = "", placeholder = hint, modifier = Modifier.fillMaxWidth())
}

@Composable
fun PeopleScreen(nav: Nav) {
    var q by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val loans = Repo.loans.toList()
    val rows = Repo.people.map { p -> val ls = loans.filter { it.personId == p.id }; Triple(p, Ledger.net(ls), ls) }
        .filter { (p, net, ls) ->
            matches(q, p.name, p.phone, p.note, ls.joinToString(" ") { it.note }) && when (filter) {
                1 -> net > 0; 2 -> net < 0; 3 -> net == 0L; else -> true
            }
        }
        .sortedWith(compareByDescending<Triple<Person, Long, List<Loan>>> { kotlin.math.abs(it.second) }.thenBy { it.first.name.lowercase() })

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        item {
            LargeTitle("People", subtitle = "${Repo.people.size} in your book") {
                GlassCircleButton(Icons.Filled.PersonAdd, "Add person", { nav.open(Page.EditPerson(null)) })
            }
            SearchBox(q, { q = it }, "Search name, phone or note")
            Spacer(Modifier.height(10.dp))
            Segmented(listOf("All", "Owe me", "I owe", "Settled"), filter, { filter = it })
            Spacer(Modifier.height(12.dp))
        }
        if (rows.isEmpty()) item {
            GlassCard {
                Text(if (Repo.people.isEmpty()) "No people yet" else "Nobody matches", style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface)
                SmallNote(if (Repo.people.isEmpty()) "Add a person, or add a loan and the person is added with it." else "Try other words or another filter.")
            }
        }
        items(rows, key = { it.first.id }) { (p, net, ls) ->
            GlassCard(Modifier.padding(bottom = 10.dp), padding = 14.dp, onClick = { nav.open(Page.PersonPage(p.id)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(p.name)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val open = ls.count { !it.settled }
                        SmallNote(listOfNotNull(p.phone.ifBlank { null }, if (open > 0) "$open open" else if (ls.isNotEmpty()) "all settled" else "no loans").joinToString(" · "))
                    }
                    NetText(net)
                }
            }
        }
        item { TabBarSpace() }
    }
}

/** "Owes you Tk 500" in green-teal, "You owe Tk 200" in red, or "Settled". */
@Composable
fun NetText(net: Long) {
    Column(horizontalAlignment = Alignment.End) {
        when {
            net > 0 -> { Text(Fmt.tk(net), style = MaterialTheme.typography.titleMedium, color = InColor, maxLines = 1); SmallNote("owes you") }
            net < 0 -> { Text(Fmt.tk(-net), style = MaterialTheme.typography.titleMedium, color = OutColor, maxLines = 1); SmallNote("you owe") }
            else -> SmallNote("Settled")
        }
    }
}

@Composable
fun LoansScreen(nav: Nav) {
    var q by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var kind by rememberSaveable { mutableIntStateOf(0) }
    val today = LedgerClock.today()
    val rows = Repo.loans.toList().filter { l ->
        val p = Repo.person(l.personId)
        matches(q, p?.name ?: "", p?.phone ?: "", l.note, Fmt.plain(l.amount), Fmt.amount(l.amount), Fmt.date(l.day)) &&
            when (filter) { 0 -> !l.settled; 1 -> l.overdue(today); 2 -> l.settled; else -> true } &&
            when (kind) { 1 -> l.kind == Kind.LENT; 2 -> l.kind == Kind.BORROWED; else -> true }
    }.sortedWith(
        if (filter == 2 || filter == 3) compareByDescending<Loan> { it.lastActivity }.thenByDescending { it.created }
        else compareBy<Loan> { it.due ?: Long.MAX_VALUE }.thenByDescending { it.day }
    )
    val sum = rows.filter { !it.settled }.sumOf { it.signedLeft }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        item {
            LargeTitle("Loans", subtitle = "${rows.size} shown") {
                GlassCircleButton(Icons.Filled.Add, "Add loan", { nav.open(Page.EditLoan(null)) })
            }
            SearchBox(q, { q = it }, "Search name, note, amount or date")
            Spacer(Modifier.height(10.dp))
            Segmented(listOf("Open", "Late", "Settled", "All"), filter, { filter = it })
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassChip("Both", kind == 0, { kind = 0 })
                GlassChip("I gave", kind == 1, { kind = 1 })
                GlassChip("I took", kind == 2, { kind = 2 })
            }
            if (filter != 2 && rows.isNotEmpty()) {
                SmallNote(
                    when { sum > 0 -> "These add up to ${Fmt.tk(sum)} owed to you."; sum < 0 -> "These add up to ${Fmt.tk(-sum)} you owe."; else -> "These balance out." },
                    Modifier.padding(start = 6.dp, top = 10.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        if (rows.isEmpty()) item {
            GlassCard {
                Text(if (Repo.loans.isEmpty()) "No loans yet" else "Nothing here", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                SmallNote(if (Repo.loans.isEmpty()) "Press + to add money you gave or took." else "Try another filter or other words.")
            }
        }
        items(rows, key = { it.id }) { l ->
            GlassCard(Modifier.padding(bottom = 8.dp), padding = 4.dp) {
                LoanRow(l, today, showPerson = true) { nav.open(Page.LoanPage(l.id)) }
            }
        }
        item { TabBarSpace() }
    }
}
