package com.sirelon.marsroverphotos.data.network.models

import com.sirelon.marsroverphotos.domain.announcements.Announcement
import com.sirelon.marsroverphotos.platform.AppStore
import kotlinx.serialization.Serializable

/**
 * An `announcements/<id>` Firestore document. Every field has a default for the same reason as
 * [ReleaseDto]: GitLive's decoder throws for the whole document when a non-defaulted field is
 * missing, and these documents are written by hand in the console.
 *
 * A new document starts inactive, so a half-written card never reaches anyone. The per-store flags
 * follow the release-notes rule ([isActiveOn]).
 */
@Serializable
data class AnnouncementDto(
    val title: String = "",
    val body: String = "",
    val icon: String = "",
    val link: String = "",
    val active: Boolean = false,
    val activeAndroid: Boolean? = null,
    val activeIos: Boolean? = null,
)

fun AnnouncementDto.isActiveOn(store: AppStore?): Boolean = isActiveOn(store, active, activeAndroid, activeIos)

/** Null when the card would have nothing to say or nowhere to go. */
fun AnnouncementDto.toDomain(id: String): Announcement? {
    if (title.isBlank() || link.isBlank()) return null
    return Announcement(id = id, icon = icon, title = title, body = body, link = link.trim())
}
