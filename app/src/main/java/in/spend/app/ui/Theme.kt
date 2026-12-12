package `in`.spend.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalGroceryStore
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Brand: deep forest green with a fresh lime accent.
val Brand = Color(0xFF0B5D45)
val BrandDeep = Color(0xFF073D2E)
val Lime = Color(0xFFC8F169)
val Ink = Color(0xFF111714)
val Bad = Color(0xFFD9480F)
val Good = Color(0xFF12805C)
val CardPurple = Color(0xFF6C47FF)
val AutoBlue = Color(0xFF1E6FD9)

/** Kept for older call sites. */
val Yellow = Lime

val HeroBrush = Brush.linearGradient(listOf(Color(0xFF0E7355), BrandDeep))

private val Light = lightColorScheme(
    primary = Brand, onPrimary = Color.White,
    primaryContainer = Color(0xFFDCF2E8), onPrimaryContainer = BrandDeep,
    secondary = Lime, onSecondary = Ink,
    secondaryContainer = Color(0xFFEAF8CF), onSecondaryContainer = Ink,
    background = Color(0xFFF3F5F4), onBackground = Ink,
    surface = Color.White, onSurface = Ink,
    surfaceVariant = Color(0xFFEDF1EF), onSurfaceVariant = Color(0xFF65706A),
    surfaceContainerLow = Color.White, surfaceContainer = Color.White, surfaceContainerHigh = Color.White,
    outline = Color(0xFFE1E7E4), outlineVariant = Color(0xFFE9EEEB),
    error = Bad,
)
private val Dark = darkColorScheme(
    primary = Color(0xFF6EDCB0), onPrimary = Color(0xFF032619),
    primaryContainer = Color(0xFF12392C), onPrimaryContainer = Color(0xFFBFF0DA),
    secondary = Lime, onSecondary = Ink,
    secondaryContainer = Color(0xFF2B3A16), onSecondaryContainer = Color(0xFFE5F7C2),
    background = Color(0xFF0B100E), onBackground = Color(0xFFE8EEEB),
    surface = Color(0xFF141B18), onSurface = Color(0xFFE8EEEB),
    surfaceVariant = Color(0xFF1C2521), onSurfaceVariant = Color(0xFF9AA8A1),
    surfaceContainerLow = Color(0xFF141B18), surfaceContainer = Color(0xFF141B18), surfaceContainerHigh = Color(0xFF1A2220),
    outline = Color(0xFF26302C), outlineVariant = Color(0xFF202925),
    error = Color(0xFFFF8A5C),
)

private val Num = "tnum"
private val Type = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp, fontFeatureSettings = Num),
    headlineMedium = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = (-0.3).sp, fontFeatureSettings = Num),
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
)

@Composable
fun SpendTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Type, content = content)
}

/** One icon per category, drawn in a tinted tile. */
fun categoryIcon(c: String): ImageVector = when (c) {
    "Food" -> Icons.Rounded.Restaurant
    "Groceries" -> Icons.Rounded.LocalGroceryStore
    "Travel" -> Icons.Rounded.DirectionsCar
    "Fuel" -> Icons.Rounded.LocalGasStation
    "Shopping" -> Icons.Rounded.ShoppingBag
    "Bills" -> Icons.Rounded.Receipt
    "Rent" -> Icons.Rounded.Home
    "Health" -> Icons.Rounded.LocalHospital
    "Fun" -> Icons.Rounded.Movie
    "Education" -> Icons.Rounded.School
    "Family" -> Icons.Rounded.People
    "Investment" -> Icons.Rounded.TrendingUp
    "Self transfer" -> Icons.Rounded.SwapHoriz
    "Card bill" -> Icons.Rounded.CreditCard
    else -> Icons.Rounded.Category
}
