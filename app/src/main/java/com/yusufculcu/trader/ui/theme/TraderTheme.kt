package com.yusufculcu.trader.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.core.view.WindowCompat

object TraderSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val xxl = 40.dp
    val xxxl = 48.dp
}

object TraderCorners {
    val control = 8.dp
    val compact = 12.dp
    val card = 16.dp
    val modal = 24.dp
}

object TraderMotion {
    const val feedbackMillis = 120
    const val componentMillis = 180
    const val screenMillis = 260
}

object TraderLayout {
    val minimumTouchTarget = 48.dp
    val compactBreakpoint = 600.dp
    val mediumBreakpoint = 840.dp
    val contentMaxWidth = 720.dp
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF246B50),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCEFE3),
    onPrimaryContainer = Color(0xFF123D2A),
    secondary = Color(0xFF356B9A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0EBF6),
    onSecondaryContainer = Color(0xFF183C5C),
    tertiary = Color(0xFF98651B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF6E8CC),
    onTertiaryContainer = Color(0xFF51350D),
    error = Color(0xFFB44747),
    onError = Color(0xFFFFFFFF),
    background = Color(0xFFF7F8F5),
    onBackground = Color(0xFF18221B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF18221B),
    surfaceVariant = Color(0xFFEFF2ED),
    onSurfaceVariant = Color(0xFF647168),
    outline = Color(0xFFDFE5DE),
    outlineVariant = Color(0xFFE7ECE6)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF83C6A0),
    onPrimary = Color(0xFF0F2A1D),
    primaryContainer = Color(0xFF234C38),
    onPrimaryContainer = Color(0xFFD7F2E0),
    secondary = Color(0xFF8CBCEB),
    onSecondary = Color(0xFF102B44),
    secondaryContainer = Color(0xFF263D52),
    onSecondaryContainer = Color(0xFFDCEBFA),
    tertiary = Color(0xFFE8BD70),
    onTertiary = Color(0xFF38250A),
    tertiaryContainer = Color(0xFF513D1B),
    onTertiaryContainer = Color(0xFFF6E6C6),
    error = Color(0xFFF09A93),
    onError = Color(0xFF4C1715),
    background = Color(0xFF111613),
    onBackground = Color(0xFFF0F4EF),
    surface = Color(0xFF1B221E),
    onSurface = Color(0xFFF0F4EF),
    surfaceVariant = Color(0xFF222B25),
    onSurfaceVariant = Color(0xFFA6B2A8),
    outline = Color(0xFF303B33),
    outlineVariant = Color(0xFF3A473E)
)

private val TraderTypography = Typography(
    displayLarge = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.4).sp),
    displayMedium = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.3).sp),
    displaySmall = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium),
    headlineLarge = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    headlineMedium = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    headlineSmall = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
)

private val TraderShapes = Shapes(
    extraSmall = RoundedCornerShape(TraderCorners.control),
    small = RoundedCornerShape(TraderCorners.compact),
    medium = RoundedCornerShape(TraderCorners.card),
    large = RoundedCornerShape(TraderCorners.modal),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TraderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context.findActivity()

    if (activity != null && !view.isInEditMode) {
        SideEffect {
            @Suppress("DEPRECATION")
            activity.window.statusBarColor = colors.background.toArgb()
            @Suppress("DEPRECATION")
            activity.window.navigationBarColor = colors.surface.toArgb()
            val controller = WindowCompat.getInsetsController(activity.window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colors,
        typography = TraderTypography,
        shapes = TraderShapes,
        content = content
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
