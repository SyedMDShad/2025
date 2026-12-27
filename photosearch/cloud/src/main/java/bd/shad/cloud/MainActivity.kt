package bd.shad.cloud

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.Dispatchers
import bd.shad.skin.press
import bd.shad.skin.sunk
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Locks the screen again after the app has been away for the chosen time. */
object AutoLock {
    private var awayAt = 0L
    @Volatile var hold = false   // a picker or the browser is open for us: don't lock
    fun observe() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) { awayAt = System.currentTimeMillis() }
            override fun onStart(owner: LifecycleOwner) {
                val m = Prefs.autoLockMin
                if (hold) { hold = false; return }
                if (awayAt > 0 && m >= 0 && System.currentTimeMillis() - awayAt >= m * 60_000L) Vault.unlocked = false
            }
        })
    }
}

class MainActivity : FragmentActivity() {
    val shared = mutableStateOf<List<Uri>>(emptyList())
    val openTab = mutableIntStateOf(-1)

    override fun onCreate(savedInstanceState: Bundle?) {
        CloudPart.start(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) { AutoLock.observe(); cleanCache() }
        handle(intent)
        setContent {
            var theme by remember { mutableIntStateOf(Prefs.theme) }
            CloudTheme(theme) { Root(this, onTheme = { theme = it; Prefs.theme = it }) }
        }
    }

    override fun onStart() { super.onStart(); if (Tg.hasApi() && !Prefs.demo) Tg.start() }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    private fun handle(i: Intent?) {
        i ?: return
        if (i.hasExtra("tab")) openTab.intValue = i.getIntExtra("tab", 0)
        val uris = when (i.action) {
            Intent.ACTION_SEND -> listOfNotNull(if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM))
            Intent.ACTION_SEND_MULTIPLE -> (if (Build.VERSION.SDK_INT >= 33) i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) else @Suppress("DEPRECATION") i.getParcelableArrayListExtra(Intent.EXTRA_STREAM)) ?: emptyList()
            else -> emptyList()
        }
        if (uris.isNotEmpty()) shared.value = uris
    }

    /** Opened files (decrypted copies) are removed when the app starts. */
    private fun cleanCache() {
        bg.launch { listOf("preview", "share").forEach { java.io.File(cacheDir, it).deleteRecursively() } }
    }

    fun askNotify() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 5)
    }

    fun canBio() = BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    fun bio(ok: () -> Unit) {
        if (!canBio() || Vault.master == null) return
        val p = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { ok() }
        })
        p.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Cloud").setNegativeButtonText("Use lock code")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK).build())
    }
}

/** A page shown over the tabs. */
sealed class Page {
    data class Preview(val space: String, val id: String) : Page()
    data object Stats : Page()
}

@Composable
fun Root(act: MainActivity, onTheme: (Int) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        NebulaBackground()
        when {
            !Vault.exists -> SetupScreen()
            !Vault.unlocked -> LockScreen(act)
            else -> Home(act, onTheme)
        }
    }
}

