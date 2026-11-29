package com.sirelon.marsroverphotos.presentation.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import com.sirelon.marsroverphotos.presentation.navigation.LocalAboutCallbacks
import com.sirelon.marsroverphotos.presentation.theme.AppSize
import com.sirelon.marsroverphotos.presentation.theme.AppSpacing
import com.sirelon.marsroverphotos.presentation.theme.AppTypography
import com.sirelon.marsroverphotos.presentation.ui.AppButton
import com.sirelon.marsroverphotos.presentation.ui.AppIconBox
import com.sirelon.marsroverphotos.presentation.ui.CenteredColumn
import com.sirelon.marsroverphotos.presentation.ui.MaterialSymbol
import com.sirelon.marsroverphotos.presentation.ui.appContentWidth
import com.sirelon.marsroverphotos.presentation.viewmodels.ForceUpdateViewModel

/**
 * Shown instead of the whole app when this build is too old to use. No back, no dismiss: the only
 * way on is the update. See docs/RELEASE.md › Forcing an update.
 */
@Composable
fun ForceUpdateScreen(viewModel: ForceUpdateViewModel) {
    val storeUrl = LocalAboutCallbacks.current.rateAppUrl
    val uriHandler = LocalUriHandler.current
    LaunchedEffect(viewModel) {
        viewModel.openStoreEvents.collect { if (storeUrl.isNotBlank()) uriHandler.openUri(storeUrl) }
    }
    ForceUpdateContent(onUpdate = viewModel::onUpdateClick)
}

@Composable
fun ForceUpdateContent(onUpdate: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        CenteredColumn(
            modifier = Modifier
                .appContentWidth()
                .padding(horizontal = AppSpacing.xl),
        ) {
            AppIconBox(
                symbol = MaterialSymbol.SystemUpdate,
                container = colors.secondaryContainer,
                tint = colors.onSecondaryContainer,
                size = AppSize.iconBoxHero,
                iconSize = AppSize.iconDefault,
            )
            Spacer(modifier = Modifier.height(AppSpacing.xl))
            Text(
                text = "Update required",
                style = AppTypography.appTitle,
                color = colors.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(AppSpacing.sm))
            Text(
                text = "This version of Mars Rover Photos is no longer supported. Update to keep exploring Mars.",
                style = AppTypography.bodySecondary,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(AppSpacing.xl))
            AppButton(onClick = onUpdate) {
                Text(text = "Update")
            }
        }
    }
}
