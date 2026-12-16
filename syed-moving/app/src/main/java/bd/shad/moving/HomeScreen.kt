package bd.shad.moving

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HomeScreen(nav: Nav, onTab: (Tab) -> Unit) {
    val move = Repo.current()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        if (move == null) {
            LargeTitle("SYED Moving", "Plan every move")
            EmptyState(Icons.Filled.LocalShipping, "Plan your first move",
                "Add where you are moving from and to, and the day. You get a ready-made checklist of ${Checklist.count()} things to do, a box list, costs and contacts.") {
                PrimaryButton("New move", { nav.open(Page.EditMove(null)) }, icon = Icons.Filled.Add)
            }
            TabBarSpace()
            return@Column
        }
        val today = Clock.today()
        val p = Plan.progress(move, Repo.tasks, Repo.boxes, Repo.expenses, today)
        LargeTitle(move.name, "Your move") {
            GlassCircleButton(Icons.Filled.Search, "Search", { nav.open(Page.Search) })
            Spacer(Modifier.width(8.dp))
            GlassCircleButton(Icons.Filled.SwapHoriz, "All moves", { nav.open(Page.Moves) })
        }

        // The hero card: countdown and route.
        val shape = RoundedCornerShape(28.dp)
        Column(Modifier.fillMaxWidth().clip(shape).background(HeroBrush).border(1.dp, Glass.edge(), shape)
            .clickable { nav.open(Page.EditMove(move.id)) }.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.LocalShipping, null, tint = Lemon, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (move.done) "MOVE FINISHED" else "MOVING DAY", color = Lemon, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
            }
            Spacer(Modifier.height(10.dp))
            val left = move.daysLeft(today)
            Text(when { move.done -> "All done"; left == null -> "Pick a moving day"; else -> Fmt.countdown(left) },
                color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold, lineHeight = 38.sp)
            if (move.day != null) Text(Fmt.longDate(move.day), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodyMedium)
            if (move.from.isNotBlank() || move.to.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("FROM", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelMedium)
                        Text(move.from.ifBlank { "-" }, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Lemon, modifier = Modifier.padding(horizontal = 10.dp).size(22.dp))
                    Column(Modifier.weight(1f)) {
                        Text("TO", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelMedium)
                        Text(move.to.ifBlank { "-" }, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        GlassCard(padding = 16.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                ProgressRing(p.taskShare, "${(p.taskShare * 100).toInt()}%", "${p.tasksDone} of ${p.tasksTotal}\ntasks done",
                    Modifier.weight(1f).clickable { onTab(Tab.TASKS) })
                ProgressRing(p.packShare, "${p.boxesPacked}/${p.boxes}", "boxes\npacked",
                    Modifier.weight(1f).clickable { onTab(Tab.BOXES) }, color = if (isDark()) Color(0xFFB9BCF0) else LemonDeep)
                ProgressRing(if (p.budget > 0) p.budgetShare else 0f, if (p.budget > 0) "${(p.budgetShare * 100).toInt()}%" else "Tk",
                    "${Fmt.tk(p.spent)}\nspent", Modifier.weight(1f).clickable { onTab(Tab.MONEY) },
                    color = if (p.budget > 0 && p.spent > p.budget) DangerColor else DoneColor)
            }
            if (p.tasksLate > 0) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, null, tint = DangerColor, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${p.tasksLate} tasks are late", color = DangerColor, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                }
            }
        }

        SectionLabel("Up next") { Text("See all", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.clickable { onTab(Tab.TASKS) }.padding(4.dp)) }
        val next = Plan.nextTasks(move, Repo.tasks, 5)
        if (next.isEmpty()) {
            GlassCard { SmallNote(if (p.tasksTotal == 0) "No tasks yet. Add your own on the Checklist tab." else "Every task is done. Well done!") }
        } else GlassCard(padding = 8.dp) {
            next.forEachIndexed { i, t ->
                if (i > 0) SoftDivider(Modifier.padding(start = 52.dp))
                TaskRow(t, move, today, onOpen = { nav.open(Page.EditTask(t.id)) })
            }
        }

        SectionLabel("Quick add")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickTile(Icons.Filled.AddTask, "Task", Modifier.weight(1f)) { nav.open(Page.EditTask(null)) }
            QuickTile(Icons.Filled.Inventory2, "Box", Modifier.weight(1f)) { nav.open(Page.EditBox(null)) }
            QuickTile(Icons.Filled.Payments, "Cost", Modifier.weight(1f)) { nav.open(Page.EditExpense(null)) }
            QuickTile(Icons.Filled.Contacts, "Contact", Modifier.weight(1f)) { nav.open(Page.Contacts) }
        }
        if (p.boxes > 0) {
            SectionLabel("Boxes")
            GlassCard(onClick = { onTab(Tab.BOXES) }) {
                StatLine("Packed", p.boxesPacked, p.boxes)
                Spacer(Modifier.height(10.dp))
                StatLine("On the truck or delivered", p.boxesLoaded, p.boxes)
                Spacer(Modifier.height(10.dp))
                StatLine("Unpacked", p.boxesUnpacked, p.boxes)
                if (p.fragile > 0) { Spacer(Modifier.height(10.dp)); SmallNote("${p.fragile} fragile boxes", color = FragileColor) }
            }
        }
        TabBarSpace()
    }
}

@Composable
private fun StatLine(label: String, n: Int, total: Int) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Text("$n / $total", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
    }
    Spacer(Modifier.height(5.dp))
    Bar(if (total == 0) 0f else n.toFloat() / total)
}

@Composable
fun QuickTile(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    GlassCard(modifier.semantics { contentDescription = "Add $label" }, padding = 12.dp, onClick = onClick) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Bubble(icon, size = 40.dp)
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        }
    }
}
