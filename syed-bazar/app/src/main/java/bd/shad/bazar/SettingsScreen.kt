package bd.shad.bazar

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.SystemUpdate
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File

@Composable
fun SettingsScreen(nav: Nav, updates: UpdateState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            Toaster.show(text?.let { Repo.restore(it) } ?: t("এটা SYED Bazar-এর ব্যাকআপ ফাইল না।", "This is not a SYED Bazar backup file."))
        }
    }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item {
            Text(t("সেটিংস", "Settings"), style = Type.h1.copy(fontWeight = FontWeight.ExtraBold),
                modifier = Modifier.statusBarsPadding().padding(start = 2.dp, top = 10.dp, bottom = 4.dp))
        }
        item {
            Panel {
                RowHead(Icons.Outlined.Language, t("ভাষা", "Language"), C.Sky)
                Spacer(Modifier.height(12.dp))
                Segmented(listOf("বাংলা", "English"), if (Lang.bangla) 0 else 1, { Repo.setBangla(it == 0) })
            }
        }
        item {
            Panel(pad = PaddingValues(vertical = 4.dp)) {
                LinkRow(Icons.Outlined.Place, t("এলাকা", "Areas"), Repo.areas.joinToString(", ") { it.name }, C.Green) { nav.open(Screen.Areas) }
                Hairline(Modifier.padding(start = 64.dp))
                LinkRow(Icons.Outlined.People, t("কার জন্য বাজার", "Who bazars are for"), Repo.profiles.joinToString(", ") { it.icon + " " + it.name }, C.Plum) { nav.open(Screen.Profiles) }
                Hairline(Modifier.padding(start = 64.dp))
                LinkRow(Icons.Outlined.Sell, t("দাম কোথা থেকে আসে", "Where prices come from"),
                    t("তোলা হয়েছে ", "Collected ") + Fmt.whenAgo(Prices.updated), C.Turmeric) { nav.open(Screen.Sources) }
            }
        }
        item {
            Panel {
                RowHead(Icons.Outlined.SystemUpdate, t("অ্যাপ আপডেট", "App update"), C.Teal)
                Spacer(Modifier.height(8.dp))
                Text(t("এখনকার সংস্করণ ", "This version ") + digits(BuildConfig.VERSION_NAME), style = Type.small.copy(fontWeight = FontWeight.SemiBold))
                Text(t("আপডেট হলেও আপনার সব লিস্ট, দাম আর হিসাব থেকে যায়।", "Updates keep all your lists, prices and spending."), style = Type.small, color = P.ink2)
                Spacer(Modifier.height(12.dp))
                val rel = updates.newRelease
                when {
                    updates.progress >= 0f -> {
                        LinearProgressIndicator(progress = { updates.progress }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), color = P.primary, trackColor = P.surface2)
                        Spacer(Modifier.height(6.dp)); Muted(t("নামানো হচ্ছে…", "Downloading…"))
                    }
                    rel != null -> PrimaryButton(t("নতুন সংস্করণ বসান ", "Install version ") + digits("1.0.${rel.build}"), { updates.install(ctx, scope) }, Modifier.fillMaxWidth(), color = P.accent, onColor = Color.White)
                    else -> SoftButton(if (updates.busy) t("দেখছে…", "Checking…") else t("আপডেট আছে কিনা দেখুন", "Check for update"), { updates.check(scope, manual = true) }, Modifier.fillMaxWidth())
                }
                if (updates.msg.isNotEmpty()) { Spacer(Modifier.height(8.dp)); Muted(updates.msg) }
            }
        }
        item {
            Panel {
                RowHead(Icons.Outlined.Backup, t("ব্যাকআপ", "Backup"), C.Rose)
                Spacer(Modifier.height(8.dp))
                Text(t("ফোনে প্রতিদিন নিজে থেকেই একটা কপি থাকে (শেষ ৩০ দিন)। চাইলে ফাইল বানিয়ে Drive বা অন্য কোথাও রাখতে পারেন।",
                    "A copy is kept on the phone every day (last 30 days). You can also keep a file on Drive or elsewhere."), style = Type.small, color = P.ink2)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SoftButton(t("ফাইল পাঠান", "Share file"), {
                        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
                        val f = File(dir, "syed-bazar-backup-" + Clock.today() + ".json"); f.writeText(Repo.toJson().toString(1))
                        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), t("ব্যাকআপ পাঠান", "Share backup")))
                    }, Modifier.weight(1f), icon = Icons.Outlined.Backup)
                    SoftButton(t("ফেরান", "Restore"), { importer.launch(arrayOf("application/json", "*/*")) }, Modifier.weight(1f), icon = Icons.Outlined.Restore, color = P.ink, bg = P.surface2)
                }
            }
        }
        item { Credit() }
    }
}

