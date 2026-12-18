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
    accent = Color(0xFFF2A93B),
    onAccent = Color(0xFF16211F),
    success = Color(0xFF2E7D32),
    successContainer = Color(0xFFE6F4EA),
    onSuccessContainer = Color(0xFF14532D),
    warning = Color(0xFF9A5B00),
    warningContainer = Color(0xFFFEF3DC),
    onWarningContainer = Color(0xFF6B3D00),
    danger = Color(0xFFB3261E),
    dangerContainer = Color(0xFFFCE8E6),
    onDangerContainer = Color(0xFF7D1A15),
    chipFill = Color(0xFFEAF3F0),
    chipBorder = Color(0xFF4F6B64),
    glassSurface = Color(0xEBFFFFFF),
    glassBorder = Color(0xFF9BB4AD),
    borderWidth = 1.dp,
    highContrast = false
)

private val StandardDarkExtended = SentriColors(
    accent = Color(0xFFF2A93B),
    onAccent = Color(0xFF16211F),
    success = Color(0xFF81C784),
    successContainer = Color(0xFF163322),
    onSuccessContainer = Color(0xFFD6F5DD),
    warning = Color(0xFFFFB74D),
    warningContainer = Color(0xFF38260E),
    onWarningContainer = Color(0xFFFFE2B3),
    danger = Color(0xFFF2B8B5),
    dangerContainer = Color(0xFF4A1816),
    onDangerContainer = Color(0xFFFFDAD6),
    chipFill = Color(0xFF1F322D),
    chipBorder = Color(0xFF7A9C93),
    glassSurface = Color(0xE816221F),
    glassBorder = Color(0xFF4E6B63),
    borderWidth = 1.dp,
    highContrast = false
)

// High contrast palettes target >= 7:1 text contrast with 2 dp borders and zero faded grey text.
private val HighContrastLightExtended = SentriColors(
    accent = Color(0xFF7A4300),
    onAccent = Color(0xFFFFFFFF),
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
    success = Color(0xFF7DFF9B),
    successContainer = Color(0xFF000000),
    onSuccessContainer = Color(0xFFB8FFC7),
    warning = Color(0xFFFFD066),
    warningContainer = Color(0xFF000000),
    onWarningContainer = Color(0xFFFFE8B3),
    danger = Color(0xFFFF8A80),
    dangerContainer = Color(0xFF000000),
    onDangerContainer = Color(0xFFFFD2CE),
    chipFill = Color(0xFF0C1211),
    chipBorder = Color(0xFFFFFFFF),
    glassSurface = Color(0xFF0C1211),
    glassBorder = Color(0xFFFFFFFF),
    borderWidth = 2.dp,
    highContrast = true
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F6F5F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD8EFE9),
    onPrimaryContainer = Color(0xFF0B3D33),
    secondary = Color(0xFF1F6F5F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3F1EC),
    onSecondaryContainer = Color(0xFF0E3D34),
    tertiary = Color(0xFFF2A93B),
    onTertiary = Color(0xFF16211F),
    background = Color(0xFFF4F7F5),
    onBackground = Color(0xFF14201D),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14201D),
    surfaceVariant = Color(0xFFEAF2EE),
    onSurfaceVariant = Color(0xFF3E524D),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF0F6F3),
    surfaceContainerHighest = Color(0xFFE6EFEA),
    surfaceTint = Color(0xFF1F6F5F),
    outline = Color(0xFF4F6B64),
    outlineVariant = Color(0xFFB4C6C0),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFCE8E6),
    onErrorContainer = Color(0xFF7D1A15)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6FD0C2),
    onPrimary = Color(0xFF042520),
    primaryContainer = Color(0xFF15453C),
    onPrimaryContainer = Color(0xFFC5F4EC),
    secondary = Color(0xFF6FD0C2),
    onSecondary = Color(0xFF042520),
    secondaryContainer = Color(0xFF1A3A34),
    onSecondaryContainer = Color(0xFFD5F3ED),
    tertiary = Color(0xFFF2A93B),
    onTertiary = Color(0xFF16211F),
    background = Color(0xFF0E1614),
    onBackground = Color(0xFFE8F0EE),
    surface = Color(0xFF16221F),
    onSurface = Color(0xFFE8F0EE),
    surfaceVariant = Color(0xFF1E2F2B),
    onSurfaceVariant = Color(0xFFB4C7C2),
    surfaceContainerLowest = Color(0xFF121C1A),
    surfaceContainerLow = Color(0xFF16221F),
    surfaceContainer = Color(0xFF1A2824),
    surfaceContainerHigh = Color(0xFF20302C),
    surfaceContainerHighest = Color(0xFF263934),
    surfaceTint = Color(0xFF6FD0C2),
    outline = Color(0xFF7A9C93),
    outlineVariant = Color(0xFF354C46),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF56100D),
    errorContainer = Color(0xFF4A1816),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val HighContrastLightColors = lightColorScheme(
    primary = Color(0xFF094D40),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF094D40),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF094D40),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF094D40),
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
    surfaceTint = Color(0xFF094D40),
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
    surface = Color(0xFF0C1211),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF141E1C),
    onSurfaceVariant = Color(0xFFE8F0EE),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0C1211),
    surfaceContainer = Color(0xFF0C1211),
    surfaceContainerHigh = Color(0xFF141E1C),
    surfaceContainerHighest = Color(0xFF1C2926),
    surfaceTint = Color(0xFF7FF0DF),
    outline = Color(0xFFFFFFFF),
    outlineVariant = Color(0xFFD5DFDD),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF000000),
    errorContainer = Color(0xFF000000),
    onErrorContainer = Color(0xFFFFD2CE)
)

private val SentriShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
)

val LocalSentriColors = staticCompositionLocalOf { StandardLightExtended }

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
    darkTheme: Boolean = isSystemInDarkTheme(),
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
