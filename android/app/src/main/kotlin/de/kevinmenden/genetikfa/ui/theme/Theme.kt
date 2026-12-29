package de.kevinmenden.genetikfa.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Ruhiges Petrol als Akzent; feste Farben statt Systemfarben, damit die App überall gleich aussieht. */
private val Light = lightColorScheme(
    primary = Color(0xFF00696E), onPrimary = Color.White,
    primaryContainer = Color(0xFF9CF0F5), onPrimaryContainer = Color(0xFF002022),
    secondary = Color(0xFF4A6365), secondaryContainer = Color(0xFFCCE8E9), onSecondaryContainer = Color(0xFF051F21),
    tertiary = Color(0xFF4D5F7C), tertiaryContainer = Color(0xFFD5E3FF),
    background = Color(0xFFF7FAFA), surface = Color(0xFFF7FAFA),
    surfaceContainerLow = Color(0xFFF0F4F4), surfaceContainer = Color(0xFFEAEFEF), surfaceContainerHigh = Color(0xFFE5E9E9),
    error = Color(0xFFBA1A1A),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF80D4D9), onPrimary = Color(0xFF003739),
    primaryContainer = Color(0xFF004F53), onPrimaryContainer = Color(0xFF9CF0F5),
    secondary = Color(0xFFB0CCCD), secondaryContainer = Color(0xFF324B4D), onSecondaryContainer = Color(0xFFCCE8E9),
    tertiary = Color(0xFFB5C7E9), tertiaryContainer = Color(0xFF354763),
    background = Color(0xFF0F1415), surface = Color(0xFF0F1415),
    surfaceContainerLow = Color(0xFF171D1D), surfaceContainer = Color(0xFF1B2121), surfaceContainerHigh = Color(0xFF252B2B),
)

/** Markierungsfarben wie in der iOS-App */
object HighlightColors {
    val yellow = Color(0xFFFFCC1A)
    val green = Color(0xFF4DCC73)
    val blue = Color(0xFF4D9EFF)
    val pink = Color(0xFFFF6B9E)
    fun of(name: String) = when (name) { "green" -> green; "blue" -> blue; "pink" -> pink; else -> yellow }
}

private val base = Typography()
private val AppTypography = base.copy(
    displayMedium = base.displayMedium.copy(fontWeight = FontWeight.Bold),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
)

/** Für Buchzitate */
val QuoteStyle = TextStyle(fontFamily = FontFamily.Serif, fontSize = 17.sp, lineHeight = 25.sp)

@Composable
fun GenetikTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = AppTypography, content = content)
}
