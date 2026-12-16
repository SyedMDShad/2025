package bd.shad.loanbook

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HomeScreen(nav: Nav, onSeeAll: () -> Unit) {
    val today = LedgerClock.today()
    val loans = Repo.loans.toList()
    val t = Ledger.totals(loans, today)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle("Loan Book", subtitle = Fmt.date(today))

        // Hero: what you will get back and what you have to pay.
        val shape = RoundedCornerShape(28.dp)
        Column(Modifier.fillMaxWidth().clip(shape).background(HeroBrush).border(1.dp, Glass.edge(), shape).padding(22.dp)) {
            Text("THEY OWE YOU", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = CopperLight)
            Text(Fmt.tk(t.owedToMe), style = MaterialTheme.typography.headlineLarge, color = Color.White, maxLines = 1)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("YOU OWE", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Color.White.copy(alpha = 0.6f))
                    Text(Fmt.tk(t.iOwe), style = MaterialTheme.typography.titleLarge, color = Color(0xFFFFB8A8), maxLines = 1)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text("OVERALL", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Color.White.copy(alpha = 0.6f))
                    Text(
                        when { t.net > 0 -> "+" + Fmt.tk(t.net); t.net < 0 -> "-" + Fmt.tk(-t.net); else -> "All square" },
                        style = MaterialTheme.typography.titleLarge, color = if (t.net >= 0) Color(0xFF9FE3D0) else Color(0xFFFFB8A8), maxLines = 1
                    )
                }
            }
            val total = t.owedToMe + t.iOwe
            if (total > 0) {
                Spacer(Modifier.height(16.dp))
                LinearProgressIndicator(progress = { t.owedToMe.toFloat() / total }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = Copper, trackColor = Color(0xFFFFB8A8).copy(alpha = 0.35f), drawStopIndicator = {}, gapSize = 0.dp)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "${t.openLoans} open loan" + (if (t.openLoans == 1) "" else "s") + if (t.overdue > 0) "  ·  ${t.overdue} late" else "",
                style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f)
            )
        }

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickAdd("I gave money", "They owe me", Icons.AutoMirrored.Filled.CallMade, InColor, Modifier.weight(1f)) {
                nav.open(Page.EditLoan(null, kind = Kind.LENT))
            }
            QuickAdd("I took money", "I owe them", Icons.AutoMirrored.Filled.CallReceived, OutColor, Modifier.weight(1f)) {
                nav.open(Page.EditLoan(null, kind = Kind.BORROWED))
            }
        }

        if (loans.isEmpty()) {
            Spacer(Modifier.height(18.dp))
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bubble(Icons.AutoMirrored.Filled.MenuBook, size = 46.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("Your book is empty", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        SmallNote("Add money you gave or took. Everything stays on this phone, and stays after updates.")
                    }
                }
            }
        }

        val soon = Ledger.dueSoon(loans, today, 7)
        if (soon.isNotEmpty()) {
            SectionLabel("Due soon and late")
            GlassCard(padding = 6.dp) {
                soon.take(6).forEachIndexed { i, l ->
                    if (i > 0) SoftDivider(Modifier.padding(horizontal = 12.dp))
                    LoanRow(l, today, showPerson = true) { nav.open(Page.LoanPage(l.id)) }
                }
            }
        }

        val recent = loans.sortedByDescending { maxOf(it.created, it.payments.maxOfOrNull { p -> p.created } ?: 0L) }.take(5)
        if (recent.isNotEmpty()) {
            SectionLabel("Recent") {
                Text("See all", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onSeeAll).padding(6.dp))
            }
            GlassCard(padding = 6.dp) {
                recent.forEachIndexed { i, l ->
                    if (i > 0) SoftDivider(Modifier.padding(horizontal = 12.dp))
                    LoanRow(l, today, showPerson = true) { nav.open(Page.LoanPage(l.id)) }
                }
            }
        }
        TabBarSpace()
    }
}

@Composable
private fun QuickAdd(title: String, sub: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    GlassCard(modifier, padding = 14.dp, strong = true, onClick = onClick) {
        Bubble(icon, size = 36.dp, tint = tint)
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** One loan in a list: who, when it is due, and what is left. */
@Composable
fun LoanRow(l: Loan, today: Long, showPerson: Boolean, onClick: () -> Unit) {
    val person = Repo.person(l.personId)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showPerson) Avatar(person?.name ?: "?", size = 42.dp)
        else Bubble(if (l.kind == Kind.LENT) Icons.AutoMirrored.Filled.CallMade else Icons.AutoMirrored.Filled.CallReceived, size = 42.dp,
            tint = if (l.kind == Kind.LENT) InColor else OutColor)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            val head = if (showPerson) (person?.name ?: "Unknown") else (if (l.kind == Kind.LENT) "You gave " else "You took ") + Fmt.tk(l.amount)
            Text(head, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = buildString {
                append(if (showPerson) (if (l.kind == Kind.LENT) "You gave" else "You took") else Fmt.shortDate(l.day, today))
                if (showPerson) append(" · " + Fmt.shortDate(l.day, today))
                if (l.note.isNotBlank()) append(" · " + l.note)
            }
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            when {
                l.settled -> StatusPill("Settled", MaterialTheme.colorScheme.onSurfaceVariant)
                l.due != null -> StatusPill(Fmt.dueText(l.due, today), if (l.due < today) OutColor else if (l.due - today <= 3) CopperDeep else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(Fmt.tk(if (l.settled) l.amount else l.left), style = MaterialTheme.typography.titleMedium,
                color = if (l.settled) MaterialTheme.colorScheme.onSurfaceVariant else if (l.kind == Kind.LENT) InColor else OutColor, maxLines = 1)
            Text(if (l.settled) "paid back" else "left", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun StatusPill(text: String, color: Color) {
    Box(Modifier.padding(top = 4.dp).clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.13f)).padding(horizontal = 8.dp, vertical = 2.dp)) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
    }
}
