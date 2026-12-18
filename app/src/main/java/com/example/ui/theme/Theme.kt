package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Always-bright daylight color scheme for clear shop counter visibility
private val DaylightColorScheme = lightColorScheme(
    primary = SaffronPrimary,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = SaffronContainer,
    onPrimaryContainer = OnSaffronContainer,
    secondary = WarmGold,
    onSecondary = Color(0xFF281700),
    secondaryContainer = SoftGoldContainer,
    onSecondaryContainer = OnSoftGoldContainer,
    tertiary = SaffronDeep,
    onTertiary = Color(0xFFFFFFFF),
    background = IvoryBackground,
    onBackground = EspressoInk,
    surface = CardWhite,
    onSurface = EspressoInk,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = MutedBronze,
    outline = WarmOutline,
    outlineVariant = WarmOutlineVariant,
    error = CrimsonUdari,
    onError = Color(0xFFFFFFFF),
    errorContainer = CrimsonUdariContainer,
    onErrorContainer = Color(0xFF7F1D1D)
)

val ShreeSaiShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ShreeSaiTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = DaylightColorScheme,
        typography = Typography,
        shapes = ShreeSaiShapes,
        content = content
    )
}
