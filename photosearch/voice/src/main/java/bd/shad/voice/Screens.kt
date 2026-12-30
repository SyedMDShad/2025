package bd.shad.voice

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import bd.shad.skin.press
import bd.shad.skin.raised
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Everything the screens share. */
class AppState(ctx: Context) {
    val prefs = Prefs(ctx)
    var text by mutableStateOf(prefs.draft)
    var hasKey by mutableStateOf(prefs.apiKey.isNotBlank())
    var voiceName by mutableStateOf(prefs.voiceName)
    var account by mutableStateOf<Account?>(null)
    var accts by mutableStateOf(prefs.accounts())
    var activeId by mutableStateOf(prefs.active()?.id ?: "")
    val credit = mutableStateMapOf<String, Account>()
    val activeName get() = accts.firstOrNull { it.id == activeId }?.name ?: ""
    var busy by mutableStateOf(false)
    var step by mutableStateOf("")
    var error by mutableStateOf("")
    var last by mutableStateOf<Clip?>(null)
    var theme by mutableStateOf(prefs.theme)
    var way by mutableIntStateOf(prefs.way)
    val free get() = way == 0
    val gemini get() = way == 2
    val gem = GemChoice(prefs)
    var gemKey by mutableStateOf(prefs.gemKey.isNotEmpty())
    fun gemKey(k: String) { prefs.gemKey = k; gemKey = k.isNotEmpty() }
    var gemTold by mutableStateOf(prefs.gemTold)
    fun told() { if (!gemTold) { gemTold = true; prefs.gemTold = true } }
    var model by mutableStateOf(prefs.model)
    var lang by mutableStateOf(prefs.lang)
    var woman by mutableStateOf(prefs.woman)
    /** what the phone can speak; null = not looked yet */
    var phone by mutableStateOf<Map<String, PhoneVoice.Has>?>(null)

    fun maker(w: Int) { way = w; prefs.way = w; error = "" }
    fun choose(m: String) { model = m; prefs.model = m }
    fun tongue(l: String) { lang = l; prefs.lang = l; error = "" }
    fun who(w: Boolean) { woman = w; prefs.woman = w }
    fun lookAtPhone(ctx: Context, scope: CoroutineScope) { scope.launch { phone = withContext(Dispatchers.IO) { runCatching { PhoneVoice.look(ctx) }.getOrDefault(emptyMap()) } } }

    fun putText(t: String) { text = t; prefs.draft = t }

    /** Reloads the saved accounts and asks ElevenLabs how many characters each one has left. */
    fun reload() {
        accts = prefs.accounts(); activeId = prefs.active()?.id ?: ""
        hasKey = accts.isNotEmpty(); voiceName = prefs.voiceName
        account = credit[activeId]
    }

    fun pick(id: String) { prefs.activeId = id; reload(); last = null; error = "" }

    fun refreshAccount(scope: CoroutineScope) {
        reload()
        accts.forEach { a ->
            scope.launch {
                val acc = withContext(Dispatchers.IO) { runCatching { Eleven.account(prefs.keyOf(a)) }.getOrNull() }
                if (acc != null) credit[a.id] = acc else credit.remove(a.id)
                if (a.id == activeId) account = acc
            }
        }
    }

    fun generate(ctx: Context, scope: CoroutineScope) {
        val t = text.trim()
        error = ""
        if (t.isEmpty()) { error = "Type or paste some text first."; return }
        if (!free && !hasKey) { error = "Add your ElevenLabs key in Settings first."; return }
        // an English voice says nothing at Bangla letters
        if (free && lang == "en" && hasBangla(t)) tongue("bn")
        busy = true; step = "Starting"
        Player.stop()
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    if (free) {
                        val both = phone?.get(lang)?.both == true
                        val f = PhoneVoice.speak(ctx, lang, woman, t) { i, n -> step = if (n > 1) "Making voice, part $i of $n" else "Making voice" }
                        Clips.take(ctx, f, t, "Free", (if (lang == "bn") "Bangla" else "English") + if (both) (if (woman) ", woman" else ", man") else "")
                    } else {
                        val key = prefs.apiKey
                        if (prefs.voiceId.isBlank()) {
                            step = "Finding the Adam voice"
                            val v = Eleven.findAdam(key)
                            prefs.voiceId = v.id; prefs.voiceName = v.name; voiceName = v.name
                        }
                        val bytes = Eleven.speak(key, prefs.voiceId, t, prefs.model, prefs.speed) { i, n ->
                            step = if (n > 1) "Making voice, part $i of $n" else "Making voice"
                        }
                        Clips.add(ctx, bytes, t, "ElevenLabs", prefs.voiceName.ifBlank { Eleven.ADAM_NAME })
                    }
                }
            }
            busy = false; step = ""
            r.onSuccess { last = it; Player.play(ctx, it); if (!free) refreshAccount(scope) }
                .onFailure { error = it.message ?: "Something went wrong. Try again." }
        }
    }
}

