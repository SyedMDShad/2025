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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
    var startHour by remember { mutableIntStateOf(Prefs.i(ctx, "startHour", 0)) }
    var units by remember { mutableStateOf(Prefs.s(ctx, "units", "bytes")) }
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
                ChipRow(
                    listOf("system" to "System", "light" to "Light", "dark" to "Dark", "amoled" to "AMOLED"),
                    UiState.theme
                ) { UiState.theme = it; Prefs.put(ctx, "theme", it) }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                SwitchRow(L.t("Show today's usage", "আজকের ব্যবহার দেখান"), "", "notifUsage", true)
                SwitchRow(L.t("Show signal %", "সিগন্যাল % দেখান"), "", "notifSignal", true)
                SwitchRow(L.t("Hide on lock screen", "লক স্ক্রিনে লুকান"), "", "hideLock", false)
                Text(L.t("Speed units", "স্পিড ইউনিট"), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                ChipRow(listOf("bytes" to "Bytes/s (KB/s, MB/s)", "bits" to "Bits/s (Kbps, Mbps)"), units) { units = it; Prefs.put(ctx, "units", it) }
                Text(L.t("Notification tap opens", "নোটিফিকেশনে ট্যাপ করলে খুলবে"), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                ChipRow(listOf("app" to L.t("Usage", "ব্যবহার"), "network" to L.t("Network", "নেটওয়ার্ক")), tap) { tap = it; Prefs.put(ctx, "tap", it) }
            }
        }
        item {
            NCard {
                Title(L.t("Data & billing", "ডেটা ও বিলিং"))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(L.t("Day starts at hour", "দিন শুরু হয় ঘণ্টায়"), modifier = Modifier.weight(1f), fontSize = 14.sp)
                    OutlinedButton(onClick = { startHour = (startHour + 23) % 24; Prefs.put(ctx, "startHour", startHour) }) { Text("−") }
                    Text("  $startHour:00  ", fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = { startHour = (startHour + 1) % 24; Prefs.put(ctx, "startHour", startHour) }) { Text("+") }
                }
                Text(L.t("Change this before you have history; old days keep the old boundary.", "ইতিহাস জমার আগেই বদলান; পুরনো দিনগুলো আগের সীমা ধরেই থাকে।"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        item {
            NCard {
                Title(L.t("Sync (phone ↔ PC ↔ web)", "সিঙ্ক (ফোন ↔ পিসি ↔ ওয়েব)"))
                Text(
                    L.t("Create a PRIVATE GitHub repo, then a fine-grained token with Contents read/write for that repo only. Each device writes data/<name>.json; every device reads all.",
                        "একটি PRIVATE GitHub repo বানান, তারপর শুধু ওই repo-র জন্য Contents read/write দিয়ে fine-grained token বানান। প্রতিটি ডিভাইস data/<name>.json লেখে, সবাই সব পড়ে।"),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PrefText("Repo (owner/name)", "syncRepo")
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
                    L.t("All settings are free. History is kept forever in a local database and, with sync, in your private repo. Planned: band lock via Shizuku, per-app alerts, speed-test history, widgets.",
                        "সব সেটিংস ফ্রি। ইতিহাস ফোনের ডেটাবেসে চিরকাল থাকে, সিঙ্ক চালু থাকলে আপনার private repo-তেও। আসছে: Shizuku দিয়ে band lock, অ্যাপ-ভিত্তিক অ্যালার্ট, স্পিডটেস্ট হিস্ট্রি, উইজেট।"),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
