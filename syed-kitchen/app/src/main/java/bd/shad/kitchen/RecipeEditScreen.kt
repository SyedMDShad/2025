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

    var title by rememberSaveable { mutableStateOf(orig?.let { L.title(it) } ?: "") }
    var category by rememberSaveable { mutableStateOf(orig?.category ?: "Curry") }
    var cuisine by rememberSaveable { mutableIntStateOf(Cuisines.indexOf(orig?.cuisine ?: "Bangladeshi").coerceAtLeast(0)) }
    var servings by rememberSaveable { mutableIntStateOf(orig?.servings ?: 4) }
    var prep by rememberSaveable { mutableStateOf(orig?.prepMin?.takeIf { it > 0 }?.toString() ?: "") }
    var cook by rememberSaveable { mutableStateOf(orig?.cookMin?.takeIf { it > 0 }?.toString() ?: "") }
    var about by rememberSaveable { mutableStateOf(orig?.let { L.about(it) } ?: "") }
    var ingredients by rememberSaveable { mutableStateOf(orig?.let { L.ingredients(it) }?.joinToString("\n") ?: "") }
    var steps by rememberSaveable { mutableStateOf(orig?.let { L.steps(it) }?.joinToString("\n") ?: "") }
    var notes by rememberSaveable { mutableStateOf(orig?.let { L.notes(it) } ?: "") }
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
            if (name != null) photo = name else error = L.t("Could not use that photo. Try another one.", "ছবিটি নেওয়া গেল না। অন্য ছবি দিন।")
        }
    }

    fun save() {
        if (title.isBlank()) { error = L.t("Give the recipe a name first.", "আগে রেসিপির একটা নাম দিন।"); return }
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
        PageHeader(if (orig == null) L.t("New recipe", "নতুন রেসিপি") else L.t("Edit recipe", "রেসিপি এডিট"),
            if (orig?.builtIn == true) L.t("Your changes are saved as your own copy", "আপনার বদলগুলো নিজের কপি হিসেবে রাখা হবে") else "", onBack = { onDone(null, false) })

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
                Text(when { busy -> L.t("Adding photo…", "ছবি যোগ হচ্ছে…"); p != null -> L.t("Change photo", "ছবি বদলান"); else -> L.t("Add a photo", "ছবি দিন") },
                    style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
        }
        if (photo != null) {
            Spacer(Modifier.height(8.dp))
            GhostButton(L.t("Remove photo", "ছবি সরান"), { photo = null }, icon = Icons.Filled.HideImage)
        }

        Spacer(Modifier.height(16.dp))
        GlassField(title, { title = it }, L.t("Name", "নাম"), placeholder = L.t("e.g. Ammu's chicken curry", "যেমন: আম্মুর মুরগির তরকারি"))
        Spacer(Modifier.height(12.dp))
        GlassField(about, { about = it }, L.t("Short description", "ছোট বিবরণ"), placeholder = L.t("Optional", "ইচ্ছা হলে"), singleLine = false, minLines = 2)

        SectionLabel(L.t("Kind", "ধরন"))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Categories.forEach { c -> GlassChip(L.cat(c), c == category, { category = c }) }
        }
        Spacer(Modifier.height(10.dp))
        Segmented(Cuisines.map { L.cat(it) }, cuisine, { cuisine = it })

        SectionLabel(L.t("Time and servings", "সময় ও কতজনের"))
        GlassCard {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassField(prep, { prep = it.filter { c -> c.isDigit() }.take(4) }, L.t("Prep", "প্রস্তুতি"), Modifier.weight(1f), "0", number = true, suffix = "min")
                GlassField(cook, { cook = it.filter { c -> c.isDigit() }.take(4) }, L.t("Cooking", "রান্না"), Modifier.weight(1f), "0", number = true, suffix = "min")
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(L.t("Serves", "কতজনের"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Stepper(servings, { servings = it })
            }
        }

        SectionLabel(L.t("Ingredients", "উপকরণ"))
        GlassField(ingredients, { ingredients = it }, "", placeholder = "One per line, e.g.\n500 g chicken\n2 onions, sliced\n1 tsp turmeric",
            singleLine = false, minLines = 6)
        SmallNote(L.t("Start a line with the amount (like 1 1/2 cups) so it can change with the servings. A line ending with : is a heading.", "প্রতি লাইনের শুরুতে পরিমাণ লিখুন (যেমন 1 1/2 কাপ), তাহলে কতজনের বদলালে পরিমাণও বদলাবে। : দিয়ে শেষ হওয়া লাইন শিরোনাম হবে।"),
            Modifier.padding(start = 6.dp, top = 6.dp))

        SectionLabel(L.t("Steps", "রান্নার ধাপ"))
        GlassField(steps, { steps = it }, "", placeholder = "One step per line", singleLine = false, minLines = 6)
        SmallNote(L.t("Mention a time (like 10 minutes) and a timer button appears on that step.", "ধাপে সময় লিখলে (যেমন 10 minutes বা 10 মিনিট) সেই ধাপে টাইমারের বোতাম আসবে।"), Modifier.padding(start = 6.dp, top = 6.dp))

        SectionLabel(L.t("Notes", "টিপস"))
        GlassField(notes, { notes = it }, "", placeholder = L.t("Tips, who likes it, where it came from", "টিপস, কে পছন্দ করে, কোথা থেকে পাওয়া"), singleLine = false, minLines = 3)

        if (error.isNotBlank()) SmallNote(error, Modifier.padding(top = 12.dp, start = 6.dp), color = HaramColor)
        Spacer(Modifier.height(20.dp))
        PrimaryButton(L.t("Save recipe", "রেসিপি সেভ করুন"), { save() }, enabled = !busy, icon = Icons.Filled.Check)
        if (orig != null) {
            Spacer(Modifier.height(10.dp))
            GhostButton(L.t("Delete recipe", "রেসিপি মুছুন"), { askDelete = true }, icon = Icons.Filled.Delete, color = HaramColor)
        }
        Spacer(Modifier.height(48.dp))
    }

    if (askDelete && orig != null) {
        GlassDialog(onDismiss = { askDelete = false }) {
            Text(L.t("Delete this recipe?", "রেসিপিটি মুছবেন?"), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            SmallNote(when {
                orig.builtIn -> L.t("It comes with the app, so you can bring it back later in Settings.", "এটি অ্যাপের সাথে আসে, তাই পরে সেটিংস থেকে ফিরিয়ে আনা যাবে।")
                orig.baseId != null -> L.t("Your changes are deleted and the original recipe comes back.", "আপনার বদলগুলো মুছে যাবে, আসল রেসিপিটি ফিরে আসবে।")
                else -> L.t("This can't be undone.", "এটা আর ফেরানো যাবে না।")
            })
            Spacer(Modifier.height(18.dp))
            PrimaryButton(L.t("Delete", "মুছুন"), { askDelete = false; Repo.deleteRecipe(orig); onDone(null, true) })
            Spacer(Modifier.height(8.dp))
            GhostButton(L.t("Keep it", "থাক"), { askDelete = false })
        }
    }
}
