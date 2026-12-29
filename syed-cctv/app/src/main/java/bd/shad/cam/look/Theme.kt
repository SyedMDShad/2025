package bd.shad.cam

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import bd.shad.look.Inter
import bd.shad.look.LocalOnVideo
import bd.shad.look.SoftTheme
import bd.shad.look.Tone

// Fixed colours for signs over a video, which is dark in every look. On a page, onPage() turns them into the colours of the look.
val Platinum = Color(0xFFF4F6F9)

val Steel = Color(0xFFC3CAD4)

val SteelDeep = Color(0xFF7D8794)

val Carbon = Color(0xFF0A0C0F)

val RecRed = Color(0xFFFF3B30)

val RecRedDeep = Color(0xFFD70015)

val SignalAmber = Color(0xFFFF9F0A)

val LiveMint = Color(0xFF30D7A0)

val RecBrush = Brush.linearGradient(listOf(Color(0xFFFF6B5E), RecRed, RecRedDeep))

/** Behind a video that has no picture yet. */
val HeroBrush = Brush.linearGradient(listOf(Color(0xFF2A3038), Color(0xFF15181D), Color(0xFF07080A)))

/** The same sign, readable on a page of the look in use. */
@Composable
fun onPage(c: Color): Color = if (LocalOnVideo.current) c else when (c) {
    RecRed, RecRedDeep -> Tone.hot; SignalAmber -> Tone.gold; LiveMint -> Tone.ok; Platinum -> Tone.ink; Steel, SteelDeep -> Tone.muted; else -> c
}

/** The look of the app with the letter sizes of this part. */
@Composable
fun CamTheme(content: @Composable () -> Unit) = SoftTheme {
    val f = Inter.family(LocalContext.current.assets)
    fun t(size: Float, line: Float, w: FontWeight = FontWeight.Normal, gap: Float = 0f) = TextStyle(fontFamily = f, fontWeight = w, fontSize = size.sp, lineHeight = line.sp, letterSpacing = gap.sp)
    MaterialTheme(MaterialTheme.colorScheme, MaterialTheme.shapes, Typography(
        headlineMedium = t(23f, 28f, FontWeight.SemiBold, -0.3f), titleLarge = t(20f, 26f, FontWeight.SemiBold), titleMedium = t(16.5f, 22f, FontWeight.SemiBold),
        bodyLarge = t(15f, 20f), bodyMedium = t(14f, 20f), bodySmall = t(12.5f, 17f), labelLarge = t(14.5f, 19f, FontWeight.SemiBold), labelMedium = t(12.5f, 16f, FontWeight.Medium)), content)
}
