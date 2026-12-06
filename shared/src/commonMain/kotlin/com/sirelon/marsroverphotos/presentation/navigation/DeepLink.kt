package com.sirelon.marsroverphotos.presentation.navigation

/**
 * Deep link targets supported by the app. Every public form has a URI in [parseDeepLink]. The
 * destination each one opens is [toDestination]; the back stack it opens with from outside the app
 * is [backStack].
 */
sealed class DeepLink {
    /** A rover's photo feed. */
    data class Rover(val id: Long) : DeepLink()

    /** A rover's mission info. */
    data class Mission(val roverId: Long) : DeepLink()

    /**
     * Open one image by its id. Internal only — the home-screen widget hands it over as an intent
     * extra after saving that photo to Room; no public URI form parses to it.
     */
    data class Image(val id: String) : DeepLink()

    /**
     * Open the release notes: the story view for [version], or the full version list when
     * [version] is null or no active notes exist for it.
     */
    data class WhatsNew(val version: String? = null) : DeepLink()

    data object Dig : DeepLink()

    data object Favorites : DeepLink()

    data object Popular : DeepLink()

    data object About : DeepLink()

    data object Support : DeepLink()

    data object Ukraine : DeepLink()
}

/**
 * The screen a link lands on.
 *
 * A [DeepLink.WhatsNew] that names a version is routed on the URI alone, without waiting to see
 * whether the notes carry it: `WhatsNewStoryScreen` resolves the release once Firestore answers and
 * moves on to the version list when there is nothing to show. Waiting here instead would be worse
 * than redundant — the adaptive-layout switch on first render cancels it, so a cold launch from a
 * notification tap would navigate nowhere.
 */
fun DeepLink.toDestination(): AppDestination = when (this) {
    is DeepLink.Rover -> AppDestination.Photos(id)
    is DeepLink.Mission -> AppDestination.Mission(roverId)
    is DeepLink.Image -> AppDestination.Images(photoIds = listOf(id), selectedId = id)
    is DeepLink.WhatsNew -> version?.let { AppDestination.WhatsNewStory(it) } ?: AppDestination.AllVersions
    DeepLink.Dig -> AppDestination.Dig
    DeepLink.Favorites -> AppDestination.Favorite
    DeepLink.Popular -> AppDestination.Popular
    DeepLink.About -> AppDestination.About
    DeepLink.Support -> AppDestination.Support
    DeepLink.Ukraine -> AppDestination.Ukraine
}

/**
 * The whole back stack a link opens with when it comes from outside the app (a URL, a notification
 * tap, the widget), bottom first. The screens under the target are the way the app itself reaches
 * it, so Back goes where it would after getting there by hand. A tab is a stack of its own.
 */
fun DeepLink.backStack(): List<AppDestination> {
    val parents = when (this) {
        is DeepLink.Rover, is DeepLink.Mission, is DeepLink.Image, DeepLink.Ukraine ->
            listOf(AppDestination.Rovers)
        is DeepLink.WhatsNew ->
            if (version == null) listOf(AppDestination.About) else listOf(AppDestination.About, AppDestination.AllVersions)
        DeepLink.Support -> listOf(AppDestination.About)
        DeepLink.Dig, DeepLink.Favorites, DeepLink.Popular, DeepLink.About -> emptyList()
    }
    return parents + toDestination()
}
