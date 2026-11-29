package com.sirelon.marsroverphotos.domain.repositories

import com.sirelon.marsroverphotos.domain.announcements.Announcement
import kotlinx.collections.immutable.ImmutableList

interface AnnouncementsRepository {
    /**
     * The announcements active on this build's store, ordered by document id. Empty when none are
     * published or the fetch failed — an announcement is never worth an error state.
     */
    suspend fun getAnnouncements(): ImmutableList<Announcement>
}