private fun num(n: Long) = NumberFormat.getIntegerInstance(Locale.US).format(n)
private fun toast(ctx: Context, s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()

fun saveClip(ctx: Context, clip: Clip) {
    runCatching { Clips.saveToPhone(ctx, clip) }
        .onSuccess { toast(ctx, "Saved to $it") }
        .onFailure { toast(ctx, "Could not save the file.") }
}

@Composable
fun PlayerTicker() {
    LaunchedEffect(Player.playing) { while (Player.playing) { Player.tick(); delay(200) } }
}

@Composable
fun ErrorLine(text: String) {
    if (text.isBlank()) return
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(14.dp)).background(V.bad.copy(alpha = 0.12f)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Ic.ErrorOutline, null, tint = V.bad, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Small(text, color = V.text)
    }
}

/** choices as chips; as many lit as [on] says */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Chips(l: List<String>, on: (Int) -> Boolean, pick: (Int) -> Unit) {
    val c = V
    val s = bd.shad.skin.Skin.now
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        l.forEachIndexed { i, t ->
            val lit = on(i)
            Box((if (s != null) Modifier.raised(s, 20.dp, 2.5.dp, if (lit) s.fill else null).press { pick(i) } else Modifier.clip(RoundedCornerShape(20.dp)).background(if (lit) c.cyan else c.field).clickable { pick(i) }).padding(horizontal = 16.dp, vertical = 11.dp), contentAlignment = Alignment.Center) {
                Text(t, color = if (lit) c.onAccent else c.text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

/* ------------------------------ Speak ------------------------------ */

@Composable
fun SpeakScreen(app: AppState, goSettings: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = V
    PlayerTicker()
    LaunchedEffect(app.activeId, app.way) { if (app.way == 1) app.refreshAccount(scope) }
    var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(app.text)) }
    if (field.text != app.text) field = androidx.compose.ui.text.input.TextFieldValue(app.text, androidx.compose.ui.text.TextRange(app.text.length))
    // looked at again when the owner comes back from the phone's page
    androidx.lifecycle.compose.LifecycleResumeEffect(app.free) { if (app.free) app.lookAtPhone(ctx, scope); onPauseOrDispose { } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        BigTitle("Text to voice")
        Segments(listOf("Free", "Gemini", "ElevenLabs"), if (app.free) 0 else if (app.gemini) 1 else 2) { app.maker(intArrayOf(0, 2, 1)[it]) }
        Spacer(Modifier.height(14.dp))
        if (app.gemini) GeminiChoices(app, goSettings)
        else if (app.free) {
            val has = app.phone?.get(app.lang)
            Chips(listOf("Bangla", "English") + if (has?.both == true) listOf("Woman", "Man") else emptyList(), { i -> when (i) { 0 -> app.lang == "bn"; 1 -> app.lang == "en"; 2 -> app.woman; else -> !app.woman } }) { i -> when (i) { 0 -> app.tongue("bn"); 1 -> app.tongue("en"); else -> app.who(i == 2) } }
            if (app.phone != null && has?.any == null) {
                Spacer(Modifier.height(10.dp))
                Pane { Small("The ${if (app.lang == "bn") "Bangla" else "English"} voice is not on this phone yet. Load it once on the phone's own page, it is free."); Spacer(Modifier.height(10.dp)); SoftButton("Open the page", Ic.Download) { PhoneVoice.getIt(ctx) } }
            } else Small("Your phone's own voice. No key, no limit", modifier = Modifier.padding(start = 4.dp, top = 12.dp))
        } else {
            Chips(Eleven.MODELS.map { it.first }, { Eleven.MODELS[it].second == app.model }) { app.choose(Eleven.MODELS[it].second) }
            Small(if (hasBangla(app.text) && Eleven.old(app.model)) "This model does not speak Bangla, so v3 reads it" else if (app.activeName.isBlank()) "Adam. Needs your ElevenLabs key" else "Adam, ${app.activeName}", modifier = Modifier.padding(start = 4.dp, top = 12.dp))
        }
        if (app.way == 1 && !app.hasKey) {
            Spacer(Modifier.height(8.dp))
            Pane(onClick = goSettings) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Ic.Key, null, tint = c.sun, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Add your ElevenLabs key", color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Small("One time, in Settings. It stays locked on this phone.")
                    }
                    Icon(Ic.ChevronRight, null, tint = c.faint)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = field, onValueChange = { field = it; if (it.text != app.text) app.putText(it.text) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 190.dp),
            placeholder = { Text("Type or paste English or Bangla text here") },
            shape = RoundedCornerShape(20.dp), colors = voiceFieldColors(),
            textStyle = LocalTextStyle.current.copy(fontSize = 17.sp, lineHeight = 25.sp)
        )
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SoftButton("Paste", Ic.ContentPaste) {
                val cm = ctx.getSystemService(ClipboardManager::class.java)
                val p = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()
                if (!p.isNullOrBlank()) app.putText(if (app.text.isBlank()) p else app.text + "\n" + p)
            }
            Spacer(Modifier.width(8.dp))
            SoftButton("Clear", Ic.Close, enabled = app.text.isNotEmpty()) { app.putText("") }
            Spacer(Modifier.weight(1f))
            Small(num(app.text.length.toLong()) + " characters" + if (hasBangla(app.text)) " · Bangla" else "", color = c.faint)
        }

        if (app.gemini) { GeminiSigns { t -> val s = field.text; val i = field.selection.max.coerceIn(0, s.length); val put = (if (i > 0 && !s[i - 1].isWhitespace()) " " else "") + t + (if (i < s.length && s[i].isWhitespace()) "" else " "); field = androidx.compose.ui.text.input.TextFieldValue(s.substring(0, i) + put + s.substring(i), androidx.compose.ui.text.TextRange(i + put.length)); app.putText(field.text) }; Spacer(Modifier.height(16.dp)); GeminiMake(app); Spacer(Modifier.height(110.dp)); return@Column }
        Spacer(Modifier.height(16.dp))
        if (app.busy) {
            Pane {
                Wave(live = true)
                Spacer(Modifier.height(8.dp))
                Small(app.step + "…", center = true, modifier = Modifier.fillMaxWidth())
            }
        } else {
            BigButton("Make voice", Ic.GraphicEq) { app.generate(ctx, scope) }
        }
        ErrorLine(app.error)

        val last = app.last
        if (last != null && !app.busy) {
            Spacer(Modifier.height(16.dp))
            ClipPlayer(last)
        }

        app.account?.takeIf { !app.free }?.let { a ->
            Small("${num(a.left)} characters left on ${app.activeName}", color = c.faint, center = true,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
        }
        Spacer(Modifier.height(110.dp))
    }
}

@Composable
fun ClipPlayer(clip: Clip) {
    val ctx = LocalContext.current
    val c = V
    val mine = Player.current == clip.id
    Pane {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(if (mine && Player.playing) Ic.Pause else Ic.PlayArrow, "Play", size = 54.dp, filled = true) { Player.toggle(ctx, clip) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(clip.voice, color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Small(clip.engine + " · " + timeText(clip.durationMs), color = c.faint)
            }
        }
        val d = if (mine && Player.dur > 0) Player.dur else clip.durationMs.coerceAtLeast(1)
        val p = if (mine) Player.pos else 0
        Slider(
            value = p.toFloat().coerceIn(0f, d.toFloat()), valueRange = 0f..d.toFloat(),
            onValueChange = { if (mine) Player.seek(it.toInt()) },
            colors = SliderDefaults.colors(thumbColor = if (bd.shad.skin.Skin.now != null) c.cyan else c.sun, activeTrackColor = c.cyan, inactiveTrackColor = c.track)
        )
        Row { Small(timeText(p), color = c.faint); Spacer(Modifier.weight(1f)); Small(timeText(d), color = c.faint) }
        Spacer(Modifier.height(10.dp))
        Row {
            SoftButton("Save to phone", Ic.Download, Modifier.weight(1f)) { saveClip(ctx, clip) }
            Spacer(Modifier.width(8.dp))
            SoftButton("Share", Ic.Share, Modifier.weight(1f)) { Clips.share(ctx, clip) }
        }
    }
}

/* ------------------------------ History ------------------------------ */

@Composable
fun HistoryScreen(app: AppState, goSpeak: () -> Unit) {
    val ctx = LocalContext.current
    val c = V
    var ask by remember { mutableStateOf<Clip?>(null) }
    PlayerTicker()
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        item { BigTitle("History", if (Clips.list.isEmpty()) "Your clips will show here" else "${Clips.list.size} clips, kept on this phone") }
        if (Clips.list.isEmpty()) item {
            Pane {
                Wave(live = false)
                Spacer(Modifier.height(8.dp))
                Small("No clips yet. Make your first voice on the Speak tab.", center = true, modifier = Modifier.fillMaxWidth())
            }
        }
        items(Clips.list, key = { it.id }) { clip ->
            val mine = Player.current == clip.id
            Pane(Modifier.padding(bottom = 10.dp), pad = 14.dp) {
                Row(verticalAlignment = Alignment.Top) {
                    RoundIcon(if (mine && Player.playing) Ic.Pause else Ic.PlayArrow, "Play", filled = mine) { Player.toggle(ctx, clip) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(clip.text, color = c.text, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Small(clip.engine + " · " + timeText(clip.durationMs) + " · " +
                            SimpleDateFormat("d MMM, h:mm a", Locale.US).format(Date(clip.made)), color = c.faint)
                    }
                }
                if (mine) {
                    val d = Player.dur.coerceAtLeast(1)
                    LinearProgressIndicator(progress = { Player.pos.toFloat() / d }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(4.dp).clip(CircleShape),
                        color = c.cyan, trackColor = c.track)
                }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RoundIcon(Ic.Download, "Save to phone", 38.dp) { saveClip(ctx, clip) }
                    RoundIcon(Ic.Share, "Share", 38.dp) { Clips.share(ctx, clip) }
                    RoundIcon(Ic.EditNote, "Use this text again", 38.dp) { app.putText(clip.text); goSpeak() }
                    Spacer(Modifier.weight(1f))
                    RoundIcon(Ic.DeleteOutline, "Delete", 38.dp) { ask = clip }
                }
            }
        }
        item { Spacer(Modifier.height(110.dp)) }
    }
    ask?.let { clip ->
        AlertDialog(
            onDismissRequest = { ask = null },
            confirmButton = { TextButton({ Clips.delete(ctx, clip); ask = null }) { Text("Delete", color = c.bad) } },
            dismissButton = { TextButton({ ask = null }) { Text("Keep", color = c.text) } },
            title = { Text("Delete this clip?") },
            text = { Text("It will be removed from History. A copy you saved to the phone stays.") },
            containerColor = c.bg2, titleContentColor = c.text, textContentColor = c.sub
        )
    }
}

