package com.yusufculcu.trader.ui.theme

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Product-level layout and motion tokens. Components consume these, never raw values. */
object TraderTokens {
    object Space {
        val x1 = 4.dp
        val x2 = 8.dp
        val x3 = 12.dp
        val x4 = 16.dp
        val x6 = 24.dp
        val x8 = 32.dp
        val x10 = 40.dp
        val x12 = 48.dp
        val compactRow = 52.dp
        val comfortableRow = 64.dp
    }

    object Radius {
        val small = 8.dp
        val medium = 12.dp
        val card = 16.dp
        val large = 24.dp
        val sheet = 28.dp
    }

    object Elevation {
        val flat = 0.dp
        val subtle = 1.dp
        val raised = 3.dp
        val modal = 6.dp
    }

    object Stroke {
        val standard = 1.dp
    }

    object Motion {
        const val pressedMs = 120
        const val controlMs = 180
        const val contentMs = 240
        const val navigationMs = 320
        val enter = LinearOutSlowInEasing
        val exit = FastOutLinearInEasing
        val standard = FastOutSlowInEasing
    }

    object Layer {
        const val base = 0f
        const val stickyChrome = 10f
        const val menu = 20f
        const val scrim = 30f
        const val modal = 40f
        const val systemOverlay = 50f
    }

    object Breakpoint {
        val compactMax = 600.dp
        val mediumMax = 840.dp
        val readingWidth = 680.dp
        val contentMax = 960.dp
    }

    object Gutter {
        val compact = 16.dp
        val medium = 24.dp
        val expanded = 32.dp
    }
}

enum class TraderDensityMode {
    COMFORTABLE,
    COMPACT
}

data class TraderSemanticColors(
    val surfaceRaised: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textDisabled: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val info: Color
)

internal val LocalTraderSemanticColors = staticCompositionLocalOf {
    TraderSemanticColors(
        surfaceRaised = Color.Unspecified,
        border = Color.Unspecified,
        textPrimary = Color.Unspecified,
        textSecondary = Color.Unspecified,
        textDisabled = Color.Unspecified,
        success = Color.Unspecified,
        warning = Color.Unspecified,
        danger = Color.Unspecified,
        info = Color.Unspecified
    )
}

val MaterialTheme.traderColors: TraderSemanticColors
    @Composable
    @ReadOnlyComposable
    get() = LocalTraderSemanticColors.current

internal val TraderTypography = Typography(
    displayLarge = traderTextStyle(28, 36, FontWeight.SemiBold),
    displayMedium = traderTextStyle(28, 36, FontWeight.SemiBold),
    displaySmall = traderTextStyle(28, 36, FontWeight.SemiBold),
    headlineLarge = traderTextStyle(28, 36, FontWeight.SemiBold),
    headlineMedium = traderTextStyle(28, 36, FontWeight.SemiBold),
    headlineSmall = traderTextStyle(28, 36, FontWeight.SemiBold),
    titleLarge = traderTextStyle(20, 28, FontWeight.SemiBold),
    titleMedium = traderTextStyle(16, 24, FontWeight.Medium),
    titleSmall = traderTextStyle(16, 24, FontWeight.Medium),
    bodyLarge = traderTextStyle(16, 24, FontWeight.Normal),
    bodyMedium = traderTextStyle(14, 20, FontWeight.Normal),
    bodySmall = traderTextStyle(12, 16, FontWeight.Normal),
    labelLarge = traderTextStyle(14, 20, FontWeight.Medium),
    labelMedium = traderTextStyle(12, 16, FontWeight.Medium),
    labelSmall = traderTextStyle(12, 16, FontWeight.Medium)
)

internal val TraderShapes = Shapes(
    extraSmall = RoundedCornerShape(TraderTokens.Radius.small),
    small = RoundedCornerShape(TraderTokens.Radius.medium),
    medium = RoundedCornerShape(TraderTokens.Radius.card),
    large = RoundedCornerShape(TraderTokens.Radius.large),
    extraLarge = RoundedCornerShape(TraderTokens.Radius.sheet)
)

private fun traderTextStyle(size: Int, lineHeight: Int, weight: FontWeight) = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = 0.sp
)
