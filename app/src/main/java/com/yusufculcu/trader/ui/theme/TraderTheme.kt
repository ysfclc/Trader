package com.yusufculcu.trader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.res.colorResource
import com.yusufculcu.trader.R

@Composable
fun TraderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val semanticColors = TraderSemanticColors(
        surfaceRaised = colorResource(R.color.trader_surface_raised),
        border = colorResource(R.color.trader_border),
        textPrimary = colorResource(R.color.trader_text_primary),
        textSecondary = colorResource(R.color.trader_text_secondary),
        textDisabled = colorResource(R.color.trader_text_disabled),
        success = colorResource(R.color.trader_success),
        warning = colorResource(R.color.trader_warning),
        danger = colorResource(R.color.trader_danger),
        info = colorResource(R.color.trader_info)
    )

    val colors = if (darkTheme) {
        darkColorScheme(
            primary = colorResource(R.color.trader_primary),
            onPrimary = colorResource(R.color.trader_on_primary),
            primaryContainer = colorResource(R.color.trader_primary_container),
            onPrimaryContainer = colorResource(R.color.trader_on_primary_container),
            secondary = colorResource(R.color.trader_secondary),
            onSecondary = colorResource(R.color.trader_on_secondary),
            secondaryContainer = colorResource(R.color.trader_secondary_container),
            onSecondaryContainer = colorResource(R.color.trader_on_secondary_container),
            tertiary = colorResource(R.color.trader_tertiary),
            onTertiary = colorResource(R.color.trader_on_tertiary),
            tertiaryContainer = colorResource(R.color.trader_tertiary_container),
            onTertiaryContainer = colorResource(R.color.trader_on_tertiary_container),
            background = colorResource(R.color.trader_background),
            onBackground = colorResource(R.color.trader_on_background),
            surface = colorResource(R.color.trader_surface),
            onSurface = colorResource(R.color.trader_on_surface),
            surfaceVariant = colorResource(R.color.trader_surface_variant),
            onSurfaceVariant = colorResource(R.color.trader_on_surface_variant),
            outline = colorResource(R.color.trader_outline),
            outlineVariant = colorResource(R.color.trader_outline_variant),
            error = colorResource(R.color.trader_error),
            onError = colorResource(R.color.trader_on_error),
            errorContainer = colorResource(R.color.trader_error_container),
            onErrorContainer = colorResource(R.color.trader_on_error_container),
            inverseSurface = colorResource(R.color.trader_inverse_surface),
            inverseOnSurface = colorResource(R.color.trader_inverse_on_surface),
            inversePrimary = colorResource(R.color.trader_inverse_primary)
        )
    } else {
        lightColorScheme(
            primary = colorResource(R.color.trader_primary),
            onPrimary = colorResource(R.color.trader_on_primary),
            primaryContainer = colorResource(R.color.trader_primary_container),
            onPrimaryContainer = colorResource(R.color.trader_on_primary_container),
            secondary = colorResource(R.color.trader_secondary),
            onSecondary = colorResource(R.color.trader_on_secondary),
            secondaryContainer = colorResource(R.color.trader_secondary_container),
            onSecondaryContainer = colorResource(R.color.trader_on_secondary_container),
            tertiary = colorResource(R.color.trader_tertiary),
            onTertiary = colorResource(R.color.trader_on_tertiary),
            tertiaryContainer = colorResource(R.color.trader_tertiary_container),
            onTertiaryContainer = colorResource(R.color.trader_on_tertiary_container),
            background = colorResource(R.color.trader_background),
            onBackground = colorResource(R.color.trader_on_background),
            surface = colorResource(R.color.trader_surface),
            onSurface = colorResource(R.color.trader_on_surface),
            surfaceVariant = colorResource(R.color.trader_surface_variant),
            onSurfaceVariant = colorResource(R.color.trader_on_surface_variant),
            outline = colorResource(R.color.trader_outline),
            outlineVariant = colorResource(R.color.trader_outline_variant),
            error = colorResource(R.color.trader_error),
            onError = colorResource(R.color.trader_on_error),
            errorContainer = colorResource(R.color.trader_error_container),
            onErrorContainer = colorResource(R.color.trader_on_error_container),
            inverseSurface = colorResource(R.color.trader_inverse_surface),
            inverseOnSurface = colorResource(R.color.trader_inverse_on_surface),
            inversePrimary = colorResource(R.color.trader_inverse_primary)
        )
    }

    CompositionLocalProvider(LocalTraderSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colors,
            typography = TraderTypography,
            shapes = TraderShapes,
            content = content
        )
    }
}
