package bd.shad.store

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object Fmt {
    fun size(b: Long): String = when {
        b <= 0 -> ""
        b < 1024 * 1024 -> "${(b + 1023) / 1024} KB"
        else -> String.format(Locale.US, "%.1f MB", b / 1048576.0)
    }

    fun date(iso: String): String = runCatching {
        val p = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        SimpleDateFormat("d MMM yyyy, h:mm a", Locale.US).format(p.parse(iso)!!)
    }.getOrDefault("")

    fun millis(iso: String): Long = runCatching {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(iso)!!.time
    }.getOrDefault(0L)

    /** Built in the last two days. */
    fun isRecent(iso: String): Boolean = System.currentTimeMillis() - millis(iso) < 48 * 3600_000L

    /** Short date and time for a list row, e.g. "17 Dec, 4:21 AM". The year is added only when it is not this year. */
    fun short(iso: String): String {
        val ms = millis(iso); if (ms <= 0) return ""
        val y = SimpleDateFormat("yyyy", Locale.US)
        val pat = if (y.format(Date(ms)) == y.format(Date())) "d MMM, h:mm a" else "d MMM yyyy, h:mm a"
        return SimpleDateFormat(pat, Locale.US).format(Date(ms))
    }

    fun day(ms: Long): String = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.US).format(Date(ms))

    fun ago(ms: Long): String {
        if (ms <= 0) return "Not checked yet"
        val m = (System.currentTimeMillis() - ms) / 60000
        return when {
            m < 1 -> "Checked just now"
            m < 60 -> "Checked $m min ago"
            m < 24 * 60 -> "Checked ${m / 60} h ago"
            else -> "Checked ${day(ms)}"
        }
    }

    /** The short number of the release title (2.3); the build number only where a title has none. */
    fun ver(r: Release) = r.version.ifBlank { "1.0.${r.build}" }
}

private val tilePalettes = listOf(
    listOf(Color(0xFFB66BFA), Color(0xFF6D28D9)), listOf(Color(0xFF4BE3B6), Color(0xFF0E9F76)),
    listOf(Color(0xFFFF9A8B), Color(0xFFE0457B)), listOf(Color(0xFF7DD3FC), Color(0xFF3B5BDB)),
    listOf(Color(0xFFFFC46B), Color(0xFFE8730C)), listOf(Color(0xFFF0ABFC), Color(0xFFA21CAF)),
    listOf(Color(0xFF86EFAC), Color(0xFF15803D)), listOf(Color(0xFFA5B4FC), Color(0xFF4338CA))
)

/** The app's real icon when it is installed, otherwise a coloured tile with its first letter. */
@Composable
fun AppIcon(a: CatalogApp, size: Dp = 54.dp) {
    val ctx = LocalContext.current
    val inst = Repo.installed[a.pkg]
    val bmp = remember(a.pkg, inst?.code) {
        if (inst == null) null else runCatching {
            ctx.packageManager.getApplicationIcon(a.pkg).toBitmap(144, 144).asImageBitmap()
        }.getOrNull()
    }
    val shape = RoundedCornerShape(size * 0.27f)
    if (bmp != null) {
        Image(bmp, null, Modifier.size(size).clip(shape))
    } else {
        val pal = tilePalettes[Math.floorMod(a.id.hashCode(), tilePalettes.size)]
        val letter = a.name.removePrefix("SYED ").removePrefix("Syed ").trim().take(1).uppercase()
        Box(Modifier.size(size).clip(shape).background(Brush.linearGradient(pal)).border(1.dp, Color.White.copy(alpha = 0.25f), shape),
            contentAlignment = Alignment.Center) {
            Text(letter, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp)
        }
    }
}

