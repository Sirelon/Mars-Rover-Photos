package com.sirelon.marsroverphotos.presentation.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.window.core.layout.WindowSizeClass.Companion.WIDTH_DP_EXPANDED_LOWER_BOUND
import com.sirelon.marsroverphotos.presentation.theme.AppSize

/**
 * Content width for a screen that should not stretch on wide windows: fills the width until the
 * window reaches the EXPANDED width class (the same adaptive source the navigation suite uses),
 * then caps at [AppSize.contentMaxWidth]. Apply it to the content container, inside a parent that
 * centers it (`horizontalAlignment = CenterHorizontally` / `contentAlignment = TopCenter`).
 */
@Composable
fun Modifier.appContentWidth(): Modifier =
    if (currentWindowAdaptiveInfo().windowSizeClass.isWidthAtLeastBreakpoint(WIDTH_DP_EXPANDED_LOWER_BOUND)) {
        widthIn(max = AppSize.contentMaxWidth)
    } else {
        fillMaxWidth()
    }
