package bd.shad.islam

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

@SuppressLint("MissingPermission")
suspend fun findLocation(ctx: Context): Location? {
    val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) || it == LocationManager.PASSIVE_PROVIDER }
    val last = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    if (last != null && System.currentTimeMillis() - last.time < 20 * 60_000L) return last
    if (Build.VERSION.SDK_INT >= 30) {
        val p = providers.firstOrNull { it != LocationManager.PASSIVE_PROVIDER }
        if (p != null) {
            val fresh = withTimeoutOrNull(15_000) {
                suspendCancellableCoroutine<Location?> { cont ->
                    lm.getCurrentLocation(p, null, ContextCompat.getMainExecutor(ctx)) { cont.resume(it) }
                }
            }
            if (fresh != null) return fresh
        }
    }
    return last
}

@Composable
fun SettingsScreen() {
    val app = LocalApp.current
    val s = app.settings
    val ctx = LocalContext.current
    val eds = remember(Library.version) { runCatching { Lib.quranEditions(ctx) }.getOrDefault(emptyList()) }
    val scope = rememberCoroutineScope()
    val up = app.update
    var locMsg by remember { mutableStateOf("") }
    var finding by remember { mutableStateOf(false) }
    var askLoc by remember { mutableIntStateOf(0) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) askLoc++ else locMsg = "Location was not allowed. Pick a place from the list instead."
    }
    LaunchedEffect(askLoc) {
        if (askLoc == 0) return@LaunchedEffect
        finding = true; locMsg = ""
        s.autoLoc = true
        Loc.refresh(ctx, s, force = true)
        finding = false
        locMsg = Loc.msg
    }

    // Alerts, silent mode and the widget follow any change to the place or the times.
    LaunchedEffect(s.placeId, s.asrShafi, s.adjust, s.myLat, s.myLon) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            PrayerAlerts.schedule(ctx); AutoSilent.schedule(ctx); runCatching { PrayerWidget.refresh(ctx) }
        }
    }
    Page {
        item { PageHeader("Settings", "", app.nav::back) }
        item {
            SectionLabel("Language")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassChip("English", s.lang == "en", { s.lang = "en"; Lang.bn = false }, Modifier.weight(1f))
                GlassChip("বাংলা", s.lang == "bn", { s.lang = "bn"; Lang.bn = true }, Modifier.weight(1f))
            }
        }

        item {
            SectionLabel("Theme")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Palettes.forEach { p ->
                    val on = ThemeState.id == p.id
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clip(RoundedCornerShape(18.dp)).clickable { s.theme = p.id; ThemeState.id = p.id }.padding(6.dp)) {
                        Box(Modifier.size(50.dp).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(p.soft, p.mid, p.main)))
                            .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.onBackground else Color.White.copy(alpha = 0.6f), CircleShape),
                            contentAlignment = Alignment.Center) {
                            if (on) Icon(Icons.Filled.Check, null, tint = Color.White)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(tr(p.name), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("system" to "Like the phone", "light" to "Light", "dark" to "Dark").forEach { (k, l) ->
                    GlassChip(l, ThemeState.mode == k, { s.themeMode = k; ThemeState.mode = k }, Modifier.weight(1f), compact = true)
                }
            }
        }

        item { SectionLabel("Place for prayer times") }
        item {
            val on = s.autoLoc
            GroupRow(first = true, last = false, onClick = {
                if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) askLoc++
                else permLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }) {
                Bubble(Icons.Filled.MyLocation, size = 36.dp, filled = on)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("Follow my phone's location"), style = MaterialTheme.typography.titleMedium)
                    SmallNote(if (finding || Loc.busy) tr("Finding…") else if (on && !s.myLat.isNaN()) s.myName.ifBlank { "%.3f, %.3f".format(s.myLat, s.myLon) } + " · " + tr("updates by itself")
                        else tr("Updates by itself wherever you are"))
                }
                if (on) Icon(Icons.Filled.Check, tr("Selected"), tint = MaterialTheme.colorScheme.primary)
            }
        }
        items(Places.size) { i ->
            val p = Places[i]
            val sel = !s.autoLoc && s.placeId == p.id
            GroupRow(first = false, last = i == Places.lastIndex, onClick = { s.placeId = p.id; s.autoLoc = false }) {
                Bubble(Icons.Filled.Place, size = 36.dp, filled = sel)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr(p.name), style = MaterialTheme.typography.titleMedium)
                    SmallNote(tr(p.area))
                }
                if (sel) Icon(Icons.Filled.Check, "Selected", tint = MaterialTheme.colorScheme.primary)
            }
        }
        item {
            if (locMsg.isNotBlank()) SmallNote(tr(locMsg), Modifier.padding(start = 6.dp, top = 8.dp), MaterialTheme.colorScheme.error)
            else SmallNote(tr("Picking a place from the list stops the automatic location."), Modifier.padding(start = 6.dp, top = 8.dp))
        }

        item {
            SectionLabel("Hijri date")
            GlassCard {
                Text(HijriCal.of(placeNow(s).toLocalDate(), s.hijriAdjust).text, style = MaterialTheme.typography.titleMedium)
                SmallNote("If the date in Bangladesh differs after the moon sighting, move it here.")
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (-2..2).forEach { d -> GlassChip(if (d > 0) "+$d" else "$d", s.hijriAdjust == d, { s.hijriAdjust = d }, Modifier.weight(1f), compact = true) }
                }
            }
        }

        item {
            SectionLabel("Reading")
            GlassCard {
                Stepper("Arabic size", s.arabicSize, 18, 44, 2) { s.arabicSize = it }
                SoftDivider(Modifier.padding(vertical = 10.dp))
                Stepper("Text size", s.textSize, 12, 24, 1) { s.textSize = it }
                SoftDivider(Modifier.padding(vertical = 10.dp))
                ArabicText("بِسْمِ ٱللَّهِ", s.arabicSize, quran = true)
                BodyText("আল্লাহর নামে · In the name of Allah", s.textSize)
            }
            Spacer(Modifier.height(12.dp))
            SwitchRow("Bangla pronunciation", "Shown large under the Arabic (approximate)", s.showPron, true, false) { s.showPron = it }
            SwitchRow("Quran in Bangla", trName(s.bnEdition, eds, "bn"), s.showBangla, false, false) { s.showBangla = it }
            SwitchRow("Quran in English", trName(s.enEdition, eds, "en"), s.showEnglish, false, false) { s.showEnglish = it }
            SwitchRow("Hadith in Arabic", "", s.hadithArabic, false, false) { s.hadithArabic = it }
            SwitchRow("Hadith in Bangla", "", s.hadithBangla, false, false) { s.hadithBangla = it }
            SwitchRow("Hadith in English", "", s.hadithEnglish, false, false) { s.hadithEnglish = it }
            SwitchRow("24-hour time", "", s.use24h, false, true) { s.use24h = it }
        }

        item {
            SectionLabel("Quran translation")
            SmallNote("More translations come with the Islamic library.", Modifier.padding(start = 6.dp, bottom = 8.dp))
            val bnList = listOf("") + eds.filter { it.lang == "bn" }.map { it.id }
            val enList = listOf("") + eds.filter { it.lang == "en" }.map { it.id }
            bnList.forEachIndexed { i, id ->
                GroupRow(first = i == 0, last = i == bnList.lastIndex, onClick = { s.bnEdition = id }) {
                    Text(trName(id, eds, "bn"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (s.bnEdition == id) Icon(Icons.Filled.Check, tr("Selected"), tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(10.dp))
            enList.forEachIndexed { i, id ->
                GroupRow(first = i == 0, last = i == enList.lastIndex, onClick = { s.enEdition = id }) {
                    Text(trName(id, eds, "en"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (s.enEdition == id) Icon(Icons.Filled.Check, tr("Selected"), tint = MaterialTheme.colorScheme.primary)
                }
            }
        }

        item {
            SectionLabel("Asr time")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassChip("Hanafi (later)", !s.asrShafi, { s.asrShafi = false }, Modifier.weight(1f))
                GlassChip("Shafi, Maliki, Hanbali", s.asrShafi, { s.asrShafi = true }, Modifier.weight(1f))
            }
            SmallNote("Hanafi Asr starts when a shadow is twice its length. Most people in Bangladesh follow it.", Modifier.padding(start = 6.dp, top = 8.dp))
        }

        item {
            SectionLabel("Adjust prayer times")
            val o = s.offsets()
            PrayerNames.forEachIndexed { i, name ->
                GroupRow(first = i == 0, last = i == PrayerNames.lastIndex) {
                    Text(tr(name), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    GlassCircleButton(Icons.Filled.Remove, tr("Earlier"), { s.setOffset(i, o[i] - 1) }, size = 36.dp)
                    Text((if (o[i] > 0) "+" else "") + num(o[i]) + " " + tr("min"), style = MaterialTheme.typography.titleSmall,
                        textAlign = TextAlign.Center, modifier = Modifier.width(78.dp))
                    GlassCircleButton(Icons.Filled.Add, tr("Later"), { s.setOffset(i, o[i] + 1) }, size = 36.dp)
                }
            }
            SmallNote("Moves a time by up to 30 minutes, for example to match your mosque. Alerts, silent mode and the widget use the new times.",
                Modifier.padding(start = 6.dp, top = 8.dp))
            if (o.any { it != 0 }) GhostButton("Reset to calculated times", { s.adjust = "" }, Modifier.padding(top = 8.dp), icon = Icons.Filled.Refresh)
        }

        item {
            SectionLabel("Islamic library")
            if (Library.ready(ctx)) GlassCard {
                Text(tr("On this phone"), style = MaterialTheme.typography.titleMedium)
                SmallNote(num("%.0f".format(Library.sizeOnPhone(ctx) / 1048576.0)) + " MB · " + tr("works without internet"))
            } else LibraryCard()
        }

        item { SectionLabel("Reciter (needs internet)") }
        items(Reciters.size) { i ->
            val r = Reciters[i]
            GroupRow(first = i == 0, last = i == Reciters.lastIndex, onClick = { s.reciter = r.id }) {
                Bubble(Icons.Filled.RecordVoiceOver, size = 36.dp, filled = s.reciter == r.id)
                Spacer(Modifier.width(14.dp))
                Text(r.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (s.reciter == r.id) Icon(Icons.Filled.Check, "Selected", tint = MaterialTheme.colorScheme.primary)
            }
        }

        item {
            SectionLabel("App update")
            GlassCard {
                Text("Islam " + num(BuildConfig.VERSION_NAME), style = MaterialTheme.typography.titleMedium)
                SmallNote("Your bookmarks, downloaded books and settings stay after every update.")
                Spacer(Modifier.height(14.dp))
                val rel = up.newRelease
                if (rel != null) {
                    Text(tr("A new version is ready") + " (" + num("%.1f".format(rel.size / 1048576.0)) + " MB)", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    if (up.progress >= 0f) LinearProgressIndicator(progress = { up.progress }, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
                    else PrimaryButton("Download and install", { up.install(ctx, scope) }, icon = Icons.Filled.SystemUpdate)
                } else {
                    GhostButton(if (up.busy) "Checking…" else "Check for update", { up.check(scope, manual = true) }, icon = Icons.Filled.Refresh)
                }
                if (up.msg.isNotBlank()) SmallNote(up.msg, Modifier.padding(top = 10.dp))
            }
        }

        item {
            SectionLabel("About")
            GroupRow(first = true, last = true, onClick = { app.nav.go(Route.Sources) }) {
                Bubble(Icons.Filled.Info, size = 36.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("Sources and credits"), style = MaterialTheme.typography.titleMedium)
                    SmallNote("Where the Quran, hadith and audio come from")
                }
                Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { DevCredit(); PageSpace() }
    }
}

@Composable
fun Stepper(label: String, value: Int, min: Int, max: Int, step: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(tr(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        GlassCircleButton(Icons.Filled.Remove, "Smaller $label", { onChange((value - step).coerceAtLeast(min)) }, size = 38.dp)
        Text("$value", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(44.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        GlassCircleButton(Icons.Filled.Add, "Bigger $label", { onChange((value + step).coerceAtMost(max)) }, size = 38.dp)
    }
}

@Composable
fun SwitchRow(title: String, sub: String, checked: Boolean, first: Boolean, last: Boolean, onChange: (Boolean) -> Unit) {
    GroupRow(first = first, last = last, onClick = { onChange(!checked) }) {
        Column(Modifier.weight(1f)) {
            Text(tr(title), style = MaterialTheme.typography.titleMedium)
            if (sub.isNotBlank()) SmallNote(sub)
        }
        AccentSwitch(checked, onChange, title)
    }
}

@Composable
fun SourcesScreen() {
    val app = LocalApp.current
    val rows = listOf(
        "Quran text" to "Uthmani script from the Tanzil Project (tanzil.net), used under its terms: the text is kept unchanged.",
        "Bangla Quran" to "Translation by Muhiuddin Khan, from Tanzil. More Bangla and English translations in the library come from the open Quran API by Fawaz Ahmed (Unlicense), each under its translator's name.",
        "English Quran" to "Saheeh International translation, from Tanzil.",
        "Tafsir" to "Tafsir Ibn Kathir (Bangla, Tawheed Publication), Tafsir Abu Bakr Zakaria (King Fahd Complex), the short Mukhtasar tafsir and Tafsir Ibn Kathir in English, from the open tafsir collection by spa5k (quran.com texts). Shown unchanged.",
        "Hadith books" to "Arabic, Bangla and English texts of the hadith books from the open Hadith API by Fawaz Ahmed (public domain, Unlicense). Grades are shown as given there, with the scholar who graded them.",
        "Hadith explained" to "HadeethEnc.com, the Encyclopedia of Translated Prophetic Hadiths: Bangla translation, explanation, lessons and word meanings, shown without changes.",
        "Recitation" to "Streamed from EveryAyah and the Islamic Network audio library. Nothing is stored on the phone.",
        "Guides and history" to "The salah, wudu and Ramadan guides follow the Hanafi school and name the Quran ayah or hadith behind each point. The history pages are short summaries; years are approximate.",
        "Prayer times" to "Calculated on the phone with the University of Islamic Sciences, Karachi method (Fajr and Isha at 18°). Asr is Hanafi unless you choose otherwise in Settings. Bangladesh places use Bangladesh time.",
        "Hijri date" to "Umm al-Qura calendar moved one day back by default to match moon sighting in Bangladesh. You can change it in Settings.",
        "Arabic font" to "Amiri and Amiri Quran by Khaled Hosny, SIL Open Font License 1.1.",
    )
    Page {
        item { PageHeader("Sources and credits", "", app.nav::back) }
        items(rows.size) { i ->
            GlassCard(Modifier.padding(bottom = 10.dp), padding = 16.dp) {
                Text(tr(rows[i].first), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                BodyText(tr(rows[i].second), 14, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            SmallNote("If you find any mistake in the text, please tell the developer so it can be fixed.", Modifier.padding(start = 6.dp, top = 6.dp))
            DevCredit(); PageSpace()
        }
    }
}


/** Name of a Quran translation: "" is the one built into the app. */
fun trName(id: String, eds: List<Edition>, lang: String): String {
    if (id.isBlank()) return if (lang == "bn") (if (Lang.bn) "মুহিউদ্দীন খান (অ্যাপে আছে)" else "Muhiuddin Khan (built in)")
        else (if (Lang.bn) "সহীহ ইন্টারন্যাশনাল (অ্যাপে আছে)" else "Saheeh International (built in)")
    val e = eds.firstOrNull { it.id == id } ?: return id
    return translatorName(e)
}

/** Translator names as Bangla readers know them. */
fun translatorName(e: Edition): String {
    val k = e.id.lowercase()
    val bn = Lang.bn
    val known = listOf(
        "muhiuddin" to ("মুহিউদ্দীন খান" to "Muhiuddin Khan"),
        "zohurul" to ("জহুরুল হক" to "Zohurul Hoque"),
        "zakaria" to ("আবু বকর যাকারিয়া" to "Abu Bakr Zakaria"),
        "taisir" to ("তাইসীরুল কুরআন" to "Taisirul Quran"),
        "mujibur" to ("শাইখ মুজিবুর রহমান" to "Sheikh Mujibur Rahman"),
        "rawai" to ("রাওয়াইউল বায়ান" to "Rawai Al-bayan"),
        "usmani" to ("মুফতি তাকি উসমানী" to "Mufti Taqi Usmani"),
        "pickthall" to ("পিকথল" to "Pickthall"),
        "yusufali" to ("ইউসুফ আলী" to "Yusuf Ali"),
        "sahih" to ("সহীহ ইন্টারন্যাশনাল" to "Saheeh International"),
    )
    known.firstOrNull { it.first in k }?.let { return if (bn) it.second.first else it.second.second }
    return e.author.ifBlank { e.name.ifBlank { e.id } }
}
