package `in`.spend.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Yellow = Color(0xFFFFD84A)
val Ink = Color(0xFF101418)
val Bad = Color(0xFFC2410C)
val Good = Color(0xFF15803D)

private val Light = lightColorScheme(
    primary = Ink, onPrimary = Color.White,
    secondary = Yellow, onSecondary = Ink,
    secondaryContainer = Yellow, onSecondaryContainer = Ink,
    background = Color.White, onBackground = Ink,
    surface = Color.White, onSurface = Ink,
    surfaceVariant = Color(0xFFF4F6F8), onSurfaceVariant = Color(0xFF5B6672),
    outline = Color(0xFFE3E7EC), outlineVariant = Color(0xFFE3E7EC),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFEEF1F4), onPrimary = Ink,
    secondary = Yellow, onSecondary = Ink,
    secondaryContainer = Yellow, onSecondaryContainer = Ink,
    background = Ink, onBackground = Color(0xFFEEF1F4),
    surface = Ink, onSurface = Color(0xFFEEF1F4),
    surfaceVariant = Color(0xFF18202A), onSurfaceVariant = Color(0xFF9AA6B2),
    outline = Color(0xFF26303A), outlineVariant = Color(0xFF26303A),
)

private val Type = Typography(
    headlineLarge = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 42.sp, lineHeight = 44.sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 22.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp),
)

@Composable
fun SpendTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Type, content = content)
}
