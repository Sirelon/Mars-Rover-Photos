package com.sirelon.marsroverphotos.presentation.navigation

/**
 * Deep link targets supported by the app.
 */
sealed class DeepLink {
    data class Rover(val id: Long) : DeepLink()

    /**
     * Open one image by its id. Internal only — the home-screen widget hands it over as an intent
     * extra after saving that photo to Room; no public URI form parses to it.
     */
    data class Image(val id: String) : DeepLink()

    /**
     * Open the release notes: the story view for [version], or the full version list when
     * [version] is null or this build ships no notes for it.
     */
    data class WhatsNew(val version: String? = null) : DeepLink()
}
