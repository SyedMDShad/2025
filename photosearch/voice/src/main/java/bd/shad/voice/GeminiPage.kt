package bd.shad.voice

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What was chosen for Gemini, kept for the next time. */
class GemChoice(private val prefs: Prefs) {
    var say by mutableStateOf(prefs.gemSay()); private set
    fun set(s: Say) { say = s; prefs.gemSay(s) }
    /** the name for the list of clips */
    val label get() = if (say.two) "${name(say.voice)} and ${name(say.voiceB)}" else name(say.voice)
    fun name(id: String) = if (Gemini.VOICES.any { it.id == id }) id else prefs.gemName(id)
    fun named(id: String, n: String) = prefs.gemName(id, n)
}

/** everything between the choice of the maker and the text */
@Composable
fun GeminiChoices(app: AppState, goSettings: () -> Unit) {
    val g = app.gem; val s = g.say; val c = V
    if (!app.gemKey) { Pane(onClick = goSettings) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Ic.Key, null, tint = c.sun, modifier = Modifier.size(24.dp)); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text("Add your Gemini key", color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp); Small("One time, in Settings. It is free and stays locked on this phone.") }; Icon(Ic.ChevronRight, null, tint = c.faint) } }; Spacer(Modifier.height(12.dp)) }
    if (!app.gemTold) { Pane { Small("Your text goes to Google to be read out. With a free key, Google may use it to make its products better, so leave out private things.", color = c.text); Spacer(Modifier.height(10.dp)); SoftButton("I understand", Ic.CheckCircle) { app.told() } }; Spacer(Modifier.height(12.dp)) }
    Chips(listOf("One voice", "Two voices"), { (it == 1) == s.two }) { i -> val x = s.copy(two = i == 1); g.set(if (x.two && Gemini.VOICES.none { it.id == x.voice }) x.copy(voice = "Kore") else x) }
    Spacer(Modifier.height(12.dp))
    if (s.two) { TwoNames(s) { g.set(it) }; Spacer(Modifier.height(10.dp)) }
    VoiceChoice(app, if (s.two) "Voice of ${s.nameA.ifBlank { "the first" }}" else "Voice", s.voice, !s.two) { g.set(s.copy(voice = it)) }
    if (s.two) { Spacer(Modifier.height(10.dp)); VoiceChoice(app, "Voice of ${s.nameB.ifBlank { "the second" }}", s.voiceB, false) { g.set(s.copy(voiceB = it)) } }
    Label("Feeling"); Chips(Gemini.MOODS.map { it.first }, { it == s.mood }) { g.set(s.copy(mood = it)) }
    Label("Speed"); Chips(Gemini.PACES.map { it.first }, { it == s.pace }) { g.set(s.copy(pace = it)) }
    Label("Strength"); Chips(Gemini.FORCES.map { it.first }, { it == s.force }) { g.set(s.copy(force = it)) }
    Label("In your own words")
    OutlinedTextField(s.extra, { g.set(s.copy(extra = it.take(300))) }, Modifier.fillMaxWidth(), placeholder = { Text("For example: like an old man from the village, tired but kind") }, shape = RoundedCornerShape(16.dp), colors = voiceFieldColors(), maxLines = 3)
    Label("Model"); Chips(Gemini.MODELS.map { it.first }, { Gemini.MODELS[it].second == s.model }) { g.set(s.copy(model = Gemini.MODELS[it].second)) }
    Small(if (s.model == Gemini.MODELS[0].second) "The best one, with the most feeling" else "Faster, with a free amount of its own", modifier = Modifier.padding(start = 4.dp, top = 10.dp))
}

@Composable
private fun TwoNames(s: Say, put: (Say) -> Unit) { Pane { Small("Begin each line with the name, like ${s.nameA.ifBlank { "Rahim" }}: and ${s.nameB.ifBlank { "Karim" }}:"); Spacer(Modifier.height(8.dp)); Row { for (i in 0..1) { if (i == 1) Spacer(Modifier.width(8.dp)); OutlinedTextField(if (i == 0) s.nameA else s.nameB, { t -> val n = t.replace(":", "").take(30); put(if (i == 0) s.copy(nameA = n) else s.copy(nameB = n)) }, Modifier.weight(1f), singleLine = true, placeholder = { Text(if (i == 0) "First name" else "Second name") }, shape = RoundedCornerShape(16.dp), colors = voiceFieldColors()) } } } }

