package bd.shad.cloud

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi

@Composable
fun DemoBanner() {
    Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Science, null, tint = Amber)
            Spacer(Modifier.width(10.dp))
            Text("Demo mode: files stay on this phone. Turn it off in Settings to use your real accounts.", style = MaterialTheme.typography.bodySmall, color = cs.onSurface)
        }
    }
}

/** Asks for the lock code a backup was made with (a new phone, or a new lock code). */
@Composable
fun AdoptDialog(space: Space) {
    if (space.pending == null) return
    var code by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Dialog("Bring back your files", { space.pending = null }, if (busy) "Opening…" else "Open", {
        busy = true
        scope.launch { val ok = withContext(Dispatchers.Default) { space.adopt(code) }; busy = false; wrong = !ok }
    }, confirmEnabled = code.isNotEmpty() && !busy, dismiss = "Skip") {
        Text("${space.title} has files saved with a different lock code (an earlier install). Type that old code once to bring them back.", color = cs.onSurfaceVariant)
        Field(code, { code = it; wrong = false }, "Old lock code", secret = true)
        if (wrong) Note("That code doesn't open this backup.", color = Danger)
    }
}

// ---------------- Telegram ----------------

@Composable
fun TelegramTab(act: MainActivity, onOpen: (String, String) -> Unit) {
    if (Prefs.demo) {
        Browser(act, DemoTg, TgBrush, "Demo storage, no limit", onOpen) { DemoBanner() }
        return
    }
    var apiSaved by remember { mutableStateOf(Tg.hasApi()) }
    if (!apiSaved) { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { Title("Telegram", "Unlimited storage in your own private channel"); ApiSetup { apiSaved = true } }; return }
    LaunchedEffect(Unit) { Tg.start() }
    when (val s = Tg.auth) {
        is TdApi.AuthorizationStateReady -> TgReady(act, onOpen)
        is TdApi.AuthorizationStateWaitPhoneNumber, is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> TgLogin(0, "")
        is TdApi.AuthorizationStateWaitCode -> TgLogin(1, (s.codeInfo?.type as? TdApi.AuthenticationCodeTypeTelegramMessage)?.let { "The code was sent to your Telegram app." } ?: "The code was sent by SMS or call.")
        is TdApi.AuthorizationStateWaitPassword -> TgLogin(2, if (s.passwordHint.isNullOrBlank()) "" else "Hint: ${s.passwordHint}")
        is TdApi.AuthorizationStateWaitRegistration, is TdApi.AuthorizationStateWaitEmailAddress, is TdApi.AuthorizationStateWaitEmailCode ->
            Column { Title("Telegram"); ErrorBox("This number needs to finish its Telegram setup first. Open the Telegram app with this number once, then come back.") { scopeRestart() } }
        else -> Column { Title("Telegram"); Busy("Connecting to Telegram…"); if (Tg.lastError.isNotBlank()) ErrorBox(Tg.lastError) { scopeRestart() } }
    }
}

private fun scopeRestart() { bg.launch { Tg.logOut() } }

@Composable
fun ApiSetup(onSaved: () -> Unit) {
    var id by remember { mutableStateOf(Prefs.tgApiId) }
    var hash by remember { mutableStateOf(Prefs.tgApiHash) }
    Panel(Modifier.fillMaxWidth().padding(16.dp)) {
        Text("One-time setup", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
        Spacer(Modifier.height(6.dp))
        Note("Telegram gives every app an \"API ID\" and \"API hash\". Get yours at my.telegram.org: sign in with the Telegram number you will use here, open \"API development tools\", fill the short form (any app name, platform Android), then copy the two values here.")
        Spacer(Modifier.height(12.dp))
        Field(id, { id = it.filter(Char::isDigit) }, "API ID", number = true)
        Spacer(Modifier.height(8.dp))
        Field(hash, { hash = it.trim() }, "API hash", secret = true)
        Spacer(Modifier.height(14.dp))
        BigButton("Save", { Prefs.tgApiId = id; Prefs.tgApiHash = hash; Tg.start(); onSaved() }, Modifier.fillMaxWidth(),
            brush = TgBrush, enabled = id.isNotEmpty() && hash.length >= 16)
    }
    SeparateAccountNote()
}

@Composable
fun SeparateAccountNote() {
    Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row {
            Icon(Icons.Filled.Shield, null, tint = Amber)
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Use a separate Telegram account", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                Note("Storing lots of files is allowed, but Telegram can limit accounts that upload a lot. A second number just for SYED Cloud keeps your main chats safe.")
            }
        }
    }
}

