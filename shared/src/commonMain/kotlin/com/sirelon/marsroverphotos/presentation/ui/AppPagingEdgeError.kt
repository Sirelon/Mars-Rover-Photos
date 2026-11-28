package com.sirelon.marsroverphotos.presentation.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.sirelon.marsroverphotos.presentation.theme.AppSpacing

/**
 * One-line "couldn't load more" pill with a Retry action, for the top or bottom edge of a paged
 * grid or pager whose `append` / `prepend` load failed. The page already on screen stays usable;
 * this only says that the next one did not arrive and offers `pagingItems.retry()`.
 *
 * Wrap-content and unpositioned: the caller aligns it (an overlay `align(BottomCenter)` on a
 * pager, a full-span `item` on a grid). A failed `refresh` is a different state — use
 * [AppEmptyState] for that.
 */
@Composable
fun AppPagingEdgeError(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    message: String = "Couldn't load more",
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = colors.errorContainer,
        contentColor = colors.onErrorContainer,
    ) {
        Row(
            modifier = Modifier.padding(start = AppSpacing.lg, end = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = message, style = MaterialTheme.typography.labelLarge)
            TextButton(
                onClick = onRetry,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.onErrorContainer),
            ) {
                Text(text = "Retry")
            }
        }
    }
}
