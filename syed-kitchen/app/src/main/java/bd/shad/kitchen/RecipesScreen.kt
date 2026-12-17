package bd.shad.kitchen

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

fun categoryIcon(cat: String): ImageVector = when (cat) {
    "Rice & Biryani" -> Icons.Filled.RiceBowl
    "Curry" -> Icons.Filled.SoupKitchen
    "Fish" -> Icons.Filled.SetMeal
    "Meat" -> Icons.Filled.KebabDining
    "Vegetables & Dal" -> Icons.Filled.Eco
    "Bhorta" -> Icons.Filled.Spa
    "Snacks" -> Icons.Filled.Fastfood
    "Sweets" -> Icons.Filled.Cake
    "Drinks" -> Icons.Filled.LocalCafe
    "Breakfast" -> Icons.Filled.BreakfastDining
    "World" -> Icons.Filled.Public
    else -> Icons.Filled.Restaurant
}

/** Search text matches the title, category, cuisine or any ingredient. */
fun Recipe.matches(q: String): Boolean {
    val s = q.trim()
    if (s.isEmpty()) return true
    return s.split(Regex("""\s+""")).all { w ->
        title.contains(w, true) || category.contains(w, true) || cuisine.contains(w, true) || ingredients.any { it.contains(w, true) }
    }
}

@Composable
fun RecipesScreen(onOpen: (String) -> Unit, onNew: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("All") }
    // Reading the lists here makes the screen update when a recipe is saved or a favourite changes.
    val all = Repo.allRecipes()
    val shown = all.filter { r ->
        r.matches(query) && when (filter) {
            "All" -> true
            "Favourites" -> Repo.isFavourite(r.id)
            "My recipes" -> !r.builtIn
            else -> r.category == filter
        }
    }
    val pick = remember(all.size) {
        val day = (System.currentTimeMillis() / 86_400_000L).toInt()
        all.filter { it.category !in setOf("Drinks") }.let { if (it.isEmpty()) null else it[day % it.size] }
    }
    val filters = listOf("All", "Favourites", "My recipes") + Categories

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp)) {
        item {
            LargeTitle("Recipes", "SYED Kitchen") { GlassCircleButton(Icons.Filled.Add, "New recipe", onNew) }
            GlassField(query, { query = it }, "", placeholder = "Search recipes or ingredients")
            Spacer(Modifier.height(12.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                filters.forEach { f -> GlassChip(f, f == filter, { filter = f }) }
            }
            Spacer(Modifier.height(14.dp))
        }
        if (query.isBlank() && filter == "All" && pick != null) {
            item { TodayPick(pick) { onOpen(pick.id) }; Spacer(Modifier.height(6.dp)) }
        }
        if (shown.isEmpty()) {
            item {
                when {
                    filter == "Favourites" && query.isBlank() -> EmptyState(Icons.Filled.Favorite, "No favourites yet", "Tap the heart on a recipe to keep it here.")
                    filter == "My recipes" && query.isBlank() -> EmptyState(Icons.Filled.EditNote, "No recipes of your own yet", "Tap + to write one, with a photo if you like.")
                    else -> EmptyState(Icons.Filled.Search, "Nothing found", "Try another word, like an ingredient you have.")
                }
            }
        } else {
            item { SectionLabel(if (query.isBlank()) "${shown.size} recipes" else "${shown.size} found") }
            items(shown, key = { it.id }) { r ->
                RecipeRow(r) { onOpen(r.id) }
                Spacer(Modifier.height(10.dp))
            }
        }
        item { TabBarSpace() }
    }
}

@Composable
private fun TodayPick(r: Recipe, onClick: () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Box(Modifier.fillMaxWidth().clip(shape).background(HeroBrush).clickable(onClick = onClick)) {
        if (r.photo != null) {
            PhotoImage(r.photo, Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.38f)))
        }
        Icon(categoryIcon(r.category), null, tint = Color.White.copy(alpha = 0.16f),
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).size(120.dp))
        Column(Modifier.padding(20.dp)) {
            Text("TODAY'S PICK", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Color.White.copy(alpha = 0.85f))
            Spacer(Modifier.height(6.dp))
            Text(r.title, style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(0.8f))
            if (r.about.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(r.about, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f), maxLines = 2,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.85f))
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroTag(Icons.Filled.Schedule, Fmt.minutes(r.totalMin).ifBlank { "Quick" })
                HeroTag(Icons.Filled.People, "Serves ${r.servings}")
            }
        }
    }
}

