package com.dasaka.sentri.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Color values follow silver-sentinel-specs/Design/UI/UX/design-system.md.
// Roles the design system does not define keep the Material 3 defaults.
private val LightColors = lightColorScheme(
    primary = Color(0xFF0B6158),
    onPrimary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F9F9),
    onBackground = Color(0xFF16211F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF16211F),
    onSurfaceVariant = Color(0xFF4D5F5C),
    outlineVariant = Color(0xFFD5DFDD)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6FD0C2),
    onPrimary = Color(0xFF05211D),
    background = Color(0xFF0F1716),
    onBackground = Color(0xFFE8F0EE),
    surface = Color(0xFF172220),
    onSurface = Color(0xFFE8F0EE),
    onSurfaceVariant = Color(0xFFA9BCB8),
    outlineVariant = Color(0xFF2F423E)
)

@Composable
fun SentriTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
