package com.sirelon.marsroverphotos.domain.releasenotes

import kotlinx.collections.immutable.ImmutableList
import kotlinx.datetime.LocalDate

data class Release(
    val version: String,
    val date: LocalDate,
    val changes: ImmutableList<Change>,
) {
    /**
     * One user-facing entry in a release.
     *
     * [icon] is a Material Symbols ligature name (`"rocket_launch"`, `"bug_report"`) as published on
     * fonts.google.com/icons, kept as a plain [String] so `domain/` stays free of Compose-facing
     * types. The UI resolves it with `materialSymbolOrDefault`, which falls back to a default symbol
     * for a name this build does not know — notes are authored remotely, so an icon name can arrive
     * that this version of the app has never heard of.
     *
     * [link] is a deep link (`marsrover://dig`) or an `https` page the story offers to open for this
     * change. Kept as raw text: the UI decides whether this build can open it.
     */
    data class Change(
        val id: String,
        val icon: String,
        val title: String,
        val summary: String,
        val detail: String? = null,
        val imageUrl: String? = null,
        val link: String? = null,
    )
}

/**
 * Numeric `major.minor.patch` comparison, so 5.10.0 sorts above 5.9.0. Versions in this repo are
 * always that shape (docs/RELEASE.md › Versioning); a missing or non-numeric segment counts as 0.
 */
fun compareVersions(a: String, b: String): Int {
    val partsA = a.split(".")
    val partsB = b.split(".")
    for (i in 0 until maxOf(partsA.size, partsB.size)) {
        val cmp = (partsA.getOrNull(i)?.toIntOrNull() ?: 0).compareTo(partsB.getOrNull(i)?.toIntOrNull() ?: 0)
        if (cmp != 0) return cmp
    }
    return 0
}
