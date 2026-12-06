package com.sirelon.marsroverphotos.presentation.viewmodels

import androidx.lifecycle.ViewModel
import com.sirelon.marsroverphotos.domain.settings.AppSettings
import kotlinx.coroutines.flow.StateFlow

/**
 * The appearance setting the filters sheet shows and changes. The camera choice is not here: the
 * sheet opens with the feed's cameras from its nav key and sends its choice back as a result.
 */
class PhotosFiltersViewModel(private val appSettings: AppSettings) : ViewModel() {

    val showCameraName: StateFlow<Boolean> = appSettings.showCameraNameFlow

    fun setShowCameraName(show: Boolean) {
        appSettings.showCameraName = show
    }
}
