package bd.shad.kitchen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(update: UpdateState, onTheme: (Int) -> Unit, onENumbers: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var theme by remember { mutableIntStateOf(Prefs.theme) }
    var online by remember { mutableStateOf(Prefs.onlineLookup) }
    var backupMsg by remember { mutableStateOf("") }
    val deleted = Repo.deletedStarters()

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = Repo.backupText()
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess
            }
            backupMsg = if (ok) L.t("Backup saved.", "ব্যাকআপ সেভ হয়েছে।") else L.t("Could not save the backup.", "ব্যাকআপ সেভ করা গেল না।")
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull() }
            backupMsg = if (text != null && Repo.restore(text)) L.t("Backup restored: ${Repo.mine.size} of your recipes, ${Repo.shopping.size} shopping items.", "ব্যাকআপ ফেরানো হয়েছে: আপনার ${Repo.mine.size}টি রেসিপি, বাজারের ${Repo.shopping.size}টি জিনিস।")
            else L.t("This file is not a SYED Kitchen backup.", "এটি SYED Kitchen-এর ব্যাকআপ ফাইল নয়।")
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle(L.t("Settings", "সেটিংস"))

        SectionLabel(L.t("Language", "ভাষা"))
        GlassCard {
            Segmented(listOf("বাংলা", "English"), if (L.bn) 0 else 1, { L.set(it == 0) })
        }

        SectionLabel(L.t("Look", "দেখতে"))
        GlassCard {
            Text(L.t("Theme", "থিম"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Segmented(listOf(L.t("Phone", "ফোনের মতো"), L.t("Light", "লাইট"), L.t("Dark", "ডার্ক")), theme, { theme = it; onTheme(it) })
        }

        SectionLabel(L.t("Halal Check", "হালাল যাচাই"))
        GlassCard(padding = 14.dp) {
            SettingRow(Icons.Filled.Language, L.t("Look up barcodes online", "বারকোড অনলাইনে খুঁজুন"), L.t("Uses Open Food Facts, a free food database. Works with a VPN on.", "Open Food Facts নামের ফ্রি খাবারের ডাটাবেস ব্যবহার করে। VPN চালু থাকলেও চলে।"),
                trailing = { KSwitch(online) { online = it; Prefs.onlineLookup = it } })
            SoftDivider()
            SettingRow(Icons.AutoMirrored.Filled.MenuBook, L.t("E-number list", "ই-নম্বরের তালিকা"), L.t("${HalalDb.eNumbers.size} additives, works offline", "${HalalDb.eNumbers.size}টি উপাদান, ইন্টারনেট ছাড়াই চলে"), onClick = onENumbers)
            Spacer(Modifier.height(4.dp))
            SmallNote(L.t("The offline list follows common halal certifier guidance. Scholars differ on some items, so those are marked doubtful. Results are guidance only; the halal logo or a scholar has the final word.", "অফলাইন তালিকাটি প্রচলিত হালাল সার্টিফায়ারদের নির্দেশনা মেনে তৈরি। কিছু বিষয়ে আলেমদের মতভেদ আছে, সেগুলো সন্দেহজনক দেখানো হয়েছে। ফলাফল শুধু নির্দেশনা; শেষ কথা হালাল লোগো বা আলেমের।"))
        }

        SectionLabel(L.t("Recipes", "রেসিপি"))
        GlassCard(padding = 14.dp) {
            SettingRow(Icons.Filled.Restaurant, L.t("Recipes", "রেসিপি"), L.t("${Starters.all.size} come with the app, ${Repo.mine.size} of your own", "${Starters.all.size}টি অ্যাপের সাথে, ${Repo.mine.size}টি নিজের"))
            if (deleted.isNotEmpty()) {
                SoftDivider()
                SettingRow(Icons.Filled.Restore, L.t("Bring back deleted recipes", "মুছে ফেলা রেসিপি ফিরিয়ে আনুন"), L.t("${deleted.size} recipes that came with the app", "অ্যাপের সাথে আসা ${deleted.size}টি রেসিপি"),
                    onClick = { Repo.restoreStarters(); backupMsg = "" })
            }
        }

        SectionLabel(L.t("Backup", "ব্যাকআপ"))
        GlassCard {
            SmallNote(L.t("Your recipes, favourites, shopping list and past checks stay on this phone and are kept when the app updates. A backup file lets you move them to a new phone. Photos are not in the backup file.", "আপনার রেসিপি, প্রিয়, বাজারের তালিকা আর আগের যাচাই এই ফোনেই থাকে, অ্যাপ আপডেট হলেও থেকে যায়। ব্যাকআপ ফাইল দিয়ে নতুন ফোনে নেওয়া যায়। ছবি ব্যাকআপ ফাইলে থাকে না।"))
            Spacer(Modifier.height(12.dp))
            GhostButton(L.t("Save a backup file", "ব্যাকআপ ফাইল সেভ করুন"), {
                exporter.launch("SYED-Kitchen-backup-" + SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date()) + ".json")
            }, icon = Icons.Filled.Upload)
            Spacer(Modifier.height(10.dp))
            GhostButton(L.t("Restore from a backup file", "ব্যাকআপ ফাইল থেকে ফেরান"), { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }, icon = Icons.Filled.Download)
            if (backupMsg.isNotBlank()) SmallNote(backupMsg, Modifier.padding(top = 10.dp))
        }

        SectionLabel(L.t("App update", "অ্যাপ আপডেট"))
        GlassCard {
            SettingRow(Icons.Filled.SystemUpdate, "SYED Kitchen", L.t("Version ${BuildConfig.VERSION_NAME}", "ভার্সন ${BuildConfig.VERSION_NAME}"))
            Spacer(Modifier.height(6.dp))
            val nr = update.newRelease
            when {
                update.progress >= 0f -> {
                    LinearProgressIndicator(progress = { update.progress }, modifier = Modifier.fillMaxWidth(), color = Terracotta)
                    SmallNote(L.t("Downloading… ${(update.progress * 100).toInt()}%", "ডাউনলোড হচ্ছে… ${(update.progress * 100).toInt()}%"), Modifier.padding(top = 6.dp))
                }
                nr != null -> PrimaryButton(L.t("Install version 1.0.${nr.build}", "ভার্সন 1.0.${nr.build} ইনস্টল করুন"), { update.install(ctx, scope) }, icon = Icons.Filled.Download)
                else -> GhostButton(if (update.busy) L.t("Checking…", "দেখা হচ্ছে…") else L.t("Check for update", "আপডেট আছে কি না দেখুন"), { update.check(scope, manual = true) }, icon = Icons.Filled.Refresh)
            }
            if (update.msg.isNotBlank()) SmallNote(update.msg, Modifier.padding(top = 8.dp))
            SmallNote(L.t("Updates install over this version. Your data stays.", "আপডেট এই ভার্সনের ওপরেই বসবে। আপনার সব তথ্য থেকে যাবে।"), Modifier.padding(top = 8.dp))
        }

        Spacer(Modifier.height(26.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Developed by Syed MD Shad", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
            Text("Shad.Linux@Gmail.Com", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("+8801756684429", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TabBarSpace()
    }
}
