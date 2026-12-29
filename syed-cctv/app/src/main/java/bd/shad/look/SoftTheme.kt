package bd.shad.look

import android.content.res.AssetManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Inter, for every look. Letters it lacks (Bengali) come from the phone. */
object Inter {
    private var kept: FontFamily? = null
    fun family(a: AssetManager): FontFamily = kept ?: runCatching {
        FontFamily(Font("inter/Regular.ttf", a, FontWeight.Normal), Font("inter/Medium.ttf", a, FontWeight.Medium),
            Font("inter/SemiBold.ttf", a, FontWeight.SemiBold), Font("inter/SemiBold.ttf", a, FontWeight.Bold))
    }.getOrDefault(FontFamily.Default).also { kept = it }
}

/** The look around both parts of the app. */
@Composable
fun SoftTheme(content: @Composable () -> Unit) {
    val night = isSystemInDarkTheme(); SideEffect { Style.night = night }
    val act = LocalContext.current as? androidx.activity.ComponentActivity
    LaunchedEffect(Style.dark) { act?.softBars() }
    val base = if (Style.now.dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(primary = Tone.accent, onPrimary = Tone.onFill, primaryContainer = Tone.track, onPrimaryContainer = Tone.ink, secondary = Tone.blue, onSecondary = Tone.onFill,
        secondaryContainer = Tone.track, onSecondaryContainer = Tone.ink, tertiary = Tone.hot, error = Tone.hot,
        background = Tone.bg, onBackground = Tone.ink, surface = Tone.card, onSurface = Tone.ink, surfaceVariant = Tone.track, onSurfaceVariant = Tone.muted,
        surfaceContainer = Tone.card, surfaceContainerHigh = Tone.card, surfaceContainerHighest = Tone.track, outline = Tone.stroke, outlineVariant = Tone.stroke)
    val f = Inter.family(LocalContext.current.assets)
    fun TextStyle.inter() = copy(fontFamily = f, letterSpacing = 0.sp)
    val t = Typography().run { Typography(displayLarge.inter(), displayMedium.inter(), displaySmall.inter(), headlineLarge.inter(), headlineMedium.inter(), headlineSmall.inter(),
        titleLarge.inter(), titleMedium.inter(), titleSmall.inter(), bodyLarge.inter(), bodyMedium.inter(), bodySmall.inter(), labelLarge.inter(), labelMedium.inter(), labelSmall.inter()) }
    MaterialTheme(colorScheme = scheme, typography = t) { CompositionLocalProvider(LocalContentColor provides Tone.ink, content = content) }
}
