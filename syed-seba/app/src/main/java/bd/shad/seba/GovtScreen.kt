package bd.shad.seba

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

fun categoryIcon(c: String): ImageVector = when (c) {
    "Identity" -> Icons.Filled.Badge
    "Land" -> Icons.Filled.Landscape
    "Travel" -> Icons.Filled.Flight
    "Vehicle" -> Icons.Filled.DirectionsCar
    "Tax" -> Icons.Filled.Receipt
    "Legal" -> Icons.Filled.Gavel
    else -> Icons.Filled.AccountBalance
}

@Composable
fun GovtScreen(data: SebaData, pad: PaddingValues, settingsBadge: Boolean, onSettings: () -> Unit) {
    var openId by rememberSaveable { mutableStateOf("") }
    val open = data.services.firstOrNull { it.id == openId }
    if (open != null) {
        BackHandler { openId = "" }
        ServiceDetail(open, pad) { openId = "" }
    } else {
        ServiceList(data, pad, settingsBadge, onSettings) { openId = it }
    }
}

@Composable
private fun ServiceList(data: SebaData, pad: PaddingValues, badge: Boolean, onSettings: () -> Unit, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    var q by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf("All") }
    val cats = listOf("All") + data.services.map { it.category }.distinct()
    val list = data.services.filter { s ->
        (cat == "All" || s.category == cat) &&
            (q.isBlank() || s.title.contains(q.trim(), true) || s.description.contains(q.trim(), true) || s.category.contains(q.trim(), true))
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item {
            LargeTitle("Services", "Government", Modifier.padding(horizontal = 20.dp)) {
                GlassCircleButton(Icons.Filled.Settings, "Settings", onSettings, badge = badge)
            }
            GlassSearch(q, { q = it }, "NID, passport, land, tax…", Modifier.padding(horizontal = 20.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(cats) { c -> GlassChip(c, cat == c) { cat = c } }
            }
        }
        if (list.isEmpty()) item { EmptyState("No service found", "Try another word, like passport or land.", Modifier.padding(horizontal = 20.dp)) }
        items(list, key = { it.id }) { s ->
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) {
                GlassCard(padding = 16.dp, onClick = { onOpen(s.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Bubble(categoryIcon(s.category))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.category.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(s.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(s.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (cat == "All" && q.isBlank() && data.helplines.isNotEmpty()) item {
            SectionLabel("Helplines", Modifier.padding(horizontal = 20.dp))
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                data.helplines.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                        row.forEach { h ->
                            GlassCard(Modifier.weight(1f).fillMaxHeight(), padding = 14.dp, onClick = { dial(ctx, h.number) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(h.number, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                                    Icon(Icons.Filled.Call, "Call ${h.number}", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                }
                                Text(h.purpose, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            SmallNote("Tapping a number opens your dialer. Nothing is called until you press call.", Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp))
        }
    }
}

@Composable
private fun ServiceDetail(s: Service, pad: PaddingValues, onBack: () -> Unit) {
    val ctx = LocalContext.current
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = pad) {
        item {
            PageHeader(s.title, s.category, onBack)
            GlassCard(strong = true, padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bubble(categoryIcon(s.category), size = 52.dp)
                    Spacer(Modifier.width(14.dp))
                    Text(s.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                }
                if (s.url.isNotBlank() || s.helpline.isNotBlank()) Spacer(Modifier.height(16.dp))
                if (s.url.isNotBlank()) PrimaryButton("Open official website", { openUrl(ctx, s.url) }, icon = Icons.Filled.Language)
                if (s.helpline.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    val shape = RoundedCornerShape(18.dp)
                    Row(Modifier.fillMaxWidth().height(52.dp).clip(shape).background(Glass.fill()).border(1.dp, Glass.edge(), shape)
                        .clickable { dial(ctx, s.helpline) }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Call, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Call ${s.helpline}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (s.steps.isNotEmpty()) {
                SectionLabel("Steps")
                GlassCard(padding = 16.dp) {
                    s.steps.forEachIndexed { i, t ->
                        Row(Modifier.padding(vertical = 6.dp)) {
                            Box(Modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)),
                                contentAlignment = Alignment.Center) {
                                Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(t, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 3.dp))
                        }
                    }
                }
            }
            if (s.documents.isNotEmpty()) {
                SectionLabel("Papers you need")
                GlassCard(padding = 16.dp) {
                    s.documents.forEach { d ->
                        Row(Modifier.padding(vertical = 5.dp)) {
                            Icon(Icons.Filled.Description, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(d, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
            if (s.fees.isNotEmpty()) {
                SectionLabel("Fees")
                GlassCard(padding = 16.dp) {
                    s.fees.forEachIndexed { i, f ->
                        if (i > 0) SoftDivider(Modifier.padding(vertical = 8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(f.item, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(12.dp))
                            Text(if (f.tk.firstOrNull()?.isDigit() == true) "Tk ${f.tk}" else f.tk,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
            SmallNote("Source: ${s.source}. Fees and steps can change, so check the official website before you pay.",
                Modifier.padding(horizontal = 4.dp, vertical = 14.dp))
        }
    }
}
