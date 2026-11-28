package com.sirelon.marsroverphotos.presentation.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable

/**
 * Desktop implementation: No dynamic color support.
 */
@Composable
@ReadOnlyComposable
actual fun supportsDynamicColor(): Boolean {
    return false
}

/**
 * Desktop implementation: Return static dark color scheme.
 */
@Composable
@ReadOnlyComposable
actual fun getDynamicDarkColorScheme(): ColorScheme {
    return DarkColorPalette
}

/**
 * Desktop implementation: Return static light color scheme.
 */
@Composable
@ReadOnlyComposable
actual fun getDynamicLightColorScheme(): ColorScheme {
    return LightColorPalette
}
