package bd.shad.bazar

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File

@Composable
fun SettingsScreen(nav: Nav, updates: UpdateState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf("") }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            msg = text?.let { Repo.restore(it) } ?: t("এটা SYED Bazar-এর ব্যাকআপ ফাইল না।", "This is not a SYED Bazar backup file.")
        }
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(headerBrush()).statusBarsPadding().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(t("সেটিংস", "Settings"), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            item { SectionTitle(t("ভাষা", "Language")) }
            item {
                Card {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("বাংলা", Lang.bangla, { Repo.setBangla(true) })
                        Pill("English", !Lang.bangla, { Repo.setBangla(false) })
                    }
                }
            }
            item { SectionTitle(t("এলাকা ও প্রোফাইল", "Areas and profiles")) }
            item {
                Card(onClick = { nav.open(Screen.Areas) }) {
                    Text("📍 " + t("এলাকা", "Areas"), fontWeight = FontWeight.SemiBold)
                    Muted(Repo.areas.joinToString(", ") { it.name })
                }
            }
            item {
                Card(onClick = { nav.open(Screen.Profiles) }) {
                    Text("👥 " + t("কার জন্য বাজার (প্রোফাইল)", "Who bazars are for (profiles)"), fontWeight = FontWeight.SemiBold)
                    Muted(Repo.profiles.joinToString(", ") { it.icon + " " + it.name })
                }
            }
            item { SectionTitle(t("দাম", "Prices")) }
            item {
                Card(onClick = { nav.open(Screen.Sources) }) {
                    Text("🕐 " + t("দাম আপডেট হয় প্রতিদিন রাত ১টা আর দুপুর ১টায়", "Prices update daily at 1 AM and 1 PM"), fontWeight = FontWeight.SemiBold)
                    Muted(t("শেষ আপডেট: ", "Last update: ") + Fmt.whenAgo(Prices.updated))
                    Muted(t("কোন দোকান থেকে দাম আসে দেখুন ›", "See which shops prices come from ›"))
                }
            }
            item { SectionTitle(t("অ্যাপ আপডেট", "App update")) }
            item {
                Card {
                    Text(t("এখনকার সংস্করণ: ", "This version: ") + digits(BuildConfig.VERSION_NAME), fontWeight = FontWeight.SemiBold)
                    Muted(t("আপডেট হলেও আপনার সব লিস্ট, দাম আর হিসাব থেকে যায়।", "Updates keep all your lists, prices and spending."))
                    Spacer(Modifier.height(10.dp))
                    val rel = updates.newRelease
                    if (updates.progress >= 0f) {
                        LinearProgressIndicator(progress = { updates.progress }, modifier = Modifier.fillMaxWidth())
                        Muted(t("নামানো হচ্ছে…", "Downloading…"))
                    } else if (rel != null) {
                        BigButton(t("নতুন সংস্করণ বসান", "Install the new version") + " (" + digits("1.0.${rel.build}") + ")", { updates.install(ctx, scope) }, color = C.Mango)
                    } else {
                        SmallButton(if (updates.busy) t("দেখছে…", "Checking…") else t("আপডেট আছে কিনা দেখুন", "Check for update"), { updates.check(scope, manual = true) }, filled = true)
                    }
                    if (updates.msg.isNotEmpty()) { Spacer(Modifier.height(6.dp)); Muted(updates.msg) }
                }
            }
            item { SectionTitle(t("ব্যাকআপ", "Backup")) }
            item {
                Card {
                    Muted(t("ফোনে প্রতিদিন নিজে থেকেই একটা কপি থাকে (শেষ ৩০ দিন)। চাইলে ফাইল বানিয়ে Drive বা অন্য কোথাও রাখতে পারেন।", "A copy is kept on the phone every day (last 30 days). You can also make a file and keep it on Drive or elsewhere."))
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallButton(t("ব্যাকআপ ফাইল পাঠান", "Share backup file"), {
                            val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
                            val f = File(dir, "syed-bazar-backup-" + Clock.today() + ".json"); f.writeText(Repo.toJson().toString(1))
                            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, uri)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), t("ব্যাকআপ পাঠান", "Share backup")))
                        }, filled = true)
                        SmallButton(t("ফাইল থেকে ফেরান", "Restore from file"), { importer.launch(arrayOf("application/json", "*/*")) })
                    }
                    if (msg.isNotEmpty()) { Spacer(Modifier.height(6.dp)); Text(msg, color = cs.primary) }
                }
            }
            item { Credit() }
        }
    }
}