@Composable
private fun TgLogin(step: Int, info: String) {
    val scope = rememberCoroutineScope()
    var phone by remember { mutableStateOf("+880") }
    var code by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    fun go(f: suspend () -> Unit) { busy = true; err = ""; scope.launch { try { f() } catch (e: Exception) { err = nice(e.message) }; busy = false } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()) {
        Title("Telegram", "Sign in to keep files in your own private channel")
        Panel(Modifier.fillMaxWidth().padding(16.dp)) {
            when (step) {
                0 -> {
                    Text("Your Telegram number", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                    Spacer(Modifier.height(10.dp))
                    Field(phone, { phone = it }, "Phone number with country code", number = false)
                    Spacer(Modifier.height(14.dp))
                    BigButton("Send code", { go { Tg.sendPhone(phone) } }, Modifier.fillMaxWidth(), brush = TgBrush, busy = busy, enabled = phone.count(Char::isDigit) >= 8)
                }
                1 -> {
                    Text("Enter the code", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                    Note(info)
                    Spacer(Modifier.height(10.dp))
                    Field(code, { code = it.filter(Char::isDigit) }, "Code", number = true)
                    Spacer(Modifier.height(14.dp))
                    BigButton("Sign in", { go { Tg.sendCode(code) } }, Modifier.fillMaxWidth(), brush = TgBrush, busy = busy, enabled = code.length >= 4)
                    Spacer(Modifier.height(8.dp))
                    SoftButton("Use another number", { go { Tg.logOut() } })
                }
                else -> {
                    Text("Two-step password", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                    Note("This account has a Telegram password. $info")
                    Spacer(Modifier.height(10.dp))
                    Field(pw, { pw = it }, "Telegram password", secret = true)
                    Spacer(Modifier.height(14.dp))
                    BigButton("Sign in", { go { Tg.sendPassword(pw) } }, Modifier.fillMaxWidth(), brush = TgBrush, busy = busy, enabled = pw.isNotEmpty())
                }
            }
            if (err.isNotEmpty()) { Spacer(Modifier.height(8.dp)); Note(err, color = Danger) }
        }
        Note("SYED Cloud talks to Telegram directly with Telegram's own library. Your number and code never go anywhere else.", Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(6.dp))
        SeparateAccountNote()
    }
}

fun nice(m: String?): String = when {
    m == null -> "Something went wrong"
    m.contains("PHONE_NUMBER_INVALID") -> "This phone number is not right."
    m.contains("PHONE_CODE_INVALID") -> "The code is not right."
    m.contains("PHONE_CODE_EXPIRED") -> "The code has expired. Use another number and try again."
    m.contains("PASSWORD_HASH_INVALID") -> "The password is not right."
    m.contains("FLOOD") || m.contains("Too Many", true) -> "Telegram asks to wait a while before trying again."
    m.contains("API_ID_INVALID") -> "The API ID or API hash is not right. Check them in Settings."
    else -> m
}

@Composable
private fun TgReady(act: MainActivity, onOpen: (String, String) -> Unit) {
    var linked by remember { mutableStateOf(Prefs.tgChatId != 0L && TgSpace.ready) }
    var err by remember { mutableStateOf("") }
    var attempt by remember { mutableIntStateOf(0) }
    if (!linked) {
        LaunchedEffect(attempt) {
            err = ""
            try {
                withContext(Dispatchers.IO) { Tg.findOrCreateChannel(); TgSpace.restore() }
                linked = true
            } catch (e: Exception) { err = nice(e.message) }
        }
        Column { Title("Telegram"); if (err.isEmpty()) Busy("Opening your private channel…") else ErrorBox(err) { attempt++ } }
        return
    }
    AdoptDialog(TgSpace)
    Browser(act, TgSpace, TgBrush, if (Tg.me.isNotBlank()) Tg.me + " · no size limit" else "No size limit", onOpen) {}
}

// ---------------- Google Drive ----------------

@Composable
fun DriveTab(act: MainActivity, onOpen: (String, String) -> Unit) {
    if (Prefs.demo) {
        Browser(act, DemoGd, GdBrush, "2 demo accounts, 30 GB", onOpen) { DemoBanner(); DemoPool() }
        return
    }
    val accs = Drive.accounts
    LaunchedEffect(accs.size) { if (accs.isNotEmpty()) Drive.refreshAll() }
    AdoptDialog(GdSpace)
    if (accs.isEmpty()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Title("Google Drive", "Many free accounts as one big drive")
            EmptyState(Icons.Filled.Cloud, "Join your Gmail accounts", "Every Google account has 15 GB free. Add as many as you like; SYED Cloud puts each file where there is room, and big files are split across accounts.")
            AccountsCard(act)
        }
        return
    }
    val free = accs.sumOf { it.free.coerceAtMost(1L shl 50) }
    Browser(act, GdSpace, GdBrush, "${accs.size} account(s) · ${Fmt.size(free)} free", onOpen) { AccountsCard(act) }
}

@Composable
private fun DemoPool() {
    val stores = DemoGd.stores().filterIsInstance<DemoStore>()
    @Suppress("UNUSED_VARIABLE") val r = DemoGd.rev
    Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        val used = stores.sumOf { it.usedBytes() }; val lim = stores.sumOf { it.limit }
        PoolHeader(used, lim)
        stores.forEach { AccountLine(it.label, it.usedBytes(), it.limit, false) {} }
    }
}

@Composable
private fun PoolHeader(used: Long, limit: Long) {
    Text("${Fmt.size(maxOf(0, limit - used))} free of ${Fmt.size(limit)}", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
    Spacer(Modifier.height(8.dp))
    Bar(if (limit > 0) used.toFloat() / limit else 0f, brush = GdBrush, height = 10.dp)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun AccountLine(email: String, used: Long, limit: Long, broken: Boolean, onRemove: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(Mint.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
            Text(email.take(1).uppercase(), color = Teal, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(email, style = MaterialTheme.typography.bodyMedium, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (broken) Note("Needs sign-in again", color = Danger)
            else Note("${Fmt.size(maxOf(0, limit - used))} free of ${Fmt.size(limit)}")
            Spacer(Modifier.height(4.dp))
            Bar(if (limit > 0) used.toFloat() / limit else 0f, brush = GdBrush, height = 5.dp)
        }
        if (onRemove != null) IconButton(onRemove) { Icon(Icons.Filled.MoreVert, "Account options for $email", tint = cs.onSurfaceVariant) }
    }
}

@Composable
fun AccountsCard(act: MainActivity) {
    val scope = rememberCoroutineScope()
    var err by remember { mutableStateOf("") }
    var removing by remember { mutableStateOf<GdAccount?>(null) }
    var clientOpen by remember { mutableStateOf(!Drive.hasClient()) }
    val accs = Drive.accounts
    Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        if (accs.isNotEmpty()) {
            PoolHeader(Drive.totalUsage, Drive.totalLimit)
            accs.forEach { a -> AccountLine(a.email, a.usage, a.limit, a.broken) { removing = a } }
            Spacer(Modifier.height(8.dp))
        }
        if (clientOpen) { ClientSetup { clientOpen = false }; Spacer(Modifier.height(10.dp)) }
        if (Drive.busy.isNotEmpty()) Note(Drive.busy)
        if (err.isNotEmpty()) Note(err, color = Danger)
        BigButton("Add Google account", {
            err = ""
            AutoLock.hold = true
            scope.launch {
                try {
                    Drive.signIn(act)
                    withContext(Dispatchers.IO) { GdSpace.restore() }
                } catch (e: Exception) { err = e.message ?: "Sign-in failed" }
            }
        }, Modifier.fillMaxWidth(), brush = GdBrush, enabled = Drive.hasClient() && Drive.busy.isEmpty(), icon = Icons.Filled.PersonAdd, busy = Drive.busy.isNotEmpty())
        if (!clientOpen && Drive.hasClient()) { Spacer(Modifier.height(4.dp)); Note("Google shows \"This app isn't verified\" on your own sign-in page: press Advanced, then Go to SYED Cloud.") }
    }
    removing?.let { a ->
        Dialog(a.email, { removing = null }, "Remove", {
            val keepParts = GdSpace.snap.all.any { n -> n.parts.any { it.store == a.id } }
            Drive.remove(a.id); removing = null
            if (keepParts) err = "Removed. Files with pieces on this account can't be opened until you add it again."
        }, danger = true) {
            Text("Remove this account from SYED Cloud? Files already kept there stay in that Drive, but SYED Cloud can't open them until you add the account again.", color = cs.onSurfaceVariant)
            SoftButton("Sign in again instead", {
                removing = null; AutoLock.hold = true
                scope.launch { try { Drive.signIn(act) } catch (e: Exception) { err = e.message ?: "Sign-in failed" } }
            }, icon = Icons.Filled.Login)
        }
    }
}

@Composable
fun ClientSetup(onSaved: () -> Unit) {
    var id by remember { mutableStateOf(Prefs.gClientId) }
    var secret by remember { mutableStateOf(Prefs.gClientSecret) }
    Text("One-time setup", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
    Note("Google needs your own sign-in key. In console.cloud.google.com: make a project, turn on \"Google Drive API\", set the consent screen to External and press Publish app, then make an OAuth client ID of type \"Desktop app\". Paste its client ID and secret here.")
    Spacer(Modifier.height(8.dp))
    Field(id, { id = it.trim() }, "Client ID")
    Spacer(Modifier.height(8.dp))
    Field(secret, { secret = it.trim() }, "Client secret", secret = true)
    Spacer(Modifier.height(10.dp))
    SoftButton("Save", { Prefs.gClientId = id; Prefs.gClientSecret = secret; onSaved() }, icon = Icons.Filled.Check, color = Teal,
        enabled = id.endsWith(".apps.googleusercontent.com") && secret.isNotBlank())
}