/** Small round button on each app row: Install, Update, Open, or how far the install has got. */
@Composable
fun ActionPill(s: StoreApp, wide: Boolean = false) {
    val ctx = LocalContext.current
    val job = Installer.jobs[s.app.id]
    val mod = if (wide) Modifier.fillMaxWidth().height(50.dp) else Modifier.widthIn(min = 84.dp).height(36.dp)
    val shape = RoundedCornerShape(50)
    when (job) {
        is JobState.Downloading -> Row(mod.clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            CircularProgressIndicator(progress = { job.part }, modifier = Modifier.size(18.dp), strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
            Spacer(Modifier.width(7.dp))
            Text("${(job.part * 100).toInt().coerceIn(0, 100)}%", style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.primary)
        }
        JobState.Queued -> PillText("Waiting", mod, SolidColor(Glass.strongFill()), MaterialTheme.colorScheme.onSurfaceVariant) {}
        JobState.Checking -> PillText("Checking", mod, SolidColor(Glass.strongFill()), MaterialTheme.colorScheme.primary) {}
        JobState.Installing -> PillText("Installing", mod, SolidColor(Glass.strongFill()), MaterialTheme.colorScheme.primary) {}
        JobState.WaitingYou -> PillText("Confirm", mod, AccentBrushH, Color.White) { Installer.showConfirm(ctx) }
        is JobState.Failed -> PillText("Retry", mod, SolidColor(Coral.copy(alpha = 0.16f)), Coral) { Installer.enqueue(ctx, listOf(s)) }
        null -> when (Repo.action(s)) {
            Action.INSTALL -> PillText("Install", mod, AccentBrushH, Color.White) { Installer.enqueue(ctx, listOf(s)) }
            Action.UPDATE -> PillText("Update", mod, MintBrush, Color.White) { Installer.enqueue(ctx, listOf(s)) }
            Action.OPEN -> if (s.app.id == SELF_ID) PillText("Up to date", mod, SolidColor(Glass.strongFill()), MaterialTheme.colorScheme.onSurfaceVariant) {}
                else PillText("Open", mod, SolidColor(Glass.strongFill()), MaterialTheme.colorScheme.primary) { Installer.open(ctx, s.app.pkg) }
            Action.NONE -> PillText("Soon", mod, SolidColor(Glass.strongFill()), MaterialTheme.colorScheme.onSurfaceVariant) {}
        }
    }
}

@Composable
private fun PillText(text: String, mod: Modifier, bg: Brush, fg: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(mod.clip(shape).background(bg).border(1.dp, if (bg is SolidColor) Glass.edge() else SolidColor(Color.Transparent), shape)
        .clickable(onClick = onClick).padding(horizontal = 14.dp).semantics { contentDescription = text },
        contentAlignment = Alignment.Center) {
        Text(text, color = fg, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp), maxLines = 1)
    }
}

/** The line under an app's name: what is on the phone, the newest build and its size. */
fun versionLine(s: StoreApp): String {
    val inst = Repo.installed[s.app.pkg]
    val rel = s.latest
    val job = Installer.jobs[s.app.id]
    if (job is JobState.Failed) return job.msg
    return when (Repo.action(s)) {
        Action.INSTALL -> listOf(rel?.let { Fmt.ver(it) }, rel?.let { Fmt.size(it.size) }).filterNotNull().filter { it.isNotEmpty() }.joinToString(" · ")
        Action.UPDATE -> "${inst?.name?.ifBlank { null } ?: inst?.code} → ${Fmt.ver(rel!!)} · ${Fmt.size(rel.size)}"
        Action.OPEN -> "Installed ${inst?.name?.ifBlank { null } ?: inst?.code}"
        Action.NONE -> "Not built yet"
    }
}

@Composable
fun AppRow(s: StoreApp, onOpen: (String) -> Unit) {
    val failed = Installer.jobs[s.app.id] is JobState.Failed
    Row(Modifier.fillMaxWidth().clickable { onOpen(s.app.id) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(s.app)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(s.app.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(versionLine(s), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (failed) Coral else MaterialTheme.colorScheme.onSurfaceVariant)
            val rel = s.latest
            if (rel != null && rel.publishedAt.isNotBlank()) {
                val fresh = Fmt.isRecent(rel.publishedAt)
                Text("Updated " + Fmt.short(rel.publishedAt), style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                    color = if (fresh) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f), maxLines = 1)
            }
        }
        Spacer(Modifier.width(10.dp))
        ActionPill(s)
    }
}
