package bd.shad.seba

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Green900 = Color(0xFF003D2C)
val Green700 = Color(0xFF00684A)
val Green500 = Color(0xFF13996F)
val Mint = Color(0xFFE3F4EC)
val Coral = Color(0xFFE5484D)

private val Light = lightColorScheme(
    primary = Green700, onPrimary = Color.White,
    primaryContainer = Mint, onPrimaryContainer = Green900,
    secondary = Color(0xFF4F6158), secondaryContainer = Color(0xFFE6ECE9),
    tertiary = Color(0xFFB4530A),
    background = Color(0xFFF2F4F3), onBackground = Color(0xFF151A18),
    surface = Color.White, onSurface = Color(0xFF151A18),
    surfaceVariant = Color(0xFFEDF1EF), onSurfaceVariant = Color(0xFF5E6B65),
    outline = Color(0xFFD5DCD8), outlineVariant = Color(0xFFE4E9E6),
    surfaceContainer = Color(0xFFFFFFFF), surfaceContainerHigh = Color(0xFFF7F9F8)
)
private val Dark = darkColorScheme(
    primary = Color(0xFF6FD9AE), onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF0E3B2E), onPrimaryContainer = Color(0xFFBFF0DA),
    secondary = Color(0xFFB4C7BE), secondaryContainer = Color(0xFF26302C),
    tertiary = Color(0xFFFFB77C),
    background = Color(0xFF0D1110), onBackground = Color(0xFFE3E8E5),
    surface = Color(0xFF171C1A), onSurface = Color(0xFFE3E8E5),
    surfaceVariant = Color(0xFF212825), onSurfaceVariant = Color(0xFF9DAAA4),
    outline = Color(0xFF34403B), outlineVariant = Color(0xFF29322E),
    surfaceContainer = Color(0xFF171C1A), surfaceContainerHigh = Color(0xFF1D2321)
)

private val Type = Typography().let { t ->
    t.copy(
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    )
}

@Composable
fun SebaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = Type,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp)
        ),
        content = content
    )
}

