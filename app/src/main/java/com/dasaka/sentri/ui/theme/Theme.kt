package com.dasaka.sentri.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Semantic colors and contrast tokens shared across every screen (never hardcoded per screen). */
@Immutable
data class SentriColors(
    val accent: Color,
    val onAccent: Color,
    val deepBrand: Color,
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val chipFill: Color,
    val chipBorder: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val borderWidth: Dp,
    val highContrast: Boolean
)

private val StandardLightExtended = SentriColors(
    accent = Color(0xFFD98A1E),
    onAccent = Color(0xFF140D02),
    deepBrand = Color(0xFF073E35),
    success = Color(0xFF1F7A42),
    successContainer = Color(0xFFE2F3E8),
    onSuccessContainer = Color(0xFF0E4524),
    warning = Color(0xFF9A5B00),
    warningContainer = Color(0xFFFEF1D6),
    onWarningContainer = Color(0xFF5E3400),
    danger = Color(0xFFB3261E),
    dangerContainer = Color(0xFFFCE8E6),
    onDangerContainer = Color(0xFF7D1A15),
    chipFill = Color(0xFFE4EEEA),
    chipBorder = Color(0xFF6E8B84),
    glassSurface = Color(0xF0FFFFFF),
    glassBorder = Color(0xFFAEC5BF),
    borderWidth = 1.dp,
    highContrast = false
)

// Darker-than-obsidian midnight-teal default palette.
private val StandardDarkExtended = SentriColors(
    accent = Color(0xFFE89D32),
    onAccent = Color(0xFF140D03),
    deepBrand = Color(0xFF0A4F44),
    success = Color(0xFF2ED573),
    successContainer = Color(0xFF0D2518),
    onSuccessContainer = Color(0xFFA7F3C5),
    warning = Color(0xFFE89D32),
    warningContainer = Color(0xFF281B08),
    onWarningContainer = Color(0xFFFFD89C),
    danger = Color(0xFFFF6B6B),
    dangerContainer = Color(0xFF2D1111),
    onDangerContainer = Color(0xFFFFC9C9),
    chipFill = Color(0xFF101B19),
    chipBorder = Color(0xFF263E39),
    glassSurface = Color(0xF00B1413),
    glassBorder = Color(0xFF213833),
    borderWidth = 1.dp,
    highContrast = false
)

// High contrast palettes target >= 7:1 text contrast with 2 dp borders and zero faded grey text.
private val HighContrastLightExtended = SentriColors(
    accent = Color(0xFF7A4300),
    onAccent = Color(0xFFFFFFFF),
    deepBrand = Color(0xFF063A30),
    success = Color(0xFF0F5123),
    successContainer = Color(0xFFFFFFFF),
    onSuccessContainer = Color(0xFF0A3818),
    warning = Color(0xFF6B3800),
    warningContainer = Color(0xFFFFFFFF),
    onWarningContainer = Color(0xFF522B00),
    danger = Color(0xFF8C130D),
    dangerContainer = Color(0xFFFFFFFF),
    onDangerContainer = Color(0xFF6E0D08),
    chipFill = Color(0xFFFFFFFF),
    chipBorder = Color(0xFF000000),
    glassSurface = Color(0xFFFFFFFF),
    glassBorder = Color(0xFF000000),
    borderWidth = 2.dp,
    highContrast = true
)

