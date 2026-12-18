package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = DarkMaroonPrimary,
    onPrimary = DarkOnMaroon,
    primaryContainer = DarkMaroonContainer,
    onPrimaryContainer = Color(0xFFFFDADA),
    secondary = DarkGoldSecondary,
    onSecondary = Color(0xFF3E2800),
    secondaryContainer = Color(0xFF5A3D00),
    onSecondaryContainer = SoftGoldContainer,
    tertiary = TempleGoldBright,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFD5C3B8),
    outline = Color(0xFF6B594F),
    outlineVariant = Color(0xFF473732),
    error = Color(0xFFFFB4AB)
)

private val LightColorScheme = lightColorScheme(
    primary = ShopMaroon,
    onPrimary = Color(0xFFFFFBF5),
    primaryContainer = ShopMaroonContainer,
    onPrimaryContainer = OnShopMaroonContainer,
    secondary = TempleGold,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = SoftGoldContainer,
    onSecondaryContainer = OnSoftGoldContainer,
    tertiary = ShopMaroonDark,
    onTertiary = Color(0xFFFFFBF5),
    background = PorcelainBackground,
    onBackground = InkCharcoal,
    surface = CardWhite,
    onSurface = InkCharcoal,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = MutedBronze,
    outline = WarmOutline,
    outlineVariant = WarmOutlineVariant,
    error = CrimsonUdari,
    onError = Color(0xFFFFFFFF),
    errorContainer = CrimsonUdariContainer,
    onErrorContainer = Color(0xFF410E0B)
)

val ShreeSaiShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ShreeSaiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = ShreeSaiShapes,
        content = content
    )
}