@Composable
fun AreasScreen(nav: Nav) {
    var edit by remember { mutableStateOf<Area?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("এলাকা", "Areas"), t("প্রতিটা এলাকার দাম আলাদা থাকে", "Each area keeps its own prices"), onBack = { nav.back() })
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            items(Repo.areas, key = { it.id }) { a ->
                Card(onClick = { edit = a }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("📍 " + a.name + "  ·  " + a.kindName, fontWeight = FontWeight.Bold)
                            if (a.note.isNotBlank()) Muted(a.note)
                        }
                        if (a.id == Repo.areaId) Tag(t("এখন বাছাই করা", "Selected"), C.Leaf)
                    }
                }
            }
            item { BigButton(t("+ নতুন এলাকা", "+ New area"), { edit = Area(newId(), "", "", "", "village") }) }
        }
    }
    edit?.let { a ->
        var bn by remember(a.id) { mutableStateOf(a.bn) }
        var en by remember(a.id) { mutableStateOf(a.en) }
        var note by remember(a.id) { mutableStateOf(a.note) }
        var kind by remember(a.id) { mutableStateOf(a.kind) }
        val exists = Repo.areas.any { it.id == a.id }
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text(if (exists) t("এলাকা বদলান", "Edit area") else t("নতুন এলাকা", "New area")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextIn(bn, { bn = it }, t("নাম (বাংলা)", "Name (Bangla)"))
                    TextIn(en, { en = it }, t("নাম (ইংরেজি)", "Name (English)"))
                    TextIn(note, { note = it }, t("কোন কোন জায়গা ধরা হবে", "Places it covers"))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("city", "town", "village")) { k -> Pill(Area("", "", "", "", k).kindName, k == kind, { kind = k }) }
                    }
                    if (exists && Repo.areas.size > 1) Row(Modifier.clickable { Repo.deleteArea(a.id); edit = null }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Delete, null, tint = C.Chili); Spacer(Modifier.width(6.dp)); Text(t("এলাকা সরান (আগের লিস্ট থাকবে)", "Remove area (old lists stay)"), color = C.Chili)
                    }
                }
            },
            confirmButton = {
                TextButton({
                    val b = bn.trim().ifEmpty { en.trim() }; val e = en.trim().ifEmpty { bn.trim() }
                    if (b.isNotEmpty()) { Repo.upsertArea(a.copy(bn = b, en = e, note = note.trim(), kind = kind)); edit = null }
                }) { Text(t("রাখুন", "Save")) }
            },
            dismissButton = { TextButton({ edit = null }) { Text(t("বাতিল", "Cancel")) } }
        )
    }
}

private val PROFILE_ICONS = listOf("🏠", "🕌", "👨‍👩‍👧", "👴", "👵", "🧕", "👦", "🏢", "🎉", "🐄", "🛒", "❤️")

