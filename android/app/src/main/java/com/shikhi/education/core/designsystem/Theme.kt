package com.shikhi.education.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shikhi.education.R
import com.shikhi.education.core.model.ThemeMode

// Indigo/blue education identity with a teal secondary and warm amber accent.
private val LightColors = lightColorScheme(
    primary = Color(0xFF3949AB),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDEE0FF),
    onPrimaryContainer = Color(0xFF00105C),
    secondary = Color(0xFF00796B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFB2EBE2),
    onSecondaryContainer = Color(0xFF00201C),
    tertiary = Color(0xFFB45309),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDDB8),
    onTertiaryContainer = Color(0xFF2D1600),
    background = Color(0xFFF7F8FF),
    onBackground = Color(0xFF1A1B21),
    surface = Color(0xFFF7F8FF),
    onSurface = Color(0xFF1A1B21),
    surfaceVariant = Color(0xFFE2E1EC),
    onSurfaceVariant = Color(0xFF45464F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F2FB),
    surfaceContainer = Color(0xFFEBECF6),
    surfaceContainerHigh = Color(0xFFE5E7F0),
    surfaceContainerHighest = Color(0xFFDFE1EA),
    outline = Color(0xFF767680),
    outlineVariant = Color(0xFFC6C5D0),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFBAC3FF),
    onPrimary = Color(0xFF0F2290),
    primaryContainer = Color(0xFF283593),
    onPrimaryContainer = Color(0xFFDEE0FF),
    secondary = Color(0xFF82D5C8),
    onSecondary = Color(0xFF003731),
    secondaryContainer = Color(0xFF005048),
    onSecondaryContainer = Color(0xFFB2EBE2),
    tertiary = Color(0xFFFFB870),
    onTertiary = Color(0xFF4A2800),
    tertiaryContainer = Color(0xFF6A3B00),
    onTertiaryContainer = Color(0xFFFFDDB8),
    background = Color(0xFF121318),
    onBackground = Color(0xFFE3E1E9),
    surface = Color(0xFF121318),
    onSurface = Color(0xFFE3E1E9),
    surfaceVariant = Color(0xFF45464F),
    onSurfaceVariant = Color(0xFFC6C5D0),
    surfaceContainerLowest = Color(0xFF0D0E13),
    surfaceContainerLow = Color(0xFF1A1B21),
    surfaceContainer = Color(0xFF1E1F25),
    surfaceContainerHigh = Color(0xFF292A2F),
    surfaceContainerHighest = Color(0xFF34343A),
    outline = Color(0xFF90909A),
    outlineVariant = Color(0xFF45464F),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

val HindSiliguri = FontFamily(
    Font(R.font.hind_siliguri_regular, FontWeight.Normal),
    Font(R.font.hind_siliguri_medium, FontWeight.Medium),
    Font(R.font.hind_siliguri_semibold, FontWeight.SemiBold),
    Font(R.font.hind_siliguri_bold, FontWeight.Bold),
)

/** Bangla glyphs have tall conjuncts and vowel signs; give them a bit more line height. */
private fun TextStyle.bangla(): TextStyle = copy(
    fontFamily = HindSiliguri,
    lineHeight = lineHeight * 1.12f,
)

private val BaseTypography = Typography()
val ShikhiTypography = Typography(
    displayLarge = BaseTypography.displayLarge.bangla(),
    displayMedium = BaseTypography.displayMedium.bangla(),
    displaySmall = BaseTypography.displaySmall.bangla(),
    headlineLarge = BaseTypography.headlineLarge.bangla().copy(fontWeight = FontWeight.SemiBold),
    headlineMedium = BaseTypography.headlineMedium.bangla().copy(fontWeight = FontWeight.SemiBold),
    headlineSmall = BaseTypography.headlineSmall.bangla().copy(fontWeight = FontWeight.SemiBold),
    titleLarge = BaseTypography.titleLarge.bangla().copy(fontWeight = FontWeight.SemiBold),
    titleMedium = BaseTypography.titleMedium.bangla().copy(fontWeight = FontWeight.SemiBold),
    titleSmall = BaseTypography.titleSmall.bangla().copy(fontWeight = FontWeight.Medium),
    bodyLarge = BaseTypography.bodyLarge.bangla(),
    bodyMedium = BaseTypography.bodyMedium.bangla(),
    bodySmall = BaseTypography.bodySmall.bangla(),
    labelLarge = BaseTypography.labelLarge.bangla().copy(fontWeight = FontWeight.Medium),
    labelMedium = BaseTypography.labelMedium.bangla(),
    labelSmall = BaseTypography.labelSmall.bangla(),
)

val ShikhiShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun isDark(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun ShikhiTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = isDark(themeMode)
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = ShikhiTypography,
        shapes = ShikhiShapes,
        content = content,
    )
}
