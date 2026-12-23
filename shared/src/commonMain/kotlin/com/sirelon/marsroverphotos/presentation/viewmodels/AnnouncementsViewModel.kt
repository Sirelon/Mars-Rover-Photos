package com.sirelon.marsroverphotos.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sirelon.marsroverphotos.domain.announcements.Announcement
import com.sirelon.marsroverphotos.domain.repositories.AnnouncementsRepository
import com.sirelon.marsroverphotos.domain.settings.AppSettings
import com.sirelon.marsroverphotos.platform.Tracker
import com.sirelon.marsroverphotos.presentation.navigation.isOpenableLink
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Which announcement cards the Rovers list shows, under the release card.
 *
 * - Never on the first launch, the same quiet first visit the release card keeps.
 * - Every active announcement the user has not opened or dismissed, ordered by document id.
 * - Not one whose link this build cannot open: the collection is shared with newer builds, which
 *   may link to screens this one does not have.
 */
class AnnouncementsViewModel(
    private val repository: AnnouncementsRepository,
    private val appSettings: AppSettings,
    private val tracker: Tracker,
) : ViewModel() {

    private val _announcements = MutableStateFlow<ImmutableList<Announcement>>(persistentListOf())
    val announcements: StateFlow<ImmutableList<Announcement>> = _announcements.asStateFlow()

    private val _isLoading = MutableStateFlow(true)

    /** True until it is known which cards show; a lower-priority notice waits for it. */
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    /** Cards this instance has already reported as shown — a recomposition must not re-log one. */
    private val shown = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            if (appSettings.launchCount >= MIN_LAUNCHES_FOR_CARD) {
                val done = appSettings.doneAnnouncementIds
                _announcements.value = repository.getAnnouncements()
                    .filter { it.id !in done && isOpenableLink(it.link) }
                    .toImmutableList()
            }
            _isLoading.value = false
        }
    }

    fun onShown(announcement: Announcement) {
        if (!shown.add(announcement.id)) return
        tracker.trackEvent("announcement_shown", announcement.params())
    }

    fun onOpened(announcement: Announcement) {
        markDone(announcement)
        tracker.trackEvent("announcement_opened", announcement.params())
    }

    fun onDismissed(announcement: Announcement) {
        markDone(announcement)
        tracker.trackEvent("announcement_dismissed", announcement.params())
    }

    private fun markDone(announcement: Announcement) {
        appSettings.markAnnouncementDone(announcement.id)
        _announcements.update { list -> list.filter { it.id != announcement.id }.toImmutableList() }
    }

    private fun Announcement.params(): Map<String, String> = mapOf("id" to id)

    private companion object {
        /** Matches the release card: the first launch stays quiet. */
        const val MIN_LAUNCHES_FOR_CARD = 2
    }
}