@Composable
fun ProfilesScreen(nav: Nav) {
    var edit by remember { mutableStateOf<Profile?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("কার জন্য বাজার", "Who bazars are for"), t("প্রতিটা লিস্ট আর খরচ কোন প্রোফাইলে যাবে", "Each list and its spending goes under a profile"), onBack = { nav.back() })
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            items(Repo.profiles, key = { it.id }) { p ->
                val count = Repo.lists.count { it.profileId == p.id && it.status != "draft" }
                val spent = Repo.lists.filter { it.profileId == p.id && it.status != "draft" }.sumOf { it.spent }
                Card(onClick = { edit = p }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(p.icon, 44, C.Plum)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Muted(digits("$count") + t("টা বাজার · আজীবন ", " bazars · all time ") + Fmt.money(spent))
                        }
                    }
                }
            }
            item { BigButton(t("+ নতুন প্রোফাইল", "+ New profile"), { edit = Profile(newId(), "", "👨‍👩‍👧") }) }
        }
    }
    edit?.let { p ->
        var name by remember(p.id) { mutableStateOf(p.name) }
        var icon by remember(p.id) { mutableStateOf(p.icon) }
        val exists = Repo.profiles.any { it.id == p.id }
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text(if (exists) t("প্রোফাইল বদলান", "Edit profile") else t("নতুন প্রোফাইল", "New profile")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextIn(name, { name = it }, t("নাম (যেমন বাসা, মাদ্রাসা, আব্বু)", "Name (e.g. Home, Madrasa, Father)"))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) { items(PROFILE_ICONS) { ic -> Pill(ic, ic == icon, { icon = ic }) } }
                    if (exists) {
                        if (Repo.canDeleteProfile(p.id)) Row(Modifier.clickable { Repo.deleteProfile(p.id); edit = null }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Delete, null, tint = C.Chili); Spacer(Modifier.width(6.dp)); Text(t("প্রোফাইল মুছুন", "Delete profile"), color = C.Chili)
                        } else Muted(t("এই প্রোফাইলে বাজারের হিসাব আছে, তাই মোছা যাবে না।", "This profile has spending saved, so it can't be deleted."), size = 12)
                    }
                }
            },
            confirmButton = { TextButton({ if (name.isNotBlank()) { Repo.upsertProfile(p.copy(name = name.trim(), icon = icon)); edit = null } }) { Text(t("রাখুন", "Save")) } },
            dismissButton = { TextButton({ edit = null }) { Text(t("বাতিল", "Cancel")) } }
        )
    }
}

/** Where prices come from, and which shops could not be read. */
@Composable
fun SourcesScreen(nav: Nav) {
    val notRead = listOf(
        "chaldal" to t("দাম ওদের অ্যাপের ভেতরে লোড হয়, খোলা পাতায় থাকে না", "prices load inside their app, not on open pages"),
        "meena" to t("দাম ওদের অ্যাপের ভেতরে লোড হয়, খোলা পাতায় থাকে না", "prices load inside their app, not on open pages"),
        "arogga" to t("দাম ওদের অ্যাপের ভেতরে লোড হয়, খোলা পাতায় থাকে না", "prices load inside their app, not on open pages"),
        "aarong" to t("খোলা পাতায় দাম দেখায় না", "no prices on open pages"),
        "foodpanda" to t("স্বয়ংক্রিয় দেখা আটকে দেয়", "blocks automatic reading"),
    )
    Column(Modifier.fillMaxSize()) {
        TopBar(t("দামের উৎস", "Price sources"), t("শেষ আপডেট: ", "Last update: ") + Fmt.whenAgo(Prices.updated), onBack = { nav.back() })
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            item { Muted(t("প্রতিদিন রাত ১টা আর দুপুর ১টায় (বাংলাদেশ সময়) দোকানগুলোর খোলা পাতা থেকে দাম তোলা হয়। কোনো দোকান সেদিন না খুললে তার আগের আসল দাম থাকে, “পুরনো দাম” লেখা থাকে। আন্দাজে কোনো দাম বসানো হয় না।",
                "Every day at 1 AM and 1 PM (Bangladesh time) prices are read from the shops' open pages. If a shop can't be read that time, its last real prices stay, marked “old”. No price is guessed.")) }
            items(Prices.sources, key = { it.key }) { s ->
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(SHOP_NAMES[s.key] ?: s.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Tag(if (s.ok) t("চালু", "Working") else t("এবার পড়া যায়নি", "Not read this time"), if (s.ok) C.Leaf else C.Chili)
                    }
                    Muted(digits("${s.count}") + t("টা জিনিসের দাম", " items with prices") + " · " + Fmt.whenAgo(s.time), size = 12)
                }
            }
            item { SectionTitle(t("যেগুলো থেকে দাম আনা যাচ্ছে না", "Shops that can't be read now")) }
            items(notRead) { (k, why) -> Card { Text(SHOP_NAMES[k] ?: k, fontWeight = FontWeight.SemiBold); Muted(why, size = 12) } }
            item { Credit() }
        }
    }
}