@Composable
fun SetupScreen() {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val err = when {
        code.isNotEmpty() && code.length < 6 -> "Use at least 6 characters."
        again.isNotEmpty() && again != code -> "The two codes are not the same."
        else -> ""
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(22.dp)) {
        Spacer(Modifier.height(36.dp))
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(MainBrush), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.CloudQueue, null, tint = OnBrush, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text("Cloud", style = MaterialTheme.typography.displaySmall, color = cs.onBackground)
        Text("Your own storage on Telegram and Google Drive. Every file is locked on this phone before it leaves.",
            style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(26.dp))
        Panel(Modifier.fillMaxWidth()) {
            Text("Make a lock code", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
            Spacer(Modifier.height(10.dp))
            Field(code, { code = it }, "Lock code", secret = true)
            Spacer(Modifier.height(8.dp))
            Field(again, { again = it }, "Type it again", secret = true)
            if (err.isNotEmpty()) { Spacer(Modifier.height(6.dp)); Note(err, color = Danger) }
            Spacer(Modifier.height(12.dp))
            Note("Nobody can open your files without this code, not even the developer. If you forget it, the files can't be opened. Please write it down somewhere safe.")
            Spacer(Modifier.height(16.dp))
            BigButton("Create lock code", {
                busy = true
                scope.launch {
                    withContext(Dispatchers.Default) { Vault.create(code) }
                    Spaces.all.forEach { it.reload() }
                    busy = false
                }
            }, Modifier.fillMaxWidth(), enabled = code.length >= 6 && code == again, busy = busy, icon = Icons.Filled.Lock)
        }
        Spacer(Modifier.height(14.dp))
        Note("Used Cloud before on another phone? Make a code here. After you sign in, the app asks for your old code once and brings all your files back.",
            Modifier.padding(horizontal = 6.dp))
    }
}

@Composable
fun LockScreen(act: MainActivity) {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var wrong by remember { mutableStateOf(false) }
    val bioOk = Prefs.bio && act.canBio() && Vault.master != null
    LaunchedEffect(Unit) { if (bioOk) act.bio { Vault.unlocked = true } }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(78.dp).clip(CircleShape).background(MainBrush), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Lock, null, tint = OnBrush, modifier = Modifier.size(36.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text("Cloud is locked", style = MaterialTheme.typography.titleLarge, color = cs.onBackground)
        Spacer(Modifier.height(20.dp))
        Field(code, { code = it; wrong = false }, "Lock code", secret = true)
        if (wrong) { Spacer(Modifier.height(6.dp)); Note("That code is not right.", color = Danger) }
        Spacer(Modifier.height(16.dp))
        BigButton("Unlock", {
            busy = true
            scope.launch {
                val ok = withContext(Dispatchers.Default) { Vault.check(code) }
                busy = false
                if (ok) { Spaces.all.forEach { it.reload() }; Vault.unlocked = true } else wrong = true
            }
        }, Modifier.fillMaxWidth(), enabled = code.isNotEmpty(), busy = busy)
        if (bioOk) {
            Spacer(Modifier.height(12.dp))
            SoftButton("Use fingerprint", { act.bio { Vault.unlocked = true } }, icon = Icons.Filled.Fingerprint)
        }
    }
}

enum class HomeTab(val label: String, val icon: ImageVector) {
    TG("Telegram", Icons.Filled.Send), GD("Drive", Icons.Filled.Cloud), TR("Transfers", Icons.Filled.SwapVert), SET("Settings", Icons.Filled.Settings)
}

@Composable
fun Home(act: MainActivity, onTheme: (Int) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var page by remember { mutableStateOf<Page?>(null) }
    val update = remember { UpdateState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { update.check(scope, manual = false) }
    val want by act.openTab
    LaunchedEffect(want) { if (want >= 0) { tab = want; act.openTab.intValue = -1 } }
    BackHandler(enabled = page != null || tab != 0) { if (page != null) page = null else tab = 0 }
    val shared by act.shared

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Box(Modifier.weight(1f)) {
                when (val p = page) {
                    is Page.Preview -> PreviewScreen(act, Spaces.byKey(p.space), p.id) { page = null }
                    Page.Stats -> StatsScreen { page = null }
                    null -> when (HomeTab.entries[tab]) {
                        HomeTab.TG -> TelegramTab(act) { s, id -> page = Page.Preview(s, id) }
                        HomeTab.GD -> DriveTab(act) { s, id -> page = Page.Preview(s, id) }
                        HomeTab.TR -> TransfersTab()
                        HomeTab.SET -> SettingsTab(act, update, onTheme) { page = Page.Stats }
                    }
                }
            }
            if (page == null) BottomBar(tab) { tab = it }
        }
        if (shared.isNotEmpty()) ShareInDialog(act, shared) { act.shared.value = emptyList(); if (it >= 0) tab = 2 }
    }
}

@Composable
fun BottomBar(tab: Int, onTab: (Int) -> Unit) {
    val s = bd.shad.skin.Skin.now
    val d = dark()
    Row(
        if (s != null) Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp) else Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).clip(RoundedCornerShape(26.dp))
            .background(if (d) Color(0xFF141C36).copy(alpha = 0.94f) else Color.White.copy(alpha = 0.96f)).padding(6.dp),
        horizontalArrangement = Arrangement.SpaceAround
    ) {
        HomeTab.entries.forEachIndexed { i, t ->
            val sel = i == tab
            val n = if (t == HomeTab.TR) Transfers.active else 0
            Column(
                if (s != null) Modifier.weight(1f).press { onTab(i) }.padding(vertical = 4.dp).semantics { contentDescription = t.label } else Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(if (sel) cs.primary.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable { onTab(i) }.padding(vertical = 8.dp).semantics { contentDescription = t.label },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                BadgedBox(badge = { if (n > 0) Badge(containerColor = Mint, contentColor = Color(0xFF00382F)) { Text("$n") } }) {
                    Box(if (s != null && sel) Modifier.size(54.dp, 32.dp).sunk(s, 16.dp, 3.dp) else if (s != null) Modifier.size(54.dp, 32.dp) else Modifier, contentAlignment = Alignment.Center) { Icon(t.icon, null, tint = if (sel) cs.primary else cs.onSurfaceVariant, modifier = Modifier.size(22.dp)) }
                }
                Text(t.label, style = MaterialTheme.typography.labelMedium, color = if (sel && s != null) s.text else if (sel) cs.primary else cs.onSurfaceVariant)
            }
        }
    }
}

/** Files shared from another app: pick where they go. */
@Composable
fun ShareInDialog(act: MainActivity, uris: List<Uri>, done: (Int) -> Unit) {
    val opts = listOf(Spaces.tg, Spaces.gd).filter { it.ready }
    if (opts.isEmpty()) {
        Dialog("Not connected yet", { done(-1) }, "OK", { done(-1) }, dismiss = "") {
            Text("Connect Telegram or a Google account first, then share the files again.")
        }
        return
    }
    var pick by remember { mutableStateOf(opts.first()) }
    Dialog("Upload ${uris.size} file(s)", { done(-1) }, "Upload", {
        act.askNotify()
        Transfers.uploadCopies(pick, "", uris) {}
        done(1)
    }) {
        Text("They go to the top folder. You can move them after.", color = cs.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { opts.forEach { s -> Pill(s.title, pick == s) { pick = s } } }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val s = bd.shad.skin.Skin.now
        Box(if (s != null) Modifier.size(72.dp).sunk(s, 24.dp, 4.dp) else Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(cs.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = cs.primary, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = cs.onBackground, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
