package com.sirelon.marsroverphotos.domain.announcements

/**
 * A card the owner publishes to the top of the Rovers list from Firestore: a short message and
 * the place it leads to.
 *
 * [icon] is a Material Symbols ligature name, resolved by the UI like a release note's icon.
 * [link] is raw text — a deep link (`marsrover://dig`) or an `https` page; the UI decides whether
 * this build can open it.
 */
data class Announcement(
    val id: String,
    val icon: String,
    val title: String,
    val body: String,
    val link: String,
)