@Composable
private fun RowHead(icon: ImageVector, title: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(color.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(title, style = Type.title)
    }
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, sub: String, color: Color, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().press(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(color.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.title)
            Text(sub, style = Type.small, color = P.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = P.ink3)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AreasScreen(nav: Nav) {
    var edit by remember { mutableStateOf<Area?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("এলাকা", "Areas"), t("প্রতিটা এলাকার দাম আলাদা থাকে", "Each area keeps its own prices"), onBack = { nav.back() })
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            items(Repo.areas, key = { it.id }) { a ->
                Panel(onClick = { edit = a }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(a.name + "  ·  " + a.kindName, style = Type.title)
                            if (a.note.isNotBlank()) Text(a.note, style = Type.small, color = P.ink2)
                        }
                        if (a.id == Repo.areaId) Tag(t("বাছাই করা", "Selected"))
                    }
                }
            }
            item { SoftButton(t("নতুন এলাকা", "New area"), { edit = Area(newId(), "", "", "", "village") }, Modifier.fillMaxWidth(), icon = Icons.Filled.Add) }
        }
    }
    edit?.let { a ->
        var bn by remember(a.id) { mutableStateOf(a.bn) }
        var en by remember(a.id) { mutableStateOf(a.en) }
        var note by remember(a.id) { mutableStateOf(a.note) }
        var kind by remember(a.id) { mutableStateOf(a.kind) }
        val exists = Repo.areas.any { it.id == a.id }
        AlertDialog(
            onDismissRequest = { edit = null }, containerColor = P.surface,
            title = { Text(if (exists) t("এলাকা বদলান", "Edit area") else t("নতুন এলাকা", "New area"), style = Type.h2) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(bn, { bn = it }, t("নাম (বাংলা)", "Name (Bangla)"))
                    Field(en, { en = it }, t("নাম (ইংরেজি)", "Name (English)"))
                    Field(note, { note = it }, t("কোন কোন জায়গা ধরা হবে", "Places it covers"))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("city", "town", "village").forEach { k -> Chip(Area("", "", "", "", k).kindName, k == kind, { kind = k }) }
                    }
                    if (exists && Repo.areas.size > 1) SoftButton(t("এলাকা সরান (আগের লিস্ট থাকবে)", "Remove area (old lists stay)"),
                        { Repo.deleteArea(a.id); edit = null }, icon = Icons.Outlined.Delete, color = P.bad, bg = P.badSoft)
                }
            },
            confirmButton = {
                TextButton({
                    val b = bn.trim().ifEmpty { en.trim() }; val e = en.trim().ifEmpty { bn.trim() }
                    if (b.isNotEmpty()) { Repo.upsertArea(a.copy(bn = b, en = e, note = note.trim(), kind = kind)); edit = null }
                }) { Text(t("রাখুন", "Save"), color = P.primary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton({ edit = null }) { Text(t("বাতিল", "Cancel"), color = P.ink2) } }
        )
    }
}