/** one voice: closed it shows its name, open it shows all of them */
@Composable
private fun VoiceChoice(app: AppState, title: String, now: String, library: Boolean, pick: (String) -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val c = V; var open by remember { mutableStateOf(false) }; var who by remember { mutableIntStateOf(0) }; var trying by remember { mutableStateOf(false) }; var bad by remember { mutableStateOf("") }; var more by remember { mutableStateOf(false) }
    val known = Gemini.VOICES.firstOrNull { it.id == now }
    Pane { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Ic.RecordVoiceOver, null, tint = c.cyan, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { Small(title, color = c.faint); Text(app.gem.name(now), color = c.text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis); Small(known?.let { (if (it.woman) "Woman" else "Man") + ", " + it.about.lowercase() } ?: "From Google's large list") }; SoftButton(if (open) "Close" else "Change") { open = !open } }
        Spacer(Modifier.height(10.dp)); SoftButton(if (trying) "Making it…" else "Hear this voice", Ic.PlayArrow, enabled = !trying && app.gemKey) { trying = true; bad = ""; scope.launch { val r = withContext(Dispatchers.IO) { runCatching { Gemini.sample(ctx, app.prefs, app.gem.say.model, now, hasBangla(app.text) || app.text.isBlank()) } }; trying = false; r.onSuccess { Player.file(it) }.onFailure { bad = it.message ?: "" } } }; ErrorLine(bad)
        if (open) { Spacer(Modifier.height(14.dp)); Chips(listOf("All", "Women", "Men"), { it == who }) { who = it }; Spacer(Modifier.height(12.dp)); val l = Gemini.VOICES.filter { who == 0 || it.woman == (who == 1) }; Chips(l.map { "${it.id}  ·  ${it.about}" }, { l[it].id == now }) { pick(l[it].id); bad = "" }
            if (library) { Spacer(Modifier.height(12.dp)); if (!more) SoftButton("Hundreds of other voices", Ic.RecordVoiceOver, enabled = app.gemKey) { more = true } else Library(app, now) { id, n -> app.gem.named(id, n); pick(id) } } } } }

