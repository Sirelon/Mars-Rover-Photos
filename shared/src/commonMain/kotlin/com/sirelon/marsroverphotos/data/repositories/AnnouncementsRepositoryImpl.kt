package com.sirelon.marsroverphotos.data.repositories

import com.sirelon.marsroverphotos.data.network.models.AnnouncementDto
import com.sirelon.marsroverphotos.data.network.models.isActiveOn
import com.sirelon.marsroverphotos.data.network.models.toDomain
import com.sirelon.marsroverphotos.domain.announcements.Announcement
import com.sirelon.marsroverphotos.domain.repositories.AnnouncementsRepository
import com.sirelon.marsroverphotos.platform.AppStore
import com.sirelon.marsroverphotos.utils.Logger
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.firestore.firestore
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Reads the `announcements` Firestore collection: fetched whole and filtered in Kotlin, like
 * release notes, and cached for the process behind a [Mutex] so every Rovers entry shares one query.
 */
class AnnouncementsRepositoryImpl(private val store: AppStore?) : AnnouncementsRepository {

    private companion object {
        const val TAG = "AnnouncementsRepository"
        const val COLLECTION = "announcements"
    }

    private val mutex = Mutex()
    private var cached: ImmutableList<Announcement>? = null

    override suspend fun getAnnouncements(): ImmutableList<Announcement> = mutex.withLock {
        cached ?: fetch()?.also { cached = it } ?: persistentListOf()
    }

    /** Null when the fetch failed, so the next caller retries; an empty collection is cached. */
    private suspend fun fetch(): ImmutableList<Announcement>? = try {
        Firebase.firestore.collection(COLLECTION).get().documents
            .mapNotNull { document ->
                runCatching { document.data<AnnouncementDto>() }
                    .onFailure { Logger.w(TAG) { "Skipping malformed announcement ${document.id}" } }
                    .getOrNull()
                    ?.takeIf { it.isActiveOn(store) }
                    ?.toDomain(document.id)
            }
            .sortedBy { it.id }
            .toImmutableList()
            .also { Logger.d(TAG) { "Loaded ${it.size} announcements" } }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Logger.e(TAG, e) { "Failed to load announcements" }
        null
    }
}
