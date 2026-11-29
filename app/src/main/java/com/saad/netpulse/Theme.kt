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
