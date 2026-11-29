package com.saad.netpulse

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier

val accents = listOf(
    Color(0xFF1E88E5), Color(0xFF43A047), Color(0xFFE53935),
    Color(0xFF8E24AA), Color(0xFFFB8C00), Color(0xFF00ACC1)
)
val MobileColor = Color(0xFFFF7043)
val WifiColor = Color(0xFF42A5F5)

@Composable
fun NetPulseTheme(content: @Composable () -> Unit) {
    val mode = UiState.theme
    val dark = when (mode) {
        "dark", "amoled" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val a = accents[UiState.accent.coerceIn(0, accents.lastIndex)]
    val scheme = if (dark) {
        val amoled = mode == "amoled"
        darkColorScheme(
            primary = a,
            background = if (amoled) Color.Black else Color(0xFF121212),
            surface = if (amoled) Color.Black else Color(0xFF181818),
            surfaceVariant = if (amoled) Color(0xFF151515) else Color(0xFF262626),
            onSurfaceVariant = Color(0xFFCCCCCC)
        )
    } else {
        lightColorScheme(
            primary = a,
            background = Color(0xFFF6F7F9),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFE9ECF1)
        )
    }
    val view = LocalView.current
    SideEffect {
        val w = (view.context as? Activity)?.window
        if (w != null) {
            val ic = WindowCompat.getInsetsController(w, view)
            ic.isAppearanceLightStatusBars = !dark
            ic.isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun isDarkNow(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

@Composable
fun AppBackground(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onBackground
    ) { AppBackgroundInner(content) }
}

@Composable
private fun AppBackgroundInner(content: @Composable () -> Unit) {
    val dark = isDarkNow()
    val a = MaterialTheme.colorScheme.primary
    if (UiState.style == "glass") {
        val amoled = UiState.theme == "amoled"
        val cols = when {
            dark && amoled -> listOf(Color(0xFF000000), Color(0xFF0B0616))
            dark -> listOf(Color(0xFF0A0F1E), Color(0xFF170E2A))
            else -> listOf(Color(0xFFE3EEFF), Color(0xFFF4E8FF))
        }
        Box(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(cols))
                .background(Brush.radialGradient(listOf(a.copy(alpha = if (dark) 0.30f else 0.22f), Color.Transparent), center = Offset(150f, 250f), radius = 1000f))
                .background(Brush.radialGradient(listOf(Color(0xFFE040FB).copy(alpha = if (dark) 0.16f else 0.12f), Color.Transparent), center = Offset(1000f, 1700f), radius = 1100f))
        ) { content() }
    } else {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
    }
}
