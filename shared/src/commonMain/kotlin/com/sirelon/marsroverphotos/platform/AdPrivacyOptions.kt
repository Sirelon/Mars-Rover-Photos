package com.sirelon.marsroverphotos.platform

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * The way back into the ad-consent form after the first answer: the "Privacy settings" row in About.
 *
 * The consent SDK (UMP) lives in the platform shells, so this only carries messages between them
 * and the row. The shell reports through [setRequired] whether UMP demands an entry point for this
 * user (it does where the consent rules apply, such as the EEA and the UK) and presents the form for
 * every [requests] item. `MainActivity` does so on Android and, through `Main.ios.kt`, the app
 * shell on iOS. Desktop never reports, so the row stays hidden there.
 */
class AdPrivacyOptions {
    private val _required = MutableStateFlow(false)

    /** `true` while UMP requires the app to offer the privacy options form. */
    val required: StateFlow<Boolean> = _required.asStateFlow()

    // Conflated: a tap that lands while the shell is not collecting is kept, and two are one.
    private val _requests = Channel<Unit>(Channel.CONFLATED)

    /** One item per tap on the row. A single shell collects it. */
    val requests: Flow<Unit> = _requests.receiveAsFlow()

    fun setRequired(required: Boolean) {
        _required.value = required
    }

    fun open() {
        _requests.trySend(Unit)
    }
}
