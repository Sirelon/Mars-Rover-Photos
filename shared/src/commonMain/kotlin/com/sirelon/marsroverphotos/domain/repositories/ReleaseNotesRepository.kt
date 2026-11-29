package com.sirelon.marsroverphotos.domain.repositories

import com.sirelon.marsroverphotos.domain.releasenotes.Release
import kotlinx.collections.immutable.ImmutableList

/**
 * Repository interface for the version history shown in What's New.
 */
interface ReleaseNotesRepository {
    /**
     * All published releases, newest first. Empty when the notes could not be fetched — callers
     * render an empty state rather than handling an error.
     */
    suspend fun getReleases(): ImmutableList<Release>

    /**
     * The lowest version a build from this store may run: the highest active release marked
     * `forceUpdate`. Null when no active release forces an update, or the notes could not be
     * fetched — a failed fetch must never lock anyone out.
     */
    suspend fun getRequiredVersion(): String?
}
