package com.yusufculcu.trader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Trader design system. One operating workspace: calm, premium, phone-first.
 * The lime and teal identity is refined away from neon toward deep green
 * surfaces with a soft lime signal colour. Tokens cover colour (dark and
 * light, accessible contrast), typography, shapes and spacing so screens
 * stop inventing their own values.
 */
object TraderSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val screen = 16.dp
    /** Minimum touch target everywhere. */
    val touchTarget = 48.dp
}

/** Status colours with meaning, shared by chips, cards and run states. */
object TraderStatusColors {
    val ready = Color(0xFF7BC47F)
    val waiting = Color(0xFFE3B341)
    val blocked = Color(0xFFF08A80)
    val running = Color(0xFF62D8C2)
    val neutral = Color(0xFF9DB3AC)
}

private val TraderDarkColors = darkColorScheme(
    primary = Color(0xFFB9E986),
    onPrimary = Color(0xFF1A2B0E),
    primaryContainer = Color(0xFF2A4420),
    onPrimaryContainer = Color(0xFFD8F3BE),
    secondary = Color(0xFF62D8C2),
    onSecondary = Color(0xFF06231E),
    secondaryContainer = Color(0xFF14423A),
    onSecondaryContainer = Color(0xFFC2F2E6),
    tertiary = Color(0xFFE3B341),
    onTertiary = Color(0xFF33260A),
    background = Color(0xFF0C1210),
    onBackground = Color(0xFFE9F0EC),
    surface = Color(0xFF141C19),
    onSurface = Color(0xFFE9F0EC),
    surfaceVariant = Color(0xFF212C28),
    onSurfaceVariant = Color(0xFFB9C8C1),
    outline = Color(0xFF42524C),
    outlineVariant = Color(0xFF2C3833),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC)
)

private val TraderLightColors = lightColorScheme(
    primary = Color(0xFF3E6B1F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD8F3BE),
    onPrimaryContainer = Color(0xFF1A2B0E),
    secondary = Color(0xFF0B6B5C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC2F2E6),
    onSecondaryContainer = Color(0xFF06231E),
    tertiary = Color(0xFF7A5A12),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF6F8F4),
    onBackground = Color(0xFF161D19),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF161D19),
    surfaceVariant = Color(0xFFE3EAE2),
    onSurfaceVariant = Color(0xFF44524B),
    outline = Color(0xFF71827A),
    outlineVariant = Color(0xFFC4D0C8),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

private val TraderTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 20.sp, lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp, lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 16.sp, lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 14.sp, lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp, lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp, lineHeight = 18.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium,
        fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.4.sp
    )
)

private val TraderShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TraderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) TraderDarkColors else TraderLightColors,
        typography = TraderTypography,
        shapes = TraderShapes,
        content = content
    )
}