private val HighContrastDarkExtended = SentriColors(
    accent = Color(0xFFFFC457),
    onAccent = Color(0xFF000000),
    deepBrand = Color(0xFF0C5C4E),
    success = Color(0xFF7DFF9B),
    successContainer = Color(0xFF000000),
    onSuccessContainer = Color(0xFFB8FFC7),
    warning = Color(0xFFFFD066),
    warningContainer = Color(0xFF000000),
    onWarningContainer = Color(0xFFFFE8B3),
    danger = Color(0xFFFF8A80),
    dangerContainer = Color(0xFF000000),
    onDangerContainer = Color(0xFFFFD2CE),
    chipFill = Color(0xFF070C0B),
    chipBorder = Color(0xFFFFFFFF),
    glassSurface = Color(0xFF070C0B),
    glassBorder = Color(0xFFFFFFFF),
    borderWidth = 2.dp,
    highContrast = true
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0D5C4E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD2EBE4),
    onPrimaryContainer = Color(0xFF06322A),
    secondary = Color(0xFF0D5C4E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDEEFE9),
    onSecondaryContainer = Color(0xFF08382F),
    tertiary = Color(0xFFD98A1E),
    onTertiary = Color(0xFF140D02),
    background = Color(0xFFEFF4F2),
    onBackground = Color(0xFF0C1816),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0C1816),
    surfaceVariant = Color(0xFFE2ECE8),
    onSurfaceVariant = Color(0xFF3A524C),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF7FAF9),
    surfaceContainerHigh = Color(0xFFEAF1EE),
    surfaceContainerHighest = Color(0xFFDFE9E5),
    surfaceTint = Color(0xFF0D5C4E),
    outline = Color(0xFF536F68),
    outlineVariant = Color(0xFFC0D3CD),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFCE8E6),
    onErrorContainer = Color(0xFF7D1A15)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF16A085),
    onPrimary = Color(0xFF031411),
    primaryContainer = Color(0xFF0D2A25),
    onPrimaryContainer = Color(0xFF9AF0DF),
    secondary = Color(0xFF16A085),
    onSecondary = Color(0xFF031411),
    secondaryContainer = Color(0xFF102420),
    onSecondaryContainer = Color(0xFFB6F2E6),
    tertiary = Color(0xFFE89D32),
    onTertiary = Color(0xFF140D03),
    background = Color(0xFF040707),
    onBackground = Color(0xFFF0F6F5),
    surface = Color(0xFF0B1211),
    onSurface = Color(0xFFF0F6F5),
    surfaceVariant = Color(0xFF111C1A),
    onSurfaceVariant = Color(0xFF8CA5A0),
    surfaceContainerLowest = Color(0xFF040707),
    surfaceContainerLow = Color(0xFF0B1211),
    surfaceContainer = Color(0xFF0E1715),
    surfaceContainerHigh = Color(0xFF13201D),
    surfaceContainerHighest = Color(0xFF192926),
    surfaceTint = Color(0xFF16A085),
    outline = Color(0xFF28423D),
    outlineVariant = Color(0xFF1A2B28),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2E0808),
    errorContainer = Color(0xFF2D1111),
    onErrorContainer = Color(0xFFFFC9C9)
)

private val HighContrastLightColors = lightColorScheme(
    primary = Color(0xFF063F34),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF063F34),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF063F34),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF063F34),
    onSecondaryContainer = Color(0xFFFFFFFF),
    tertiary = Color(0xFF7A4300),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFF0F5F3),
    onSurfaceVariant = Color(0xFF16211F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFF0F5F3),
    surfaceTint = Color(0xFF063F34),
    outline = Color(0xFF000000),
    outlineVariant = Color(0xFF16211F),
    error = Color(0xFF8C130D),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFFFFF),
    onErrorContainer = Color(0xFF6E0D08)
)

private val HighContrastDarkColors = darkColorScheme(
    primary = Color(0xFF7FF0DF),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF7FF0DF),
    onPrimaryContainer = Color(0xFF000000),
    secondary = Color(0xFF7FF0DF),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF7FF0DF),
    onSecondaryContainer = Color(0xFF000000),
    tertiary = Color(0xFFFFC457),
    onTertiary = Color(0xFF000000),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF070C0B),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF0F1716),
    onSurfaceVariant = Color(0xFFE8F0EE),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF070C0B),
    surfaceContainer = Color(0xFF070C0B),
    surfaceContainerHigh = Color(0xFF0F1716),
    surfaceContainerHighest = Color(0xFF162220),
    surfaceTint = Color(0xFF7FF0DF),
    outline = Color(0xFFFFFFFF),
    outlineVariant = Color(0xFFD5DFDD),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF000000),
    errorContainer = Color(0xFF000000),
    onErrorContainer = Color(0xFFFFD2CE)
)

