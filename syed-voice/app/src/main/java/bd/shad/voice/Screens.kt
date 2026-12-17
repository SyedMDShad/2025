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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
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
        if (!hasKey) { error = "Add your ElevenLabs key in Settings first."; return }
        busy = true; step = "Starting"
        Player.stop()
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    run {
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
            r.onSuccess { last = it; Player.play(ctx, it); refreshAccount(scope) }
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
        Icon(Icons.Rounded.ErrorOutline, null, tint = V.bad, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Small(text, color = V.text)
    }
}

/* ------------------------------ Speak ------------------------------ */

@Composable
fun SpeakScreen(app: AppState, goSettings: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = V
    PlayerTicker()
    LaunchedEffect(app.activeId) { app.refreshAccount(scope) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        BigTitle("SYED Voice", if (app.activeName.isBlank()) "Adam · ElevenLabs" else "Adam · ${app.activeName}")
        if (!app.hasKey) {
            Spacer(Modifier.height(8.dp))
            Pane(onClick = goSettings) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Key, null, tint = c.sun, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Add your ElevenLabs key", color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Small("One time, in Settings. It stays locked on this phone.")
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = c.faint)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = app.text, onValueChange = { app.putText(it) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 190.dp),
            placeholder = { Text("Type or paste English or Bangla text here") },
            shape = RoundedCornerShape(20.dp), colors = voiceFieldColors(),
            textStyle = LocalTextStyle.current.copy(fontSize = 17.sp, lineHeight = 25.sp)
        )
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SoftButton("Paste", Icons.Rounded.ContentPaste) {
                val cm = ctx.getSystemService(ClipboardManager::class.java)
                val p = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()
                if (!p.isNullOrBlank()) app.putText(if (app.text.isBlank()) p else app.text + "\n" + p)
            }
            Spacer(Modifier.width(8.dp))
            SoftButton("Clear", Icons.Rounded.Close, enabled = app.text.isNotEmpty()) { app.putText("") }
            Spacer(Modifier.weight(1f))
            Small(num(app.text.length.toLong()) + " characters" + if (hasBangla(app.text)) " · Bangla" else "", color = c.faint)
        }

        Spacer(Modifier.height(16.dp))
        if (app.busy) {
            Pane {
                Wave(live = true)
                Spacer(Modifier.height(8.dp))
                Small(app.step + "…", center = true, modifier = Modifier.fillMaxWidth())
            }
        } else {
            BigButton("Make voice", Icons.Rounded.GraphicEq) { app.generate(ctx, scope) }
        }
        ErrorLine(app.error)

        val last = app.last
        if (last != null && !app.busy) {
            Spacer(Modifier.height(16.dp))
            ClipPlayer(last)
        }

        app.account?.let { a ->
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
            RoundIcon(if (mine && Player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play", size = 54.dp, filled = true) { Player.toggle(ctx, clip) }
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
            colors = SliderDefaults.colors(thumbColor = c.sun, activeTrackColor = c.cyan, inactiveTrackColor = c.track)
        )
        Row { Small(timeText(p), color = c.faint); Spacer(Modifier.weight(1f)); Small(timeText(d), color = c.faint) }
        Spacer(Modifier.height(10.dp))
        Row {
            SoftButton("Save to phone", Icons.Rounded.Download, Modifier.weight(1f)) { saveClip(ctx, clip) }
            Spacer(Modifier.width(8.dp))
            SoftButton("Share", Icons.Rounded.Share, Modifier.weight(1f)) { Clips.share(ctx, clip) }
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
                    RoundIcon(if (mine && Player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play", filled = mine) { Player.toggle(ctx, clip) }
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
                    RoundIcon(Icons.Rounded.Download, "Save to phone", 38.dp) { saveClip(ctx, clip) }
                    RoundIcon(Icons.Rounded.Share, "Share", 38.dp) { Clips.share(ctx, clip) }
                    RoundIcon(Icons.Rounded.EditNote, "Use this text again", 38.dp) { app.putText(clip.text); goSpeak() }
                    Spacer(Modifier.weight(1f))
                    RoundIcon(Icons.Rounded.DeleteOutline, "Delete", 38.dp) { ask = clip }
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
    var model by remember { mutableStateOf(app.prefs.model) }
    var speed by remember { mutableFloatStateOf(app.prefs.speed) }
    LaunchedEffect(Unit) { upd.check(scope, false); app.refreshAccount(scope) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        BigTitle("Settings")

        Label("ElevenLabs accounts")
        if (app.accts.isNotEmpty()) Pane {
            app.accts.forEachIndexed { i, acc ->
                if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp), color = c.track)
                val on = acc.id == app.activeId
                Row(Modifier.fillMaxWidth().clickable { app.pick(acc.id) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
                        tint = if (on) c.good else c.faint, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(acc.name.ifBlank { "Account" }, color = c.text, fontWeight = FontWeight.SemiBold)
                        Small(app.credit[acc.id]?.let { "${num(it.left)} of ${num(it.limit)} characters left · ${it.tier}" }
                            ?: "Checking characters…")
                    }
                    IconButton(onClick = { removing = acc }) {
                        Icon(Icons.Rounded.DeleteOutline, "Remove ${acc.name}", tint = c.faint)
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
            BigButton(if (keyBusy) "Checking…" else "Save key", Icons.Rounded.Key, enabled = keyText.isNotBlank() && !keyBusy) {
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
                    Icon(Icons.Rounded.RecordVoiceOver, null, tint = c.cyan, modifier = Modifier.size(22.dp))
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

        Label("English model")
        Pane {
            val models = listOf(Eleven.MODEL_V2, Eleven.MODEL_V3, Eleven.MODEL_FLASH)
            Segments(listOf("Multilingual", "Eleven v3", "Flash"), models.indexOf(model).coerceAtLeast(0)) {
                model = models[it]; app.prefs.model = model
            }
            Spacer(Modifier.height(10.dp))
            Small(when (model) {
                Eleven.MODEL_V3 -> "Most expressive. Bangla text always uses Eleven v3."
                Eleven.MODEL_FLASH -> "Fastest and costs half the characters. Bangla text always uses Eleven v3."
                else -> "Best steady quality for English. Bangla text always uses Eleven v3."
            })
            if (model != Eleven.MODEL_V3) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Speed", color = c.text, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Small("%.2fx".format(speed), color = c.sub)
                }
                Slider(speed, { speed = (it * 20).toInt() / 20f }, valueRange = 0.7f..1.2f,
                    onValueChangeFinished = { app.prefs.speed = speed },
                    colors = SliderDefaults.colors(thumbColor = c.sun, activeTrackColor = c.cyan, inactiveTrackColor = c.track))
            }
        }

        Label("Look")
        Pane {
            val themes = listOf("system", "dark", "light")
            Segments(listOf("Phone", "Dark", "Light"), themes.indexOf(app.theme).coerceAtLeast(0)) {
                app.theme = themes[it]; app.prefs.theme = app.theme
            }
        }

        Label("App update")
        Pane {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Version ${BuildConfig.VERSION_NAME}", color = c.text, fontWeight = FontWeight.SemiBold)
                    Small(upd.newRelease?.let { "Version 1.0.${it.build} is ready" } ?: "Your clips and settings stay after every update.")
                }
            }
            Spacer(Modifier.height(12.dp))
            val rel = upd.newRelease
            when {
                upd.progress >= 0f -> {
                    LinearProgressIndicator(progress = { upd.progress }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), color = c.cyan, trackColor = c.track)
                    Small("Downloading ${(upd.progress * 100).toInt()}%", modifier = Modifier.padding(top = 6.dp))
                }
                rel != null -> BigButton("Update now", Icons.Rounded.SystemUpdate) { upd.install(ctx, scope) }
                else -> SoftButton(if (upd.busy) "Checking…" else "Check for update", Icons.Rounded.Refresh, Modifier.fillMaxWidth(), enabled = !upd.busy) { upd.check(scope, true) }
            }
            if (upd.msg.isNotBlank()) Small(upd.msg, modifier = Modifier.padding(top = 8.dp))
        }

        Credit()
        Spacer(Modifier.height(100.dp))
    }
}
