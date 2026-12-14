package com.dasaka.sentri.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Colors and corner sizes are the tokens in silver-sentinel-specs/Design/UI/UX/design-system.md.
// Only the error roles keep the Material 3 defaults.
private val LightColors = lightColorScheme(
    primary = Color(0xFF0B6158),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF0B6158),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF0B6158),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF0B6158),
    onSecondaryContainer = Color(0xFFFFFFFF),
    background = Color(0xFFF7F9F9),
    onBackground = Color(0xFF16211F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF16211F),
    surfaceVariant = Color(0xFFF7F9F9),
    onSurfaceVariant = Color(0xFF4D5F5C),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFFFFFFF),
    surfaceTint = Color(0xFF0B6158),
    outline = Color(0xFF4D5F5C),
    outlineVariant = Color(0xFFD5DFDD)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6FD0C2),
    onPrimary = Color(0xFF05211D),
    primaryContainer = Color(0xFF6FD0C2),
    onPrimaryContainer = Color(0xFF05211D),
    secondary = Color(0xFF6FD0C2),
    onSecondary = Color(0xFF05211D),
    secondaryContainer = Color(0xFF6FD0C2),
    onSecondaryContainer = Color(0xFF05211D),
    background = Color(0xFF0F1716),
    onBackground = Color(0xFFE8F0EE),
    surface = Color(0xFF172220),
    onSurface = Color(0xFFE8F0EE),
    surfaceVariant = Color(0xFF0F1716),
    onSurfaceVariant = Color(0xFFA9BCB8),
    surfaceContainerLowest = Color(0xFF172220),
    surfaceContainerLow = Color(0xFF172220),
    surfaceContainer = Color(0xFF172220),
    surfaceContainerHigh = Color(0xFF172220),
    surfaceContainerHighest = Color(0xFF172220),
    surfaceTint = Color(0xFF6FD0C2),
    outline = Color(0xFFA9BCB8),
    outlineVariant = Color(0xFF2F423E)
)

private val SentriShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(12.dp)
)

/** Theme choice stored locally. Defaults to the phone's system setting. */
enum class ThemeMode(val prefValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromPref(value: String?): ThemeMode =
            entries.find { it.prefValue.equals(value, ignoreCase = true) } ?: SYSTEM
    }
}

@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun SentriTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        shapes = SentriShapes,
        content = content
    )
}
