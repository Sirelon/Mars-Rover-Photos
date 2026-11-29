package com.sirelon.marsroverphotos.data.network.models

import com.sirelon.marsroverphotos.domain.releasenotes.Release
import com.sirelon.marsroverphotos.domain.releasenotes.compareVersions
import com.sirelon.marsroverphotos.platform.AppStore
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/**
 * A `release-notes/<version>` Firestore document.
 *
 * Every field carries a default on purpose: GitLive's decoder throws for the whole document when a
 * non-defaulted field is absent, and these documents are hand-authored server-side, so a missing
 * `active` or an empty `changes` must degrade rather than fail.
 *
 * `active: false` covers two cases the app treats identically — a malformed/retracted document, and
 * notes pushed ahead of store approval (nothing to update to yet). See `store-release/SKILL.md`.
 * [activeAndroid] and [activeIos] say the same per store, so one store's approval does not wait for
 * the other's; see [isActiveOn].
 */
@Serializable
data class ReleaseDto(
    val version: String = "",
    val date: String = "",
    val active: Boolean = true,
    val activeAndroid: Boolean? = null,
    val activeIos: Boolean? = null,
    /**
     * Builds older than this version must update before they can be used. Only read while the
     * release is active on the build's store, so nobody is forced toward a version their store
     * does not serve yet. See docs/RELEASE.md › Forcing an update.
     */
    val forceUpdate: Boolean = false,
    val changes: List<ReleaseChangeDto> = emptyList(),
)

/**
 * Whether this release is visible to a build from [store]: that store's own flag, or [ReleaseDto.active]
 * when the document has none. `active` alone (true only once both stores serve the version) is what
 * builds without per-store flags read, and what desktop reads.
 */
fun ReleaseDto.isActiveOn(store: AppStore?): Boolean = isActiveOn(store, active, activeAndroid, activeIos)

/**
 * The per-store activation rule shared by every remotely published document (release notes,
 * announcements): the store's own flag when the document has one, otherwise [active].
 */
fun isActiveOn(store: AppStore?, active: Boolean, activeAndroid: Boolean?, activeIos: Boolean?): Boolean =
    when (store) {
        AppStore.GOOGLE_PLAY -> activeAndroid ?: active
        AppStore.APP_STORE -> activeIos ?: active
        null -> active
    }

/**
 * The version every build must reach: the highest of these releases marked `forceUpdate`, or null
 * when none is. Callers pass only the releases active on the build's store.
 */
fun List<ReleaseDto>.requiredVersion(): String? =
    filter { it.forceUpdate && it.version.isNotBlank() }
        .map { it.version }
        .maxWithOrNull { a, b -> compareVersions(a, b) }

@Serializable
data class ReleaseChangeDto(
    val id: String = "",
    /**
     * Material Symbols ligature name, resolved by the UI. Deliberately a [String] and not an enum:
     * GitLive's decoder throws on an enum value it does not know, which would turn a note naming a
     * newer icon into a crash instead of a fallback icon.
     */
    val icon: String = "",
    val title: String = "",
    val summary: String = "",
    val detail: String? = null,
    val imageUrl: String? = null,
    /** A deep link or `https` page the story's "Open" button leads to. */
    val link: String? = null,
)

/**
 * Maps a document to its domain model, or null when it cannot produce something renderable —
 * an unparseable date, no version, or no usable changes. Returning null keeps one malformed
 * document from taking out the rest of the list.
 */
fun ReleaseDto.toDomain(): Release? {
    if (version.isBlank()) return null
    val parsedDate = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
    val mapped = changes.mapNotNull { it.toDomain() }
    if (mapped.isEmpty()) return null
    return Release(
        version = version,
        date = parsedDate,
        changes = mapped.toImmutableList(),
    )
}

/** A change with no title has nothing to render, so it is dropped rather than shown blank. */
fun ReleaseChangeDto.toDomain(): Release.Change? {
    if (title.isBlank()) return null
    return Release.Change(
        id = id.ifBlank { title },
        icon = icon,
        title = title,
        summary = summary,
        detail = detail?.takeIf { it.isNotBlank() },
        imageUrl = imageUrl?.takeIf { it.isNotBlank() },
        link = link?.takeIf { it.isNotBlank() },
    )
}