private val SentriShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp)
)

val LocalSentriColors = staticCompositionLocalOf { StandardDarkExtended }

/** Theme choice stored locally. Defaults to Sentri's Midnight-Teal dark theme. */
enum class ThemeMode(val prefValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromPref(value: String?): ThemeMode =
            entries.find { it.prefValue.equals(value, ignoreCase = true) } ?: DARK
    }
}

/** In-app text scale multiplier applied on top of the phone's system font size. */
enum class TextSizeOption(val prefValue: String, val scale: Float) {
    DEFAULT("default", 1.0f),
    LARGE("large", 1.2f),
    EXTRA_LARGE("extra_large", 1.45f);

    companion object {
        fun fromPref(value: String?): TextSizeOption =
            entries.find { it.prefValue.equals(value, ignoreCase = true) } ?: DEFAULT
    }
}

@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** Shared styling accessors so screens never hardcode colors or border weights. */
object SentriThemeDefaults {
    val colors: SentriColors
        @Composable get() = LocalSentriColors.current

    @Composable
    fun cardBorder(color: Color = MaterialTheme.colorScheme.outlineVariant): BorderStroke =
        BorderStroke(
            width = LocalSentriColors.current.borderWidth,
            color = if (LocalSentriColors.current.highContrast) MaterialTheme.colorScheme.outline else color
        )

    @Composable
    fun buttonBorder(enabled: Boolean = true, color: Color = MaterialTheme.colorScheme.outline): BorderStroke =
        BorderStroke(
            width = LocalSentriColors.current.borderWidth,
            color = if (enabled) color else color.copy(alpha = 0.35f)
        )

    @Composable
    fun chipColors(): SelectableChipColors {
        val ext = LocalSentriColors.current
        val scheme = MaterialTheme.colorScheme
        return FilterChipDefaults.filterChipColors(
            containerColor = ext.chipFill,
            labelColor = scheme.onSurface,
            iconColor = scheme.primary,
            selectedContainerColor = scheme.primary,
            selectedLabelColor = scheme.onPrimary,
            selectedLeadingIconColor = scheme.onPrimary,
            disabledContainerColor = scheme.surfaceVariant.copy(alpha = 0.4f),
            disabledLabelColor = scheme.onSurface.copy(alpha = 0.38f)
        )
    }

    @Composable
    fun chipBorder(selected: Boolean, enabled: Boolean = true): BorderStroke {
        val ext = LocalSentriColors.current
        val scheme = MaterialTheme.colorScheme
        return FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = ext.chipBorder,
            selectedBorderColor = scheme.primary,
            disabledBorderColor = scheme.outlineVariant.copy(alpha = 0.4f),
            borderWidth = ext.borderWidth,
            selectedBorderWidth = ext.borderWidth
        )
    }
}

@Composable
fun SentriTheme(
    darkTheme: Boolean = true,
    highContrast: Boolean = false,
    textSize: TextSizeOption = TextSizeOption.DEFAULT,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        highContrast && darkTheme -> HighContrastDarkColors
        highContrast -> HighContrastLightColors
        darkTheme -> DarkColors
        else -> LightColors
    }
    val extended = when {
        highContrast && darkTheme -> HighContrastDarkExtended
        highContrast -> HighContrastLightExtended
        darkTheme -> StandardDarkExtended
        else -> StandardLightExtended
    }
    val currentDensity = LocalDensity.current
    val scaledDensity = Density(
        density = currentDensity.density,
        fontScale = currentDensity.fontScale * textSize.scale
    )
    CompositionLocalProvider(
        LocalSentriColors provides extended,
        LocalDensity provides scaledDensity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = SentriShapes,
            content = content
        )
    }
}
