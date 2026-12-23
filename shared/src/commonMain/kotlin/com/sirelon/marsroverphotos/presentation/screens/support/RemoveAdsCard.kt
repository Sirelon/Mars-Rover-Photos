package com.sirelon.marsroverphotos.presentation.screens.support

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.sirelon.marsroverphotos.presentation.ui.AppNoticeCard
import com.sirelon.marsroverphotos.presentation.ui.MaterialSymbol

/** Lazy-list key of the card; the lists that hold it key their other items by photo or rover id. */
const val REMOVE_ADS_CARD_KEY = "remove-ads-card"

/**
 * The dismissible "Remove ads" card a list shows in one slot; a tap leads to the Support screen.
 * The wording names the purchase, never a request for support: AdMob forbids that next to an ad.
 */
@Composable
fun RemoveAdsCard(
    onShown: () -> Unit,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) { onShown() }
    AppNoticeCard(
        icon = MaterialSymbol.Coffee,
        title = "Remove ads",
        sub = "For 30 days or for good, your choice",
        onClick = onClick,
        onDismiss = onDismiss,
        modifier = modifier,
    )
}
