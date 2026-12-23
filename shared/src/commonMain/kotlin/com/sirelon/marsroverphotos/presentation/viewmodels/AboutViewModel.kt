package com.sirelon.marsroverphotos.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.ImageLoader
import com.sirelon.marsroverphotos.domain.featureflags.FeatureFlag
import com.sirelon.marsroverphotos.domain.featureflags.FeatureFlags
import com.sirelon.marsroverphotos.domain.settings.AppSettings
import com.sirelon.marsroverphotos.domain.settings.Theme
import com.sirelon.marsroverphotos.platform.AdPrivacyOptions
import com.sirelon.marsroverphotos.platform.PushNotifications
import com.sirelon.marsroverphotos.platform.PushPermissionStatus
import com.sirelon.marsroverphotos.platform.Tracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AboutViewModel(
    private val appSettings: AppSettings,
    private val tracker: Tracker,
    private val pushNotifications: PushNotifications,
    featureFlags: FeatureFlags,
    private val adPrivacyOptions: AdPrivacyOptions,
) : ViewModel() {

    val themeFlow = appSettings.themeFlow
    /** Remote kill switch for the "Support the developer" row; off until Remote Config says otherwise. */
    val supportEnabled: StateFlow<Boolean> = featureFlags.isEnabled(FeatureFlag.SUPPORT_TIERS)
    /** Whether the "Privacy settings" row shows: only where the consent SDK requires an entry point. */
    val privacyOptionsRequired: StateFlow<Boolean> = adPrivacyOptions.required
    val showFactsFlow = appSettings.showFactsFlow
    val notificationsEnabledFlow = appSettings.notificationsEnabledFlow

    private val _pushStatus = MutableStateFlow(PushPermissionStatus.NotDetermined)

    /**
     * OS authorization, kept here rather than in [PushNotifications] because it can change while
     * the app is backgrounded — the user can revoke it in system settings at any time, and only a
     * re-query on screen entry notices.
     */
    val pushStatus: StateFlow<PushPermissionStatus> = _pushStatus.asStateFlow()

    init {
        refreshPushStatus()
    }

    fun setTheme(theme: Theme) {
        appSettings.theme = theme
        // Theme travels as a parameter on one fixed event name rather than baking it into the
        // name (former change_theme_<THEME>), which would spread one setting across as many GA4
        // events as there are themes.
        tracker.trackEvent("theme_changed", mapOf("theme" to theme.name.lowercase()))
    }

    fun toggleFacts(enabled: Boolean) {
        appSettings.showFacts = enabled
        // Same fix as setTheme: former toggle_facts_<true|false> becomes one event with a param.
        tracker.trackEvent("facts_toggled", mapOf("enabled" to enabled.toString()))
    }

    fun refreshPushStatus() {
        viewModelScope.launch {
            val status = pushNotifications.permissionStatus()
            _pushStatus.value = status
            when {
                // The permission dialog outlives this Activity, so its result can be lost to a
                // rotation or a process kill after the user already granted. The pending marker is
                // what separates that from a deliberate opt-out — finish the opt-in here instead
                // of making the user toggle again.
                status == PushPermissionStatus.Granted && appSettings.notificationOptInPending -> {
                    appSettings.notificationOptInPending = false
                    appSettings.notificationsEnabled = true
                    pushNotifications.setSubscribed(true)
                }
                // Permission can be revoked from system settings without the app being told. Drop
                // the stale opt-in so the launch-time re-subscribe stops renewing a subscription
                // the OS will never display.
                status == PushPermissionStatus.Denied -> {
                    appSettings.notificationOptInPending = false
                    if (appSettings.notificationsEnabled) {
                        appSettings.notificationsEnabled = false
                        pushNotifications.setSubscribed(false)
                    }
                }
            }
        }
    }

    fun toggleNotifications(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                if (_pushStatus.value == PushPermissionStatus.NotDetermined) {
                    tracker.trackEvent("push_permission_prompted")
                }
                // Recorded before the dialog goes up: if the result never comes back,
                // refreshPushStatus() uses this to finish the opt-in on the next screen entry.
                appSettings.notificationOptInPending = true
                val status = pushNotifications.requestPermission()
                appSettings.notificationOptInPending = false
                _pushStatus.value = status
                val granted = status == PushPermissionStatus.Granted
                // Only mirror a grant into settings: leaving the flag false on refusal keeps the
                // switch and the OS in agreement instead of showing an opt-in that can't deliver.
                appSettings.notificationsEnabled = granted
                if (granted) pushNotifications.setSubscribed(true)
                tracker.trackEvent(if (granted) "push_permission_granted" else "push_permission_denied")
            } else {
                appSettings.notificationOptInPending = false
                appSettings.notificationsEnabled = false
                pushNotifications.setSubscribed(false)
                tracker.trackEvent("push_disabled")
            }
        }
    }

    /**
     * Empties [imageLoader]'s disk and memory caches. The disk clear is blocking file I/O, so it
     * runs off the main thread (`Dispatchers.Default`: `Dispatchers.IO` is not public in common code).
     */
    fun clearImageCache(imageLoader: ImageLoader) {
        viewModelScope.launch(Dispatchers.Default) {
            imageLoader.diskCache?.clear()
            imageLoader.memoryCache?.clear()
        }
    }

    fun openPrivacyOptions() {
        tracker.trackEvent("privacy_options_opened")
        adPrivacyOptions.open()
    }

    fun openNotificationSettings() {
        pushNotifications.openSystemSettings()
    }
}
