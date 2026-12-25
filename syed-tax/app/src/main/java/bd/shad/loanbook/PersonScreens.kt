package bd.shad.loanbook

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PersonScreen(id: String, nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = Repo.person(id)
    // Gone (just deleted): draw nothing; the page is already off the stack.
    if (p == null) return
    val today = LedgerClock.today()
    val ls = Repo.loans.filter { it.personId == id }
    val net = Ledger.net(ls)
    val t = Ledger.totals(ls, today)
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Export.pdf(ctx, uri, id) } }
            Toast.makeText(ctx, if (r.isSuccess) "Statement saved" else "Could not save the statement", Toast.LENGTH_SHORT).show()
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        PageHeader(p.name, if (p.phone.isNotBlank()) p.phone else "", onBack = nav::back) {
            GlassCircleButton(Icons.Filled.Edit, "Edit person", { nav.open(Page.EditPerson(id)) })
        }
        val shape = RoundedCornerShape(28.dp)
        Column(Modifier.fillMaxWidth().clip(shape).background(HeroBrush).border(1.dp, Glass.edge(), shape).padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(p.name, size = 52.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        when { net > 0 -> "OWES YOU"; net < 0 -> "YOU OWE"; else -> "ALL SETTLED" },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = CopperLight
                    )
                    Text(Fmt.tk(kotlin.math.abs(net)), style = MaterialTheme.typography.headlineMedium,
                        color = when { net > 0 -> Color(0xFF9FE3D0); net < 0 -> Color(0xFFFFB8A8); else -> Color.White }, maxLines = 1)
                }
            }
            if (t.owedToMe > 0 && t.iOwe > 0) {
                Spacer(Modifier.height(10.dp))
                Text("They owe you ${Fmt.tk(t.owedToMe)} and you owe them ${Fmt.tk(t.iOwe)}.",
                    style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f))
            }
            if (t.overdue > 0) {
                Spacer(Modifier.height(6.dp))
                Text("${t.overdue} late", style = MaterialTheme.typography.bodySmall, color = Color(0xFFFFB8A8))
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("Gave money", { nav.open(Page.EditLoan(null, id, Kind.LENT)) }, Modifier.weight(1f), Icons.AutoMirrored.Filled.CallMade, InColor)
            GhostButton("Took money", { nav.open(Page.EditLoan(null, id, Kind.BORROWED)) }, Modifier.weight(1f), Icons.AutoMirrored.Filled.CallReceived, OutColor)
        }
        if (p.phone.isNotBlank() || ls.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (p.phone.isNotBlank()) GhostButton("Call", {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + p.phone.filter { it.isDigit() || it == '+' }))) }
                }, Modifier.weight(1f), Icons.Filled.Call)
                if (ls.isNotEmpty()) GhostButton("Statement PDF", {
                    pdf.launch("Loan statement - ${p.name} - ${Fmt.iso(today)}.pdf")
                }, Modifier.weight(1f), Icons.Filled.PictureAsPdf)
            }
        }
        if (p.note.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            GlassCard(padding = 14.dp) { SmallNote(p.note) }
        }

        val open = ls.filter { !it.settled }.sortedWith(compareBy<Loan> { it.due ?: Long.MAX_VALUE }.thenByDescending { it.day })
        val done = ls.filter { it.settled }.sortedByDescending { it.lastActivity }
        if (open.isNotEmpty()) {
            SectionLabel("Open")
            GlassCard(padding = 6.dp) {
                open.forEachIndexed { i, l ->
                    if (i > 0) SoftDivider(Modifier.padding(horizontal = 12.dp))
                    LoanRow(l, today, showPerson = false) { nav.open(Page.LoanPage(l.id)) }
                }
            }
        }
        if (done.isNotEmpty()) {
            SectionLabel("Settled")
            GlassCard(padding = 6.dp) {
                done.forEachIndexed { i, l ->
                    if (i > 0) SoftDivider(Modifier.padding(horizontal = 12.dp))
                    LoanRow(l, today, showPerson = false) { nav.open(Page.LoanPage(l.id)) }
                }
            }
        }
        if (ls.isEmpty()) {
            Spacer(Modifier.height(14.dp))
            GlassCard { SmallNote("No loans with ${p.name} yet. Use the buttons above to add one.") }
        }

        val st = Ledger.statement(ls)
        if (st.isNotEmpty()) {
            SectionLabel("Running balance")
            GlassCard(padding = 14.dp) {
                st.takeLast(30).reversed().forEachIndexed { i, line ->
                    if (i > 0) SoftDivider(Modifier.padding(vertical = 8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(line.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2)
                            SmallNote(Fmt.date(line.day))
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text((if (line.change >= 0) "+" else "-") + Fmt.amount(kotlin.math.abs(line.change)),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (line.change >= 0) InColor else OutColor)
                            SmallNote("Balance " + Fmt.amount(line.balance))
                        }
                    }
                }
                if (st.size > 30) SmallNote("Showing the latest 30. The statement PDF has all of them.", Modifier.padding(top = 10.dp))
                SmallNote("Plus means they owe you more, minus means you owe them more.", Modifier.padding(top = 10.dp))
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
fun EditPersonScreen(id: String?, nav: Nav) {
    val old = id?.let { Repo.person(it) }
    var name by remember { mutableStateOf(old?.name ?: "") }
    var phone by remember { mutableStateOf(old?.phone ?: "") }
    var note by remember { mutableStateOf(old?.note ?: "") }
    var err by remember { mutableStateOf("") }
    var askDelete by remember { mutableStateOf(false) }
    val count = id?.let { pid -> Repo.loans.count { it.personId == pid } } ?: 0

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 18.dp)) {
        PageHeader(if (old == null) "New person" else "Edit person", onBack = nav::back)
        GlassCard {
            GlassField(name, { name = it; err = "" }, "Name", placeholder = "For example Rahim")
            Spacer(Modifier.height(12.dp))
            GlassField(phone, { phone = it }, "Phone (optional)", placeholder = "01XXXXXXXXX", phone = true)
            Spacer(Modifier.height(12.dp))
            GlassField(note, { note = it }, "Note (optional)", placeholder = "Who they are, where they live", singleLine = false)
        }
        if (err.isNotBlank()) SmallNote(err, Modifier.padding(start = 6.dp, top = 10.dp), color = OutColor)
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Save", {
            val n = name.trim()
            when {
                n.isEmpty() -> err = "Please write a name."
                Repo.people.any { it.id != id && it.name.equals(n, ignoreCase = true) } -> err = "$n is already in your book."
                else -> {
                    val p = (old ?: Person(name = n)).copy(name = n, phone = phone.trim(), note = note.trim())
                    Repo.upsertPerson(p)
                    if (old == null) nav.replace(Page.PersonPage(p.id)) else nav.back()
                }
            }
        })
        if (old != null) {
            Spacer(Modifier.height(10.dp))
            GhostButton("Delete person", { askDelete = true }, icon = Icons.Filled.Delete, color = OutColor)
        }
        Spacer(Modifier.height(40.dp))
    }
    if (askDelete && old != null) ConfirmDialog(
        "Delete ${old.name}?",
        if (count > 0) "This also deletes their $count loan" + (if (count == 1) "" else "s") + " and every repayment. It cannot be undone." else "This cannot be undone.",
        "Delete", onDismiss = { askDelete = false }
    ) {
        askDelete = false
        Repo.deletePerson(old.id)
        nav.stack.removeAll { (it is Page.PersonPage && it.id == old.id) || (it is Page.EditPerson && it.id == old.id) }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    GlassDialog(onDismiss) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("Cancel", onDismiss, Modifier.weight(1f))
            GhostButton(confirm, onConfirm, Modifier.weight(1f), color = OutColor)
        }
    }
}
