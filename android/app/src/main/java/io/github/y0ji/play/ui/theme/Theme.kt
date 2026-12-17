package io.github.y0ji.play.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val MxBlueDark = Color(0xFF3C8CF0)
private val MxBlueLight = Color(0xFF1E6FD9)

private val MxDarkColors = darkColorScheme(
    primary = MxBlueDark,
    onPrimary = Color.White,
    background = Color(0xFF0B0E12),
    onBackground = Color(0xFFE6EAF0),
    surface = Color(0xFF101418),
    onSurface = Color(0xFFE6EAF0),
    surfaceVariant = Color(0xFF1B222C),
    onSurfaceVariant = Color(0xFF9AA7B8),
    outline = Color(0xFF39424F),
    error = Color(0xFFFF8A80)
)

private val MxLightColors = lightColorScheme(
    primary = MxBlueLight,
    onPrimary = Color.White,
    background = Color(0xFFF6F8FB),
    onBackground = Color(0xFF101418),
    surface = Color.White,
    onSurface = Color(0xFF101418),
    surfaceVariant = Color(0xFFE9EEF5),
    onSurfaceVariant = Color(0xFF5A6675),
    outline = Color(0xFFD3DBE5),
    error = Color(0xFFB3261E)
)

@Composable
fun PlayTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) MxDarkColors else MxLightColors,
        content = content
    )
}