private val PROFILE_ICONS = listOf("🏠", "🕌", "👨‍👩‍👧", "👴", "👵", "🧕", "👦", "🏢", "🎉", "🐄", "🛒", "❤️")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfilesScreen(nav: Nav) {
    var edit by remember { mutableStateOf<Profile?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("কার জন্য বাজার", "Who bazars are for"), t("প্রতিটা লিস্ট আর খরচ একটা প্রোফাইলে যায়", "Each list and its spending goes under a profile"), onBack = { nav.back() })
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            items(Repo.profiles, key = { it.id }) { p ->
                val mine = Repo.lists.filter { it.profileId == p.id && it.status != "draft" }
                Panel(onClick = { edit = p }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(C.Plum.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Text(p.icon, fontSize = 24.sp) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = Type.title)
                            Text(digits("${mine.size}") + t("টা বাজার · আজীবন ", " bazars · all time ") + Fmt.money(mine.sumOf { it.spent }), style = Type.small, color = P.ink2)
                        }
                    }
                }
            }
            item { SoftButton(t("নতুন প্রোফাইল", "New profile"), { edit = Profile(newId(), "", "👨‍👩‍👧") }, Modifier.fillMaxWidth(), icon = Icons.Filled.Add) }
        }
    }
    edit?.let { p ->
        var name by remember(p.id) { mutableStateOf(p.name) }
        var icon by remember(p.id) { mutableStateOf(p.icon) }
        val exists = Repo.profiles.any { it.id == p.id }
        AlertDialog(
            onDismissRequest = { edit = null }, containerColor = P.surface,
            title = { Text(if (exists) t("প্রোফাইল বদলান", "Edit profile") else t("নতুন প্রোফাইল", "New profile"), style = Type.h2) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(name, { name = it }, t("নাম (যেমন বাসা, মাদ্রাসা, আব্বু)", "Name (e.g. Home, Madrasa, Father)"))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PROFILE_ICONS.forEach { ic -> Chip(ic, ic == icon, { icon = ic }) }
                    }
                    if (exists) {
                        if (Repo.canDeleteProfile(p.id)) SoftButton(t("প্রোফাইল মুছুন", "Delete profile"), { Repo.deleteProfile(p.id); edit = null },
                            icon = Icons.Outlined.Delete, color = P.bad, bg = P.badSoft)
                        else Muted(t("এই প্রোফাইলে বাজারের হিসাব আছে, তাই মোছা যাবে না।", "This profile has spending saved, so it can't be deleted."), size = 12)
                    }
                }
            },
            confirmButton = { TextButton({ if (name.isNotBlank()) { Repo.upsertProfile(p.copy(name = name.trim(), icon = icon)); edit = null } }) { Text(t("রাখুন", "Save"), color = P.primary, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton({ edit = null }) { Text(t("বাতিল", "Cancel"), color = P.ink2) } }
        )
    }
}

/** Where prices come from and how they are checked. */
@Composable
fun SourcesScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        TopBar(t("দাম কোথা থেকে আসে", "Where prices come from"), t("তোলা হয়েছে ", "Collected ") + Fmt.whenAgo(Prices.updated), onBack = { nav.back() })
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            item {
                Panel {
                    Text(t("প্রতিদিন দুবার", "Twice a day"), style = Type.title)
                    Spacer(Modifier.height(4.dp))
                    Text(t("রাত ১টা আর দুপুর ১টায় (বাংলাদেশ সময়) নতুন দাম তোলা হয়। অ্যাপ খুললে নিজেই নতুন দাম নিয়ে আসে।",
                        "New prices are collected at 1 AM and 1 PM (Bangladesh time). The app fetches them by itself when you open it."), style = Type.small, color = P.ink2)
                    Spacer(Modifier.height(12.dp))
                    SoftButton(if (Prices.busy) t("আনছে…", "Fetching…") else t("এখনই নতুন দাম আনুন", "Fetch prices now"), { refreshPrices(ctx, scope) }, Modifier.fillMaxWidth())
                }
            }
            items(Prices.sources, key = { it.key }) { s ->
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(SHOP_NAMES[s.key] ?: s.name, style = Type.title, modifier = Modifier.weight(1f))
                        Tag(if (s.ok) t("চালু", "Working") else t("এবার পড়া যায়নি", "Not read this time"), if (s.ok) C.Green else P.bad)
                    }
                    Text(digits("${s.count}") + t("টা জিনিসের দাম", " items with prices") + " · " + Fmt.whenAgo(s.time), style = Type.small, color = P.ink2)
                }
            }
            item {
                Panel(color = P.surface2) {
                    Text(t("কীভাবে মিলিয়ে দেখা হয়", "How prices are checked"), style = Type.title)
                    Spacer(Modifier.height(6.dp))
                    Text(t("• আপনার কথামতো শুধু স্বপ্নের দাম আর সরকারি (কৃষি বিপণন অধিদপ্তর) দাম নেওয়া হয়।\n• খোলা সবজি-মাছের সাথে প্যাকেটের চিপস বা মসলা কখনো মেলানো হয় না।\n• সরকারি দামের চেয়ে অনেক বেশি বা কম কোনো দাম বাদ পড়ে।\n• নিশ্চিত দাম না পেলে ঘর ফাঁকা থাকে; আন্দাজে কোনো দাম বসানো হয় না।\n• লিস্টে কেনা দাম দিলে আপনার এলাকার দাম নিজে থেকে শেখে (ইচ্ছা হলে)।",
                        "• As you asked, only Shwapno and government (DAM) prices are used.\n• Loose vegetables and fish are never matched with packets of chips or spice.\n• A price far from the government rate is dropped.\n• Without a sure price the space stays blank; nothing is guessed.\n• Prices you enter when ticking items teach the app your area's price (optional)."),
                        style = Type.small, color = P.ink2)
                }
            }
        }
    }
}
