package bd.shad.gold

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Hexagon
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RatesScreen(onRefresh: () -> Unit, onOpenCalc: () -> Unit) {
    var gram by remember { mutableStateOf(Prefs.unitGram) }
    val rates = Repo.active
    val local = rates?.isLocal == true
    val spot = Repo.spot
    fun shown(v: Double?) = v?.let { if (gram) it / Units.GRAM_PER_VORI else it }
    val unit = if (gram) "per gram" else "per vori"
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    // The turning wheel is only for a pull by hand. Any other check runs quietly behind the saved rate.
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(Repo.refreshing) { if (!Repo.refreshing) pulled = false }
    LaunchedEffect(Unit) { Repo.loadDays() }

    PullToRefreshBox(isRefreshing = pulled && Repo.refreshing, onRefresh = { pulled = true; onRefresh() }, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            LargeTitle("Gold Update", "Bangladesh") {
                GlassCircleButton(Icons.Filled.Refresh, "Refresh prices", onRefresh)
            }
            Segmented(listOf("Per vori", "Per gram"), if (gram) 1 else 0, { gram = it == 1; Prefs.unitGram = gram })
            Spacer(Modifier.height(14.dp))

            HeroCard(rates, shown(rates?.price(Metal.GOLD, Grade.K22)), unit, if (local) Repo.change(Metal.GOLD, Grade.K22)?.let { shown(it) } else null)

            if (Repo.status.isNotBlank() && !Repo.refreshing) {
                Spacer(Modifier.height(12.dp))
                GlassCard(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Info, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        SmallNote(Repo.status, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            if (rates == null && !Repo.refreshing) {
                Spacer(Modifier.height(14.dp))
                GhostButton("Try again", onRefresh, icon = Icons.Filled.Refresh)
            }

            SectionLabel("Gold") {
                if (rates != null && !local) Text("Estimate, not a BAJUS rate", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            GlassCard(padding = 6.dp) {
                listOf(Grade.K21, Grade.K18, Grade.TRAD).forEachIndexed { i, g ->
                    if (i > 0) SoftDivider(Modifier.padding(horizontal = 12.dp))
                    PriceRow(g.label + " gold", shown(rates?.price(Metal.GOLD, g)), unit, if (local) Repo.change(Metal.GOLD, g)?.let { shown(it) } else null, silver = false)
                }
            }

            val silverSet = if (rates?.silver?.isNotEmpty() == true) rates else spot?.toRateSet()
            val silverLocal = silverSet?.isLocal == true
            SectionLabel("Silver") {
                if (silverSet != null && !silverLocal) Text("Estimate, not a BAJUS rate", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            GlassCard(padding = 6.dp) {
                Grade.entries.forEachIndexed { i, g ->
                    if (i > 0) SoftDivider(Modifier.padding(horizontal = 12.dp))
                    PriceRow(g.label + " silver", shown(silverSet?.price(Metal.SILVER, g)), unit,
                        if (silverLocal) Repo.change(Metal.SILVER, g)?.let { shown(it) } else null, silver = true)
                }
            }

            if (spot != null) {
                SectionLabel("World market")
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Bubble(Icons.Filled.Public, size = 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("International spot price", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            SmallNote("For ${Day.pretty(spot.day)}")
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    if (spot.xauUsd > 0) InfoLine("Gold, 1 ounce", Fmt.usd(spot.xauUsd))
                    if (spot.xagUsd > 0) InfoLine("Silver, 1 ounce", Fmt.usd(spot.xagUsd))
                    if (spot.usdBdt > 0) InfoLine("1 US dollar", "Tk " + Fmt.num(spot.usdBdt, 2))
                    InfoLine("22K gold at world price", Fmt.tk(shown(spot.perVori(Metal.GOLD, Grade.K22))) + " " + unit.removePrefix("per ").let { "/ $it" })
                    val b = Repo.bajus?.price(Metal.GOLD, Grade.K22)
                    if (b != null) {
                        val diff = (b / spot.perVori(Metal.GOLD, Grade.K22) - 1) * 100
                        InfoLine("BAJUS compared to world", Fmt.pct(diff))
                    }
                    Spacer(Modifier.height(6.dp))
                    SmallNote("World price has no local premium, making charge or VAT, so shops in Bangladesh charge more.")
                }
            }

            Spacer(Modifier.height(16.dp))
            GhostButton("Work out a jewellery price", onOpenCalc, icon = Icons.Filled.Calculate)
            Spacer(Modifier.height(14.dp))
            SmallNote("BAJUS rates come from GoldR.org. World prices: free currency-api. Prices can change at any time; check with your shop before you buy.",
                Modifier.padding(horizontal = 6.dp))
            Spacer(Modifier.height(10.dp))
            GhostButton("Source: GoldR.org", { runCatching { uri.openUri(GoldR.HOME) } }, icon = Icons.Filled.Public)
            TabBarSpace()
        }
    }
}

@Composable
private fun HeroCard(rates: RateSet?, price: Double?, unit: String, change: Double?) {
    val shape = RoundedCornerShape(28.dp)
    val goldText = TextStyle(brush = AccentBrushH, fontSize = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(HeroBrush)
            .border(1.dp, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Gilt.copy(alpha = 0.55f), Bronze.copy(alpha = 0.15f))), shape)
            .padding(22.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("22 KARAT GOLD", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp), color = Gilt)
            Spacer(Modifier.weight(1f))
            val src = when { rates == null -> ""; rates.isLocal -> if (rates.fresh()) "BAJUS" else "OLD RATE"; else -> "ESTIMATE" }
            if (src.isNotBlank()) Box(Modifier.clip(RoundedCornerShape(50)).background(Gilt.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp)) {
                Text(src, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Gilt)
            }
        }
        Spacer(Modifier.height(14.dp))
        if (price == null) {
            Text(if (Repo.refreshing) "Getting the rate…" else "No price yet", style = goldText.copy(fontSize = 26.sp))
        } else Text(Fmt.tk(price), style = goldText)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(unit, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f))
            Spacer(Modifier.width(10.dp))
            ChangeTag(change, onDark = true)
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.1f)))
        Spacer(Modifier.height(12.dp))
        val line1 = when {
            rates == null -> "Pull down to get today's price."
            rates.fresh() -> "BAJUS rate, ${Day.time(rates.fetchedAt)}" + (Repo.since(Grade.K22)?.let { ". Unchanged since ${Day.pretty(it.second)}." } ?: "")
            rates.isLocal -> "Old BAJUS rate from ${Day.time(rates.fetchedAt)}. Today's rate may be different."
            else -> "This is not the BAJUS rate. It is an estimate: the world price plus the usual Bangladesh difference."
        }
        Text(line1, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.78f))
        if (Repo.lastCheck > 0) Text(if (Repo.refreshing) "Looking for a new rate…" else "Last check ${Day.time(Repo.lastCheck)}",
            style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.5f))
    }
}

@Composable
private fun PriceRow(label: String, price: Double?, unit: String, change: Double?, silver: Boolean) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Bubble(if (silver) Icons.Outlined.Circle else Icons.Outlined.Hexagon, size = 34.dp, silver = silver)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (change != null) ChangeTag(change, Modifier.padding(top = 3.dp))
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(Fmt.tk(price), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(unit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
    }
}
