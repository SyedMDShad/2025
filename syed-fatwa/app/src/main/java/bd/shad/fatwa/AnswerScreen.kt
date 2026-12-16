package bd.shad.fatwa

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun openWeb(ctx: Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { Toast.makeText(ctx, "No browser found to open the page.", Toast.LENGTH_SHORT).show() }
}

fun shareText(ctx: Context, text: String) {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { ctx.startActivity(Intent.createChooser(i, "Share answer").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
fun AnswerScreen(url: String, hintTitle: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var answer by remember(url) { mutableStateOf(Store.answer(url)) }
    var loading by remember(url) { mutableStateOf(true) }
    var offlineOnly by remember(url) { mutableStateOf(false) }
    var attempt by remember(url) { mutableIntStateOf(0) }
    var saved by remember(url) { mutableStateOf(Store.isSaved(url)) }

    LaunchedEffect(url, attempt) {
        loading = true; offlineOnly = false
        val fresh = Finder.read(url)
        if (fresh != null) {
            answer = fresh; Store.opened(fresh)
        } else if (answer != null) {
            offlineOnly = true; Store.opened(answer!!)
        }
        loading = false
    }

    val scale = Store.fontScale
    val src = Sources.byId(answer?.sourceId ?: Sources.forUrl(url)?.id ?: "")

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp)) {
        item {
            PageHeader("Answer", src?.name ?: "", onBack) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassCircleButton(if (saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, if (saved) "Remove from saved" else "Save", {
                        answer?.let { saved = Store.toggleSaved(it) }
                        Toast.makeText(ctx, if (saved) "Saved. It opens without internet too." else "Removed from saved.", Toast.LENGTH_SHORT).show()
                    })
                    GlassCircleButton(Icons.Filled.Share, "Share", { answer?.let { shareText(ctx, it.shareText()) } })
                }
            }
        }
        item {
            Text(answer?.title ?: hintTitle, style = MaterialTheme.typography.titleLarge.copy(fontSize = (21 * scale).sp, lineHeight = (29 * scale).sp),
                color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(12.dp))
            SourceCard(src, url)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassCircleButton(Icons.Filled.TextDecrease, "Smaller text", { Store.changeFont(Store.fontScale - 0.1f) }, size = 40.dp)
                GlassCircleButton(Icons.Filled.TextIncrease, "Bigger text", { Store.changeFont(Store.fontScale + 0.1f) }, size = 40.dp)
                GlassCircleButton(Icons.Filled.ContentCopy, "Copy text", {
                    answer?.let {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Answer", it.shareText()))
                        Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
                    }
                }, size = 40.dp)
                Spacer(Modifier.weight(1f))
                if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
            }
            if (offlineOnly) {
                Spacer(Modifier.height(10.dp))
                SmallNote("No internet: showing the copy kept on this phone from ${fmtTime(answer?.fetchedAt ?: 0)}.", color = MaterialTheme.colorScheme.secondary)
            }
            Spacer(Modifier.height(14.dp))
        }
        val a = answer
        if (a == null && loading) item {
            Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                Text("Opening the answer…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (a == null && !loading) item {
            GlassCard {
                Text("Could not open this answer", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                SmallNote("Check the internet and try again, or open the original page in your browser.")
                Spacer(Modifier.height(12.dp))
                GhostButton("Try again", { attempt++ }, icon = Icons.Filled.Refresh)
                Spacer(Modifier.height(8.dp))
                GhostButton("Open original page", { openWeb(ctx, url) }, icon = Icons.Filled.Language)
            }
        }
        if (a != null) {
            item {
                GlassCard(padding = 18.dp, strong = true) {
                    SelectionContainer {
                        Column {
                            a.paras.forEachIndexed { i, p ->
                                val head = p.length < 40 && (p.startsWith("প্রশ্ন") || p.startsWith("উত্তর") || p.startsWith("জবাব") ||
                                    p.startsWith("সমাধান") || p.endsWith(":") || p.endsWith("ঃ"))
                                Text(p, style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = (16.5 * scale).sp, lineHeight = (27 * scale).sp,
                                    fontWeight = if (head) FontWeight.Bold else FontWeight.Normal),
                                    color = if (head) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                if (i < a.paras.lastIndex) Spacer(Modifier.height(10.dp))
                            }
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
                GhostButton("Open original page", { openWeb(ctx, a.url) }, icon = Icons.Filled.Language)
                Spacer(Modifier.height(12.dp))
                MuftiNote()
                Spacer(Modifier.height(8.dp))
                SmallNote("Text read from ${src?.name ?: "the original website"}. SYED Fatwa does not write or change answers.",
                    Modifier.padding(horizontal = 6.dp))
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}

@Composable
fun SourceCard(src: Source?, url: String) {
    GlassCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(Icons.Filled.Verified, size = 34.dp, sand = src?.hanafi != true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(src?.name ?: "Web page", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                SmallNote(src?.by ?: url)
                SmallNote(runCatching { java.net.URI(url).host?.removePrefix("www.") }.getOrNull() ?: "", color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
