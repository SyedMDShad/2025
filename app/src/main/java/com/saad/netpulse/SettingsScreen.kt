package com.saad.netpulse

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun SwitchRow(title: String, desc: String, key: String, def: Boolean, onChange: (Boolean) -> Unit = {}) {
    val ctx = LocalContext.current
    var v by remember { mutableStateOf(Prefs.b(ctx, key, def)) }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (desc.isNotEmpty()) Text(desc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = v, onCheckedChange = { v = it; Prefs.put(ctx, key, it); onChange(it) })
    }
}

@Composable
fun PrefText(label: String, key: String, password: Boolean = false) {
    val ctx = LocalContext.current
    var v by remember { mutableStateOf(Prefs.s(ctx, key)) }
    OutlinedTextField(
        value = v, onValueChange = { v = it; Prefs.put(ctx, key, it) }, label = { Text(label) }, singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
    )
}

/** Number stored in MB but typed in GB. */
@Composable
fun PrefGb(label: String, key: String) {
    val ctx = LocalContext.current
    val init = Prefs.l(ctx, key, 0L) / 1024L
    var v by remember { mutableStateOf(if (init == 0L) "" else init.toString()) }
    OutlinedTextField(
        value = v, singleLine = true, label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        onValueChange = { t ->
            v = t.filter { it.isDigit() }
            Prefs.put(ctx, key, (v.toLongOrNull() ?: 0L) * 1024L)
        },
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
    )
}

