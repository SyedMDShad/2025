package bd.shad.kitchen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Write a new recipe or change one. id == null means a new recipe.
 * onDone gets the saved recipe's id, or null when the recipe was deleted or nothing was saved.
 */
@Composable
fun RecipeEditScreen(id: String?, onDone: (saved: String?, deleted: Boolean) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val orig = remember(id) { id?.let { Repo.mine.firstOrNull { r -> r.id == it } ?: Repo.recipe(it) } }

    var title by rememberSaveable { mutableStateOf(orig?.title ?: "") }
    var category by rememberSaveable { mutableStateOf(orig?.category ?: "Curry") }
    var cuisine by rememberSaveable { mutableIntStateOf(Cuisines.indexOf(orig?.cuisine ?: "Bangladeshi").coerceAtLeast(0)) }
    var servings by rememberSaveable { mutableIntStateOf(orig?.servings ?: 4) }
    var prep by rememberSaveable { mutableStateOf(orig?.prepMin?.takeIf { it > 0 }?.toString() ?: "") }
    var cook by rememberSaveable { mutableStateOf(orig?.cookMin?.takeIf { it > 0 }?.toString() ?: "") }
    var about by rememberSaveable { mutableStateOf(orig?.about ?: "") }
    var ingredients by rememberSaveable { mutableStateOf(orig?.ingredients?.joinToString("\n") ?: "") }
    var steps by rememberSaveable { mutableStateOf(orig?.steps?.joinToString("\n") ?: "") }
    var notes by rememberSaveable { mutableStateOf(orig?.notes ?: "") }
    var photo by rememberSaveable { mutableStateOf(orig?.photo) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var askDelete by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val name = withContext(Dispatchers.IO) { Photos.import(ctx, uri) }
            busy = false
            if (name != null) photo = name else error = "Could not use that photo. Try another one."
        }
    }

    fun save() {
        if (title.isBlank()) { error = "Give the recipe a name first."; return }
        val base = orig ?: Recipe(id = newId(), title = "", category = category)
        val r = base.copy(
            title = title.trim(), category = category, cuisine = Cuisines[cuisine], servings = servings,
            prepMin = prep.filter { it.isDigit() }.take(4).toIntOrNull() ?: 0,
            cookMin = cook.filter { it.isDigit() }.take(4).toIntOrNull() ?: 0,
            about = about.trim(),
            ingredients = ingredients.lines().map { it.trim().removePrefix("•").removePrefix("-").trim() }.filter { it.isNotEmpty() },
            steps = steps.lines().map { it.trim().replace(Regex("""^\d+[.)]\s*"""), "") }.filter { it.isNotEmpty() },
            notes = notes.trim(), photo = photo
        )
        val saved = Repo.saveRecipe(r)
        onDone(saved.id, false)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).imePadding()) {
        PageHeader(if (orig == null) "New recipe" else "Edit recipe",
            if (orig?.builtIn == true) "Your changes are saved as your own copy" else "", onBack = { onDone(null, false) })

        // Photo
        val shape = RoundedCornerShape(24.dp)
        Box(Modifier.fillMaxWidth().height(170.dp).clip(shape).background(HeroBrush)
            .clickable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            contentAlignment = Alignment.Center) {
            val p = photo
            if (p != null) PhotoImage(p, Modifier.matchParentSize(), maxSide = 1000)
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = if (p != null) 0.35f else 0f)).padding(10.dp)) {
                Icon(Icons.Filled.AddAPhoto, null, tint = Color.White, modifier = Modifier.size(34.dp))
                Text(when { busy -> "Adding photo…"; p != null -> "Change photo"; else -> "Add a photo" },
                    style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
        }
        if (photo != null) {
            Spacer(Modifier.height(8.dp))
            GhostButton("Remove photo", { photo = null }, icon = Icons.Filled.HideImage)
        }

        Spacer(Modifier.height(16.dp))
        GlassField(title, { title = it }, "Name", placeholder = "e.g. Ammu's chicken curry")
        Spacer(Modifier.height(12.dp))
        GlassField(about, { about = it }, "Short description", placeholder = "Optional", singleLine = false, minLines = 2)

        SectionLabel("Kind")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Categories.forEach { c -> GlassChip(c, c == category, { category = c }) }
        }
        Spacer(Modifier.height(10.dp))
        Segmented(Cuisines, cuisine, { cuisine = it })

        SectionLabel("Time and servings")
        GlassCard {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassField(prep, { prep = it.filter { c -> c.isDigit() }.take(4) }, "Prep", Modifier.weight(1f), "0", number = true, suffix = "min")
                GlassField(cook, { cook = it.filter { c -> c.isDigit() }.take(4) }, "Cooking", Modifier.weight(1f), "0", number = true, suffix = "min")
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Serves", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Stepper(servings, { servings = it })
            }
        }

        SectionLabel("Ingredients")
        GlassField(ingredients, { ingredients = it }, "", placeholder = "One per line, e.g.\n500 g chicken\n2 onions, sliced\n1 tsp turmeric",
            singleLine = false, minLines = 6)
        SmallNote("Start a line with the amount (like 1 1/2 cups) so it can change with the servings. A line ending with : is a heading.",
            Modifier.padding(start = 6.dp, top = 6.dp))

        SectionLabel("Steps")
        GlassField(steps, { steps = it }, "", placeholder = "One step per line", singleLine = false, minLines = 6)
        SmallNote("Mention a time (like 10 minutes) and a timer button appears on that step.", Modifier.padding(start = 6.dp, top = 6.dp))

        SectionLabel("Notes")
        GlassField(notes, { notes = it }, "", placeholder = "Tips, who likes it, where it came from", singleLine = false, minLines = 3)

        if (error.isNotBlank()) SmallNote(error, Modifier.padding(top = 12.dp, start = 6.dp), color = HaramColor)
        Spacer(Modifier.height(20.dp))
        PrimaryButton("Save recipe", { save() }, enabled = !busy, icon = Icons.Filled.Check)
        if (orig != null) {
            Spacer(Modifier.height(10.dp))
            GhostButton("Delete recipe", { askDelete = true }, icon = Icons.Filled.Delete, color = HaramColor)
        }
        Spacer(Modifier.height(48.dp))
    }

    if (askDelete && orig != null) {
        GlassDialog(onDismiss = { askDelete = false }) {
            Text("Delete this recipe?", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            SmallNote(when {
                orig.builtIn -> "It comes with the app, so you can bring it back later in Settings."
                orig.baseId != null -> "Your changes are deleted and the original recipe comes back."
                else -> "This can't be undone."
            })
            Spacer(Modifier.height(18.dp))
            PrimaryButton("Delete", { askDelete = false; Repo.deleteRecipe(orig); onDone(null, true) })
            Spacer(Modifier.height(8.dp))
            GhostButton("Keep it", { askDelete = false })
        }
    }
}
