package com.sirelon.marsroverphotos.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.result.LocalResultEventBus
import com.sirelon.marsroverphotos.domain.models.mission.RoverMissionData
import com.sirelon.marsroverphotos.presentation.navigation.CameraFilterResult
import com.sirelon.marsroverphotos.presentation.theme.AppSize
import com.sirelon.marsroverphotos.presentation.theme.AppSpacing
import com.sirelon.marsroverphotos.presentation.ui.AppButton
import com.sirelon.marsroverphotos.presentation.ui.AppOutlinedButton
import com.sirelon.marsroverphotos.presentation.viewmodels.PhotosFiltersViewModel
import org.koin.compose.viewmodel.koinViewModel

/**
 * Filters bottom sheet — camera selection, date navigation shortcuts, and appearance toggles.
 * Opens with the feed's [cameras]. Camera selection is staged locally; Apply sends it back to that
 * rover's feed as a [CameraFilterResult]. The appearance toggle writes straight to the setting.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PhotosFiltersScreen(
    roverId: Long,
    cameras: Set<String>,
    onDismiss: () -> Unit,
    onOpenDateJumpPicker: () -> Unit,
    viewModel: PhotosFiltersViewModel = koinViewModel(),
) {
    val showCameraName by viewModel.showCameraName.collectAsStateWithLifecycle()
    val roverCameras = RoverMissionData.getCamerasForRover(roverId)
    val resultBus = LocalResultEventBus.current

    // Pending camera selection — committed only when Apply is tapped.
    var pendingCameras by remember(cameras) { mutableStateOf(cameras) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.xl)
                .padding(bottom = AppSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg)
        ) {
            Text(
                text = "Filters",
                style = MaterialTheme.typography.headlineSmall,
            )

            // ── Camera ──────────────────────────────────────────────────────────
            if (roverCameras.isNotEmpty()) {
                Text(
                    text = "Camera",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    FilterChip(
                        selected = pendingCameras.isEmpty(),
                        onClick = { pendingCameras = emptySet() },
                        label = { Text("All") },
                    )
                    roverCameras.forEach { camera ->
                        val selected = camera.name in pendingCameras
                        FilterChip(
                            selected = selected,
                            onClick = {
                                pendingCameras = if (selected) {
                                    pendingCameras - camera.name
                                } else {
                                    pendingCameras + camera.name
                                }
                            },
                            label = { Text(camera.name) },
                        )
                    }
                }

                HorizontalDivider()
            }

            // ── Date ─────────────────────────────────────────────────────────────
            Text(
                text = "Date",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AppOutlinedButton(
                onClick = onOpenDateJumpPicker,
                modifier = Modifier.fillMaxWidth().heightIn(min = AppSize.sheetButtonHeight),
            ) {
                Text("Jump to date")
            }

            HorizontalDivider()

            // ── Appearance ───────────────────────────────────────────────────────
            Text(
                text = "Appearance",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Show camera name",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Switch(
                    checked = showCameraName,
                    onCheckedChange = viewModel::setShowCameraName,
                )
            }

            HorizontalDivider()

            // ── Apply ────────────────────────────────────────────────────────────
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            AppButton(
                modifier = Modifier.fillMaxWidth().heightIn(min = AppSize.sheetButtonHeight),
                onClick = {
                    resultBus.sendResult(CameraFilterResult.key(roverId), CameraFilterResult(pendingCameras))
                    onDismiss()
                },
            ) {
                Text("Apply")
            }
        }
    }
}
