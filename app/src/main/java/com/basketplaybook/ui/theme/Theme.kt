package com.basketplaybook.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Orange = Color(0xFFE8590C)
private val OrangeLight = Color(0xFFFFB68F)
private val Navy = Color(0xFF1B2B44)

private val LightColors = lightColorScheme(
    primary = Orange,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBCB),
    onPrimaryContainer = Color(0xFF3A0B00),
    secondary = Navy,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6E3FF),
    onSecondaryContainer = Color(0xFF0A1B33),
    background = Color(0xFFFBF8F6),
    surface = Color(0xFFFBF8F6),
)

private val DarkColors = darkColorScheme(
    primary = OrangeLight,
    onPrimary = Color(0xFF5A1C00),
    primaryContainer = Color(0xFF7F2C00),
    onPrimaryContainer = Color(0xFFFFDBCB),
    secondary = Color(0xFFAFC6F0),
    onSecondary = Color(0xFF14243B),
    secondaryContainer = Color(0xFF2E405C),
    onSecondaryContainer = Color(0xFFD6E3FF),
)

@Composable
fun BasketPlayBookTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
}

/** Kolory boiska – stałe niezależnie od motywu, żeby diagramy wyglądały tak samo. */
object CourtColors {
    val Margin = Color(0xFF2F3B4A)
    val Floor = Color(0xFFDDA563)
    val Paint = Color(0xFFC9773E)
    val Line = Color(0xFFFFFFFF)
    val Offense = Color(0xFF1E4F9C)
    val Defense = Color(0xFFC62828)
    val Ball = Color(0xFFF57C00)
    val BallSeam = Color(0xFF3E2000)
    val PassPath = Color(0xFF3E2000)
}
