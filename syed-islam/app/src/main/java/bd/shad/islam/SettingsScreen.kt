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
import androidx.compose.foundation.layout.*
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

    Page {
        item { PageHeader("Settings", "", app.nav::back) }
        item {
            SectionLabel("Language")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassChip("English", s.lang == "en", { s.lang = "en"; Lang.bn = false }, Modifier.weight(1f))
                GlassChip("বাংলা", s.lang == "bn", { s.lang = "bn"; Lang.bn = true }, Modifier.weight(1f))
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
            SwitchRow("Quran in Bangla", "Muhiuddin Khan", s.showBangla, false, false) { s.showBangla = it }
            SwitchRow("Quran in English", "Saheeh International", s.showEnglish, false, false) { s.showEnglish = it }
            SwitchRow("Hadith in Arabic", "", s.hadithArabic, false, false) { s.hadithArabic = it }
            SwitchRow("Hadith in Bangla", "", s.hadithBangla, false, false) { s.hadithBangla = it }
            SwitchRow("Hadith in English", "", s.hadithEnglish, false, false) { s.hadithEnglish = it }
            SwitchRow("24-hour time", "", s.use24h, false, true) { s.use24h = it }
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
                Text("SYED Islam ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
                SmallNote("Your bookmarks, downloaded books and settings stay after every update.")
                Spacer(Modifier.height(14.dp))
                val rel = up.newRelease
                if (rel != null) {
                    Text("Version 1.0.${rel.build} is ready (%.1f MB).".format(rel.size / 1048576.0), style = MaterialTheme.typography.bodyMedium)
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
        "Bangla Quran" to "Translation by Muhiuddin Khan, from Tanzil.",
        "English Quran" to "Saheeh International translation, from Tanzil.",
        "Hadith" to "Arabic, Bangla and English texts from the open Hadith API by Fawaz Ahmed (public domain, Unlicense). Grades are shown as given there.",
        "Recitation" to "Streamed from EveryAyah and the Islamic Network audio library. Nothing is stored on the phone.",
        "Duas, guides and history" to "Written for this app from the Quran and the hadith books named under each item. The salah and wudu guides follow the Hanafi school.",
        "Prayer times" to "Calculated on the phone with the University of Islamic Sciences, Karachi method (Fajr and Isha at 18°) and Hanafi Asr. Bangladesh places use Bangladesh time.",
        "Hijri date" to "Umm al-Qura calendar moved one day back by default to match moon sighting in Bangladesh. You can change it in Settings.",
        "Arabic font" to "Amiri and Amiri Quran by Khaled Hosny, SIL Open Font License 1.1.",
    )
    Page {
        item { PageHeader("Sources and credits", "", app.nav::back) }
        items(rows.size) { i ->
            GlassCard(Modifier.padding(bottom = 10.dp), padding = 16.dp) {
                Text(rows[i].first, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                BodyText(rows[i].second, 14, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            SmallNote("If you find any mistake in the text, please tell the developer so it can be fixed.", Modifier.padding(start = 6.dp, top = 6.dp))
            DevCredit(); PageSpace()
        }
    }
}