@Composable
private fun HeroTag(icon: ImageVector, text: String) {
    Row(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.2f)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = Color.White)
    }
}

@Composable
fun RecipeThumb(r: Recipe, size: androidx.compose.ui.unit.Dp) {
    val shape = RoundedCornerShape(size * 0.28f)
    if (r.photo != null) PhotoImage(r.photo, Modifier.size(size).clip(shape), maxSide = 300)
    else Box(Modifier.size(size).clip(shape).background(if (r.category == "Vegetables & Dal" || r.category == "Bhorta") HerbBrush else AccentBrush),
        contentAlignment = Alignment.Center) {
        Icon(categoryIcon(r.category), null, tint = OnAccent, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
private fun RecipeRow(r: Recipe, onClick: () -> Unit) {
    GlassCard(padding = 12.dp, onClick = onClick, shape = RoundedCornerShape(22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RecipeThumb(r, 62.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(r.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                val bits = listOfNotNull(r.category, Fmt.minutes(r.totalMin).ifBlank { null }, if (r.builtIn) null else "Mine")
                Text(bits.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            if (Repo.isFavourite(r.id)) Icon(Icons.Filled.Favorite, "Favourite", tint = Terracotta, modifier = Modifier.size(20.dp))
        }
    }
}

// ------------------------------------------------------------------ detail

@Composable
fun RecipeDetailScreen(id: String, onBack: () -> Unit, onEdit: (String) -> Unit) {
    val ctx = LocalContext.current
    val r = Repo.mine.firstOrNull { it.id == id } ?: Repo.recipe(id)
    if (r == null) {
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
            PageHeader("Recipe", onBack = onBack)
            EmptyState(Icons.Filled.Restaurant, "This recipe is gone", "It may have been deleted.")
        }
        return
    }
    var people by rememberSaveable(r.id) { mutableIntStateOf(r.servings) }
    val factor = people.toDouble() / r.servings.coerceAtLeast(1)
    val have = remember(r.id) { mutableStateListOf<Int>() }
    val doneSteps = remember(r.id) { mutableStateListOf<Int>() }
    var msg by remember { mutableStateOf("") }
    LaunchedEffect(msg) { if (msg.isNotBlank()) { delay(3500); msg = "" } }
    val fav = Repo.isFavourite(r.id)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            PageHeader(r.category, r.cuisine, onBack = onBack) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassCircleButton(if (fav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        if (fav) "Remove from favourites" else "Add to favourites", { Repo.toggleFavourite(r.id) })
                    GlassCircleButton(Icons.Filled.Share, "Share", {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, r.asText(factor, people))
                        ctx.startActivity(Intent.createChooser(send, "Share recipe"))
                    })
                    GlassCircleButton(Icons.Filled.Edit, "Edit", { onEdit(r.id) })
                }
            }

            // Big picture
            val shape = RoundedCornerShape(26.dp)
            Box(Modifier.fillMaxWidth().height(200.dp).clip(shape).background(HeroBrush)) {
                if (r.photo != null) PhotoImage(r.photo, Modifier.matchParentSize(), maxSide = 1200)
                else Icon(categoryIcon(r.category), null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.align(Alignment.Center).size(84.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text(r.title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            if (r.about.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(r.about, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoTile("Prep", Fmt.minutes(r.prepMin).ifBlank { "–" }, Modifier.weight(1f))
                InfoTile("Cook", Fmt.minutes(r.cookMin).ifBlank { "–" }, Modifier.weight(1f))
                InfoTile("Total", Fmt.minutes(r.totalMin).ifBlank { "–" }, Modifier.weight(1f))
            }

            SectionLabel("Ingredients")
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Servings", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        SmallNote(if (people == r.servings) "As written" else "Amounts changed for $people")
                    }
                    Stepper(people, { people = it })
                }
                Spacer(Modifier.height(8.dp))
                SoftDivider()
                Spacer(Modifier.height(4.dp))
                r.ingredients.forEachIndexed { i, line ->
                    if (Ingredients.isHeader(line)) {
                        Text(Ingredients.parse(line).rest.uppercase(), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                    } else {
                        val ticked = i in have
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .clickable { if (ticked) have.remove(i) else have.add(i) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            TickCircle(ticked)
                            Spacer(Modifier.width(12.dp))
                            Text(Ingredients.scale(line, factor), style = MaterialTheme.typography.bodyLarge,
                                color = if (ticked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                textDecoration = if (ticked) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                SmallNote("Tick what you already have. The rest can go to your shopping list.")
                Spacer(Modifier.height(10.dp))
                GhostButton("Add to shopping list", {
                    val need = r.ingredients.withIndex().filter { (i, l) -> i !in have && !Ingredients.isHeader(l) }.map { Ingredients.scale(it.value, factor) }
                    val before = Repo.shopping.size
                    Repo.addShopping(need, r.title)
                    val added = Repo.shopping.size - before
                    msg = if (added > 0) "Added $added items to your shopping list." else "These are already on your shopping list."
                }, icon = Icons.Filled.ShoppingCart)
            }

            if (r.steps.isNotEmpty()) {
                SectionLabel("Steps")
                GlassCard {
                    r.steps.forEachIndexed { i, s ->
                        val done = i in doneSteps
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Box(Modifier.size(30.dp).clip(CircleShape)
                                .background(if (done) HerbBrush else AccentBrush)
                                .clickable { if (done) doneSteps.remove(i) else doneSteps.add(i) }
                                .semantics { contentDescription = "Step ${i + 1}" + if (done) ", done" else "" },
                                contentAlignment = Alignment.Center) {
                                if (done) Icon(Icons.Filled.Check, null, tint = OnAccent, modifier = Modifier.size(17.dp))
                                else Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = OnAccent)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s, style = MaterialTheme.typography.bodyLarge,
                                    color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                                val mins = Ingredients.minutesIn(s)
                                if (mins != null && !done) {
                                    Spacer(Modifier.height(8.dp))
                                    TimerChip(mins) {
                                        Timers.start(ctx, "${r.title}, step ${i + 1}", mins * 60_000L)
                                        msg = "Timer started: ${Fmt.minutes(mins)}. See the Timers tab."
                                    }
                                }
                            }
                        }
                        if (i < r.steps.lastIndex) SoftDivider(Modifier.padding(start = 42.dp))
                    }
                }
            }

            if (r.notes.isNotBlank()) {
                SectionLabel("Notes")
                GlassCard { Text(r.notes, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface) }
            }
            Spacer(Modifier.height(90.dp))
        }
        if (msg.isNotBlank()) {
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp)) { Toast(msg) }
        }
    }
}

@Composable
fun Toast(text: String) {
    val shape = RoundedCornerShape(18.dp)
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Color.White,
        modifier = Modifier.clip(shape).background(Color(0xEE2A1A12)).padding(horizontal = 16.dp, vertical = 12.dp))
}

@Composable
private fun InfoTile(label: String, value: String, modifier: Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.clip(shape).background(Glass.fill()).border(1.dp, Glass.edge(), shape).padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
    }
}

@Composable
fun TickCircle(on: Boolean) {
    if (on) Box(Modifier.size(24.dp).clip(CircleShape).background(HerbBrush), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Check, null, tint = OnAccent, modifier = Modifier.size(16.dp))
    } else Box(Modifier.size(24.dp).clip(CircleShape).border(2.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), CircleShape))
}

@Composable
private fun TimerChip(mins: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(Modifier.clip(shape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)).clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Timer, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Start ${Fmt.minutes(mins)} timer", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}
