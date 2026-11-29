package com.sirelon.marsroverphotos.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sirelon.marsroverphotos.domain.releasenotes.compareVersions
import com.sirelon.marsroverphotos.domain.repositories.ReleaseNotesRepository
import com.sirelon.marsroverphotos.platform.AppStore
import com.sirelon.marsroverphotos.platform.AppUpdate
import com.sirelon.marsroverphotos.platform.BuildInfo
import com.sirelon.marsroverphotos.platform.Tracker
import com.sirelon.marsroverphotos.platform.currentAppStore
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * The forced-update gate: whether this build is too old to use, decided once per launch.
 *
 * The app keeps running while the check is in flight and only swaps to the blocking screen once
 * it says so, so a slow or failed fetch never holds anyone up. On Android the Play update screen
 * opens at once; the blocking screen sits under it for a user who backs out.
 */
class ForceUpdateViewModel(
    private val releaseNotesRepository: ReleaseNotesRepository,
    private val appUpdate: AppUpdate,
    private val tracker: Tracker,
) : ViewModel() {

    private val _updateRequired = MutableStateFlow(false)
    val updateRequired: StateFlow<Boolean> = _updateRequired.asStateFlow()

    private val _openStoreEvents = Channel<Unit>(Channel.BUFFERED)

    /** Emits when the platform has no update flow of its own and the store listing must open. */
    val openStoreEvents: Flow<Unit> = _openStoreEvents.receiveAsFlow()

    init {
        viewModelScope.launch {
            var offered: Boolean? = null
            val required = isUpdateRequired(
                store = currentAppStore,
                installedVersion = BuildInfo.versionName,
                requiredVersion = releaseNotesRepository.getRequiredVersion(),
                isUpdateOffered = { appUpdate.isUpdateOffered().also { offered = it } },
            )
            if (!required) return@launch
            _updateRequired.value = true
            tracker.trackEvent("force_update_shown", mapOf("version" to BuildInfo.versionName))
            // Only where the store said it has the update: Play's own screen. iOS has no in-app
            // flow, and sending the user to the App Store unasked would be a jump, not a prompt.
            if (offered == true) appUpdate.startUpdate()
        }
    }

    fun onUpdateClick() {
        tracker.trackClick("force_update_update")
        viewModelScope.launch {
            if (!appUpdate.startUpdate()) _openStoreEvents.send(Unit)
        }
    }
}

/**
 * Whether a build must update before it can be used.
 *
 * - A build with no store (desktop) or no published requirement never blocks.
 * - A version that is not `major.minor.patch` never blocks: a desktop run reports "unknown".
 * - A build at or above [requiredVersion] never blocks.
 * - Otherwise it blocks unless the store says it has nothing to deliver. [isUpdateOffered] returns
 *   null where the platform cannot ask its store (iOS); the release notes' per-store `active` flag
 *   already says the App Store serves the version.
 */
internal suspend fun isUpdateRequired(
    store: AppStore?,
    installedVersion: String,
    requiredVersion: String?,
    isUpdateOffered: suspend () -> Boolean?,
): Boolean {
    if (store == null || requiredVersion == null) return false
    if (installedVersion.substringBefore('.').toIntOrNull() == null) return false
    if (compareVersions(installedVersion, requiredVersion) >= 0) return false
    return isUpdateOffered() != false
}
