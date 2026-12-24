package bd.shad.islam

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val QuranFont = FontFamily(Font(R.font.amiri_quran))
val ArabicFont = FontFamily(Font(R.font.amiri))

/** Arabic text, right to left, with room for the vowel marks. */
@Composable
fun ArabicText(text: String, size: Int, modifier: Modifier = Modifier, quran: Boolean = false, color: Color = Color.Unspecified) {
    if (text.isBlank()) return
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Text(
            text, modifier = modifier.fillMaxWidth(),
            style = TextStyle(fontFamily = if (quran) QuranFont else ArabicFont, fontSize = size.sp, lineHeight = (size * 1.85f).sp,
                textAlign = TextAlign.Start),
            color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color
        )
    }
}

@Composable
fun BodyText(text: String, size: Int, modifier: Modifier = Modifier, color: Color = Color.Unspecified, bold: Boolean = false) {
    if (text.isBlank()) return
    Text(withSalawat(text), modifier = modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = size.sp, lineHeight = (size * 1.55f).sp,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal),
        color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color)
}

/** The eight-pointed star used for ayah and list numbers. */
@Composable
fun StarNumber(n: Int, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val c = MaterialTheme.colorScheme.primary
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2 * 0.92f
            val ctr = Offset(this.size.width / 2, this.size.height / 2)
            for (rot in listOf(0.0, 45.0)) {
                val p = Path()
                for (i in 0 until 4) {
                    val a = (rot + 45 + 90 * i) * PI / 180
                    val pt = Offset(ctr.x + (r * cos(a)).toFloat(), ctr.y + (r * sin(a)).toFloat())
                    if (i == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y)
                }
                p.close()
                drawPath(p, c.copy(alpha = 0.10f))
                drawPath(p, c.copy(alpha = 0.55f), style = Stroke(width = 1.4.dp.toPx()))
            }
        }
        Text(n.toString(), fontSize = if (n >= 100) 11.sp else 13.sp, fontWeight = FontWeight.Bold, color = c)
    }
}

@Composable
fun SearchBox(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, onDone: () -> Unit = {}) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.fillMaxWidth().height(52.dp).clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(tr(hint), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            BasicTextField(value, onChange, singleLine = true, modifier = Modifier.fillMaxWidth().semantics { contentDescription = tr(hint) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onDone() }))
        }
        if (value.isNotEmpty()) {
            Icon(Icons.Filled.Close, "Clear", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp).clip(RoundedCornerShape(11.dp)).clickable { onChange("") })
        }
    }
}

/** A full page: scrolling list under the status bar with the usual side margins. */
@Composable
fun Page(state: LazyListState = rememberLazyListState(), modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) {
    LazyColumn(state = state, modifier = modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 18.dp), content = content)
}

@Composable
fun EmptyNote(title: String, text: String) {
    GlassCard(Modifier.padding(top = 8.dp)) {
        Text(tr(title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        SmallNote(tr(text))
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    Text(tr(text), modifier = modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = color, maxLines = 1)
}

fun copyText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Islam", text))
    if (android.os.Build.VERSION.SDK_INT < 33) Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
}

fun shareText(ctx: Context, text: String) {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    ctx.startActivity(Intent.createChooser(i, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

fun bnDigits(s: String): String = s.map { if (it in '0'..'9') ('০' + (it - '0')) else it }.joinToString("")

/** The sign of blessing on the Prophet is too small in ordinary fonts, so it is drawn with the Arabic font and a little bigger. */
fun withSalawat(text: String): AnnotatedString {
    if (!text.contains('\uFDFA')) return AnnotatedString(text)
    return buildAnnotatedString {
        for (part in text.split('\uFDFA').withIndex()) {
            if (part.index > 0) withStyle(SpanStyle(fontFamily = ArabicFont, fontSize = 1.5.em)) { append('\uFDFA') }
            append(part.value)
        }
    }
}

/** Bangla pronunciation under the Arabic: big and in the accent colour, so it is easy to read along. */
@Composable
fun PronText(text: String, size: Int, modifier: Modifier = Modifier) {
    if (text.isBlank()) return
    Text(text, modifier = modifier.fillMaxWidth().padding(top = 6.dp),
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = size.sp, lineHeight = (size * 1.5f).sp, fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.primary)
}


/** Source names like "Sahih al-Bukhari 6312" or "Quran 2:255", in Bangla when the app is. */
fun refText(r: String): String {
    if (!Lang.bn) return r
    var t = r
    listOf(
        "Sahih al-Bukhari" to "সহীহ বুখারী", "Sahih Bukhari" to "সহীহ বুখারী", "Bukhari" to "বুখারী",
        "Sahih Muslim" to "সহীহ মুসলিম", "Muslim" to "মুসলিম",
        "Sunan Abu Dawud" to "সুনানে আবু দাউদ", "Abu Dawud" to "আবু দাউদ",
        "Jami at-Tirmidhi" to "জামে তিরমিযী", "Tirmidhi" to "তিরমিযী", "an-Nasai" to "নাসায়ী", "Nasai" to "নাসায়ী",
        "Ibn Majah" to "ইবনে মাজাহ", "Muwatta Malik" to "মুয়াত্তা মালিক", "Musnad Ahmad" to "মুসনাদে আহমাদ", "Ahmad" to "আহমাদ",
        "Riyad as-Salihin" to "রিয়াদুস সালেহীন", "al-Hakim" to "হাকিম", "Ibn Hibban" to "ইবনে হিব্বান", "Bayhaqi" to "বায়হাকী",
        "Hisn al-Muslim" to "হিসনুল মুসলিম", "Quran" to "কুরআন", "Agreed upon" to "বুখারী ও মুসলিম",
        "Hanafi" to "হানাফি", "Hidayah" to "হিদায়া", "Fatawa Alamgiri" to "ফাতাওয়া আলমগীরী", "Durr al-Mukhtar" to "দুররুল মুখতার"
    ).forEach { (e, b) -> t = t.replace(e, b) }
    t = t.replace(Regex("\\band\\b"), "ও")
    return bnDigits(t)
}