@Composable
fun PrefInt(label: String, key: String) {
    val ctx = LocalContext.current
    val init = Prefs.l(ctx, key, 0L)
    var v by remember { mutableStateOf(if (init == 0L) "" else init.toString()) }
    OutlinedTextField(
        value = v, singleLine = true, label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        onValueChange = { t ->
            v = t.filter { it.isDigit() }
            Prefs.put(ctx, key, v.toLongOrNull() ?: 0L)
        },
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
    )
}

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var units by remember { mutableStateOf(Prefs.s(ctx, "units", "auto")) }
    var tap by remember { mutableStateOf(Prefs.s(ctx, "tap", "app")) }
    var packStart by remember { mutableStateOf(Prefs.s(ctx, "packStart", "")) }

    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(Sync.buildJson(ctx).toByteArray()) }
            status = "Backup saved"
        }
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(Sync.toCsv(ctx).toByteArray()) }
            status = "CSV saved"
        }
    }
    val importJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            val txt = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            status = try {
                if (txt == null) "Cannot read file" else "Imported ${Sync.mergeJson(ctx, txt, true)} days"
            } catch (t: Throwable) {
                "Import failed: ${t.message}"
            }
        }
    }

    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            NCard {
                Title(L.t("Appearance", "চেহারা"))
                Text(L.t("Style", "স্টাইল"), fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
                ChipRow(
                    listOf("glass" to "Glass (iOS)", "classic" to "Classic", "flat" to "Flat"),
                    UiState.style
                ) { UiState.style = it; Prefs.put(ctx, "style", it) }
                Text(L.t("Theme", "থিম"), fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                ChipRow(
                    listOf("system" to "System", "light" to "Light", "dark" to "Dark", "amoled" to "AMOLED"),
                    UiState.theme
                ) { UiState.theme = it; Prefs.put(ctx, "theme", it) }
                Text(L.t("Accent colour", "অ্যাকসেন্ট রং"), fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    accents.forEachIndexed { i, c ->
                        Box(Modifier.size(34.dp).clip(CircleShape).background(c).clickable { UiState.accent = i; Prefs.put(ctx, "accent", i) })
                    }
                }
                Text(L.t("Language", "ভাষা"), fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                ChipRow(listOf("en" to "English", "bn" to "বাংলা"), if (UiState.bn) "bn" else "en") {
                    UiState.bn = it == "bn"; Prefs.put(ctx, "lang", it)
                }
            }
        }
        item {
            NCard {
                Title(L.t("Speed notification", "স্পিড নোটিফিকেশন"))
                SwitchRow(L.t("Run in background", "ব্যাকগ্রাউন্ডে চালু রাখুন"), L.t("Live speed + today usage in notification", "নোটিফিকেশনে লাইভ স্পিড ও আজকের ব্যবহার"), "svc", true) {
                    if (it) Boot.startService(ctx) else Boot.stopService(ctx)
                }
                SwitchRow(L.t("Speed in status bar icon", "স্ট্যাটাস বার আইকনে স্পিড"), "", "iconSpeed", true)
                SwitchRow(L.t("Hide on lock screen", "লক স্ক্রিনে লুকান"), "", "hideLock", false)
                Text(L.t("Speed unit", "স্পিড ইউনিট"), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                ChipRow(listOf("auto" to "Auto", "kbs" to "KB/s", "mbps" to "Mbps"), units) { units = it; Prefs.put(ctx, "units", it) }
                Text(L.t("Notification tap opens", "নোটিফিকেশনে ট্যাপ করলে খুলবে"), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                ChipRow(listOf("app" to L.t("Usage", "ব্যবহার"), "network" to L.t("Network", "নেটওয়ার্ক")), tap) { tap = it; Prefs.put(ctx, "tap", it) }
            }
        }
        item {
            NCard {
                Title(L.t("Data & billing", "ডেটা ও বিলিং"))
                Text(L.t("Day runs 12:00 AM to 11:59 PM; month starts on the 1st at 12:00 AM.", "দিন চলে রাত ১২:০০ থেকে ১১:৫৯ পর্যন্ত; মাস শুরু ১ তারিখ রাত ১২:০০-এ।"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SwitchRow(L.t("Alert at 80% and 100%", "৮০% ও ১০০% হলে অ্যালার্ট"), "", "alerts", true)
                PrefGb(L.t("Monthly mobile limit (GB, 0 = off)", "মাসিক মোবাইল লিমিট (GB, 0 = বন্ধ)"), "limitMb")
                Text(L.t("Data pack tracker", "ডেটা প্যাক ট্র্যাকার"), fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                PrefGb(L.t("Pack size (GB)", "প্যাক সাইজ (GB)"), "packMb")
                PrefInt(L.t("Validity (days)", "মেয়াদ (দিন)"), "packDays")
                OutlinedTextField(
                    value = packStart, singleLine = true, label = { Text(L.t("Pack start date (yyyy-mm-dd)", "প্যাক শুরুর তারিখ (yyyy-mm-dd)")) },
                    onValueChange = { packStart = it; Prefs.put(ctx, "packStart", it) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                )
                OutlinedButton(onClick = { packStart = LocalDate.now().toString(); Prefs.put(ctx, "packStart", packStart) }) {
                    Text(L.t("Pack started today", "প্যাক আজ শুরু"))
                }
            }
        }
        item { BlockCard() }
        item {
            NCard {
                Title(L.t("Network", "নেটওয়ার্ক"))
                Text(
                    L.t("Tower distance works automatically. Optional: a free OpenCellID key (opencellid.org) adds exact tower positions.",
                        "টাওয়ারের দূরত্ব নিজে নিজেই হয়। ঐচ্ছিক: opencellid.org-এর বিনামূল্যের key দিলে টাওয়ারের সঠিক অবস্থান পাওয়া যায়।"),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PrefText("OpenCellID API key", "ocidKey")
            }
        }
        item {
            NCard {
                Title(L.t("Sync (phone + PC + web)", "সিঙ্ক (ফোন + PC + ওয়েব)"))
                Text(
                    L.t("1) Tap the button, press Generate token on GitHub, copy it. 2) Paste below. NetPulse creates a PRIVATE repo 'netpulse-data' by itself.",
                        "১) বাটনে চাপুন, GitHub-এ Generate token চাপুন, কপি করুন। ২) নিচে paste করুন। NetPulse নিজেই PRIVATE repo 'netpulse-data' বানিয়ে নেবে।"),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = {
                    try {
                        ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                            Uri.parse("https://github.com/settings/tokens/new?scopes=repo&description=NetPulse"))
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (t: Throwable) {
                    }
                }, modifier = Modifier.padding(top = 6.dp)) { Text(L.t("Get GitHub token (1 tap)", "GitHub token আনুন (১ ট্যাপ)")) }
                PrefText("Token", "syncToken", password = true)
                PrefText(L.t("Device name", "ডিভাইসের নাম"), "device")
                SwitchRow(L.t("Auto sync (every few hours)", "অটো সিঙ্ক (কয়েক ঘণ্টা পরপর)"), "", "autoSync", true)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        status = "…"
                        scope.launch { val r = withContext(Dispatchers.IO) { Sync.syncAll(ctx) }; status = r }
                    }) { Text(L.t("Sync now", "এখনই সিঙ্ক")) }
                }
                if (status.isNotEmpty()) Text(status, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item {
            NCard {
                Title(L.t("Backup", "ব্যাকআপ"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { exportJson.launch("netpulse-backup.json") }) { Text(L.t("Export JSON", "JSON এক্সপোর্ট")) }
                    OutlinedButton(onClick = { importJson.launch(arrayOf("*/*")) }) { Text(L.t("Import", "ইমপোর্ট")) }
                }
                OutlinedButton(onClick = { exportCsv.launch("netpulse-usage.csv") }, modifier = Modifier.padding(top = 6.dp)) {
                    Text(L.t("Export CSV", "CSV এক্সপোর্ট"))
                }
            }
        }
        item {
            val ver = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (t: Throwable) { "" }
            NCard {
                Title("NetPulse $ver")
                Text(
                    L.t("All settings are free. History is kept forever on the phone, in Download/NetPulse (auto backup) and, with sync, in your private repo.",
                        "সব সেটিংস ফ্রি। ইতিহাস ফোনে চিরকাল থাকে, Download/NetPulse-এ অটো ব্যাকআপ হয়, আর সিঙ্ক চালু থাকলে আপনার private repo-তেও।"),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Text("Developed by Syed MD Shad", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text("Shad.Linux@Gmail.Com", fontSize = 13.sp)
                Text("+8801756684429", fontSize = 13.sp)
            }
        }
        item { DevFooter() }
    }
}

@Composable
fun BlockCard() {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    var msg by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(2000); tick++ } }
    val running = remember(tick) { Blocker.running() }
    val granted = remember(tick) { Blocker.granted() }
    val blocked = remember(tick, msg) { Prefs.b(ctx, "blockedByUs", false) }
    NCard {
        Title(L.t("Auto block mobile data", "মোবাইল ডেটা অটো ব্লক"))
        Text(
            L.t("Set a GB limit. When the SIM pack usage reaches it, NetPulse turns mobile data off by itself (and back on when usage is below the limit). It counts from the pack start date above, else from the 1st of the month. Android only allows this through Shizuku.",
                "একটা GB লিমিট দিন। SIM প্যাকের ব্যবহার সেই লিমিটে পৌঁছালে NetPulse নিজে মোবাইল ডেটা বন্ধ করবে (লিমিটের নিচে নামলে আবার চালু)। গোনা শুরু উপরের প্যাক শুরুর তারিখ থেকে, না থাকলে মাসের ১ তারিখ থেকে। Android এটা শুধু Shizuku দিয়েই দেয়।"),
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        PrefGb(L.t("Block at (GB, 0 = off)", "ব্লক হবে (GB, 0 = বন্ধ)"), "blockMb")
        KvRow("Shizuku", when {
            !Blocker.installed(ctx) && !running -> L.t("not installed", "ইনস্টল নেই")
            !running -> L.t("not running – start it", "চালু নেই – চালু করুন")
            !granted -> L.t("running – permission needed", "চালু – অনুমতি দরকার")
            else -> L.t("ready ✓", "প্রস্তুত ✓")
        }, if (granted) Color(0xFF2E9E4F) else Color(0xFFE0A100))
        if (blocked) KvRow(L.t("Status", "অবস্থা"), L.t("Mobile data is OFF (limit reached)", "মোবাইল ডেটা বন্ধ (লিমিট শেষ)"), Color(0xFFE5483B))
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!running) {
                OutlinedButton(onClick = { Blocker.openShizuku(ctx) }) { Text(L.t("Open Shizuku", "Shizuku খুলুন")) }
            } else if (!granted) {
                Button(onClick = { Blocker.request() }) { Text(L.t("Allow NetPulse", "অনুমতি দিন")) }
            } else {
                OutlinedButton(onClick = {
                    msg = if (Blocker.setData(false)) { Prefs.put(ctx, "blockedByUs", true); "OFF" } else "Failed"
                }) { Text(L.t("Block now", "এখনই ব্লক")) }
                OutlinedButton(onClick = {
                    msg = if (Blocker.setData(true)) { Prefs.put(ctx, "blockedByUs", false); "ON" } else "Failed"
                }) { Text(L.t("Unblock", "চালু করুন")) }
            }
        }
        if (msg.isNotEmpty()) Text(msg, fontSize = 12.sp)
    }
}