/** Google's large list, asked for only when it is opened */
@Composable
private fun Library(app: AppState, now: String, pick: (String, String) -> Unit) { val c = V; val langs = listOf("Bangla (BD)" to "bn-BD", "Bangla (IN)" to "bn-IN", "English (US)" to "en-US", "English (UK)" to "en-GB", "English (IN)" to "en-IN", "Hindi" to "hi-IN", "Urdu" to "ur-PK", "Arabic" to "ar-EG", "All" to ""); var lang by remember { mutableIntStateOf(0) }; var who by remember { mutableIntStateOf(0) }; var words by remember { mutableStateOf("") }; var asked by remember { mutableStateOf("") }; var l by remember { mutableStateOf<List<Gemini.Found>?>(null) }; var bad by remember { mutableStateOf("") }
    LaunchedEffect(lang, who, asked) { l = null; bad = ""; withContext(Dispatchers.IO) { runCatching { Gemini.library(app.prefs.gemKey, langs[lang].second, if (who == 0) null else who == 1, asked) } }.onSuccess { l = it }.onFailure { bad = it.message ?: "The list could not be loaded" } }
    Chips(langs.map { it.first }, { it == lang }) { lang = it }; Spacer(Modifier.height(10.dp)); Chips(listOf("All", "Women", "Men"), { it == who }) { who = it }; Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) { OutlinedTextField(words, { words = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Old, deep, story…") }, shape = RoundedCornerShape(16.dp), colors = voiceFieldColors()); Spacer(Modifier.width(8.dp)); SoftButton("Find") { asked = words } }
    ErrorLine(bad); val x = l; if (x == null) { if (bad.isEmpty()) Small("Loading the list…", modifier = Modifier.padding(top = 10.dp)) } else if (x.isEmpty()) Small("No voice fits. Choose another language or fewer words.", modifier = Modifier.padding(top = 10.dp)) else { Spacer(Modifier.height(10.dp)); Chips(x.take(80).map { it.name.take(34) }, { x[it].id == now }) { pick(x[it].id, x[it].name) }; x.firstOrNull { it.id == now }?.about?.takeIf { it.isNotEmpty() }?.let { Small(it, modifier = Modifier.padding(top = 10.dp)) }; if (x.size > 80) Small("${x.size} voices fit. Write a word to find the others.", color = c.faint, modifier = Modifier.padding(top = 8.dp)) } }

/** pauses and sounds for the place where the cursor stands */
@Composable
fun GeminiSigns(add: (String) -> Unit) { Label("Put into the text"); Chips(Gemini.SIGNS.map { it.first }, { false }) { add(Gemini.SIGNS[it].second) } }

/** the button, how far it is, and what broke */
@Composable
fun GeminiMake(app: AppState) { val ctx = LocalContext.current; val c = V; val r = GeminiRun; val s = app.gem.say
    val need = remember(app.text, s) { if (app.text.isBlank()) 0 else Gemini.asks(app.text, s).size }
    if (r.busy) Pane { Wave(live = true); Spacer(Modifier.height(8.dp)); Small(r.step + "…", center = true, modifier = Modifier.fillMaxWidth()); Small("Keep Gallery open until it is done", color = c.faint, center = true, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)); Spacer(Modifier.height(10.dp)); SoftButton("Stop", Ic.Close, Modifier.fillMaxWidth()) { r.stop() } }
    else { BigButton(if (r.broken && r.error.isNotEmpty()) "Go on" else "Make voice", Ic.GraphicEq) { val t = app.text.trim(); r.error = if (t.isEmpty()) "Type or paste some text first." else if (!app.gemKey) "Add your Gemini key in Settings first." else ""; if (r.error.isEmpty()) { app.told(); r.start(ctx, app.prefs, t, s, app.gem.label) } }
        Small("This text needs $need ${if (need == 1) "asking" else "askings"}. Today so far: ${app.prefs.gemToday}. Google allows a free key only a few a day, new at ${remember { Gemini.opens() }}.", color = c.faint, center = true, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) }
    ErrorLine(r.error); r.last?.takeIf { !r.busy && Clips.list.any { x -> x.id == it.id } }?.let { Spacer(Modifier.height(16.dp)); ClipPlayer(it) } }

/** the key, in Settings */
@Composable
fun GeminiKey(app: AppState) { val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val c = V; var text by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var bad by remember { mutableStateOf("") }; var ask by remember { mutableStateOf(false) }
    Label("Gemini"); Pane { if (app.gemKey) Row(verticalAlignment = Alignment.CenterVertically) { Icon(Ic.CheckCircle, null, tint = c.good, modifier = Modifier.size(24.dp)); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text("Your key is saved", color = c.text, fontWeight = FontWeight.SemiBold); Small("Locked on this phone, sent only to Google") }; IconButton({ ask = true }) { Icon(Ic.DeleteOutline, "Remove the Gemini key", tint = c.faint) } }
        else { Text("Add your Gemini key", color = c.text, fontWeight = FontWeight.SemiBold); Spacer(Modifier.height(4.dp)); Small("Make a free one in Google AI Studio, copy it and paste it here. It is locked on this phone and sent only to Google."); Spacer(Modifier.height(10.dp)); SoftButton("Open AI Studio", Ic.Key) { site(ctx) }; Spacer(Modifier.height(10.dp))
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("API key") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), shape = RoundedCornerShape(16.dp), colors = voiceFieldColors()); Spacer(Modifier.height(10.dp))
            BigButton(if (busy) "Checking…" else "Save key", Ic.Key, enabled = text.isNotBlank() && !busy) { val k = text.trim(); busy = true; bad = ""; scope.launch { val r = withContext(Dispatchers.IO) { runCatching { Gemini.check(k) } }; busy = false; r.onSuccess { app.gemKey(k); text = "" }.onFailure { bad = it.message ?: "The key could not be checked." } } }; ErrorLine(bad) } }
    if (ask) AlertDialog(onDismissRequest = { ask = false }, title = { Text("Remove the Gemini key?") }, text = { Text("It is deleted from this phone. Your clips stay.") }, confirmButton = { TextButton({ app.gemKey(""); ask = false }) { Text("Remove") } }, dismissButton = { TextButton({ ask = false }) { Text("Cancel") } }) }
private fun site(ctx: Context) { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))) } }