/* ------------------------------ Settings ------------------------------ */

@Composable
fun SettingsScreen(app: AppState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = V
    val upd = remember { UpdateState() }
    var keyText by remember { mutableStateOf("") }
    var nameText by remember { mutableStateOf("") }
    var removing by remember { mutableStateOf<Acct?>(null) }
    var keyMsg by remember { mutableStateOf("") }
    var keyBusy by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(app.prefs.speed) }
    LaunchedEffect(Unit) { upd.check(scope, false); app.refreshAccount(scope) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        BigTitle("Settings")

        GeminiKey(app)

        Label("ElevenLabs accounts")
        if (app.accts.isNotEmpty()) Pane {
            app.accts.forEachIndexed { i, acc ->
                if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp), color = c.track)
                val on = acc.id == app.activeId
                Row(Modifier.fillMaxWidth().clickable { app.pick(acc.id) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (on) Ic.CheckCircle else Ic.RadioButtonUnchecked, null,
                        tint = if (on) c.good else c.faint, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(acc.name.ifBlank { "Account" }, color = c.text, fontWeight = FontWeight.SemiBold)
                        Small(app.credit[acc.id]?.let { "${num(it.left)} of ${num(it.limit)} characters left · ${it.tier}" }
                            ?: "Checking characters…")
                    }
                    IconButton(onClick = { removing = acc }) {
                        Icon(Ic.DeleteOutline, "Remove ${acc.name}", tint = c.faint)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Small("Tap an account to use it. Only the account you pick is used.", color = c.faint)
        }
        Spacer(Modifier.height(10.dp))
        Pane {
            Text(if (app.accts.isEmpty()) "Add your ElevenLabs account" else "Add another account", color = c.text, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Small("Keys are locked on this phone and only sent to ElevenLabs.")
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                nameText, { nameText = it }, Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Account name") }, shape = RoundedCornerShape(16.dp), colors = voiceFieldColors()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                keyText, { keyText = it }, Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("API key") }, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(16.dp), colors = voiceFieldColors()
            )
            Spacer(Modifier.height(10.dp))
            BigButton(if (keyBusy) "Checking…" else "Save key", Ic.Key, enabled = keyText.isNotBlank() && !keyBusy) {
                val k = keyText.trim()
                val name = nameText.trim().ifBlank { "Account ${app.accts.size + 1}" }
                keyBusy = true; keyMsg = ""
                scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching { Eleven.account(k) to runCatching { Eleven.findAdam(k) } } }
                    keyBusy = false
                    r.onSuccess { (acc, voice) ->
                        val v = voice.getOrNull()
                        val added = app.prefs.addAccount(name, k, v?.id ?: "", v?.name ?: "")
                        app.credit[added.id] = acc
                        keyText = ""; nameText = ""
                        app.reload(); app.last = null
                        voice.onFailure { keyMsg = it.message ?: "" }
                    }.onFailure { keyMsg = it.message ?: "Could not check the key." }
                }
            }
            ErrorLine(keyMsg)
        }
        if (app.hasKey) {
            Spacer(Modifier.height(10.dp))
            Pane {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Ic.RecordVoiceOver, null, tint = c.cyan, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(app.voiceName.ifBlank { Eleven.ADAM_NAME }, color = c.text, fontWeight = FontWeight.SemiBold)
                        Small(if (app.voiceName.isBlank()) "Will be found on first use" else "Voice on ${app.activeName}")
                    }
                    SoftButton(if (keyBusy) "Looking…" else "Find again", enabled = !keyBusy) {
                        keyBusy = true; keyMsg = ""
                        scope.launch {
                            val r = withContext(Dispatchers.IO) { runCatching { Eleven.findAdam(app.prefs.apiKey) } }
                            keyBusy = false
                            r.onSuccess { app.prefs.voiceId = it.id; app.prefs.voiceName = it.name; app.voiceName = it.name }
                                .onFailure { keyMsg = it.message ?: "" }
                        }
                    }
                }
            }
        }
        removing?.let { acc ->
            AlertDialog(
                onDismissRequest = { removing = null },
                title = { Text("Remove ${acc.name}?") },
                text = { Text("Its key is deleted from this phone. Your saved clips stay.") },
                confirmButton = { TextButton(onClick = {
                    app.prefs.removeAccount(acc.id); app.credit.remove(acc.id); removing = null; app.reload()
                }) { Text("Remove") } },
                dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } }
            )
        }

        if (app.hasKey) {
            Label("Speed")
            Pane {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Small("Only for v2 and Flash", modifier = Modifier.weight(1f))
                    Small("%.2fx".format(speed), color = c.sub)
                }
                Slider(speed, { speed = (it * 20).toInt() / 20f }, valueRange = 0.7f..1.2f,
                    onValueChangeFinished = { app.prefs.speed = speed },
                    colors = SliderDefaults.colors(thumbColor = if (bd.shad.skin.Skin.now != null) c.cyan else c.sun, activeTrackColor = c.cyan, inactiveTrackColor = c.track))
            }
        }

        if (bd.shad.skin.Skin.now == null) { Label("Look")
        Pane {
            val themes = listOf("system", "dark", "light")
            Segments(listOf("Phone", "Dark", "Light"), themes.indexOf(app.theme).coerceAtLeast(0)) {
                app.theme = themes[it]; app.prefs.theme = app.theme
            }
        } }

        Spacer(Modifier.height(100.dp))
    }
}
