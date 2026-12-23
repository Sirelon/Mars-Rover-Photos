package com.sirelon.marsroverphotos.di

import com.sirelon.marsroverphotos.presentation.viewmodels.DateJumpPickerViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.AboutViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.AdGateViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.AnnouncementsViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.ForceUpdateViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.NavigationTabsViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.FavoriteImagesViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.ImageViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.PhotosFiltersViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.PhotosViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.PopularPhotosViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.RemoveAdsCardViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.RoversViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.RoverMissionInfoViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.SupportViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.WhatsNewViewModel
import com.sirelon.marsroverphotos.presentation.viewmodels.DigViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * Koin module for ViewModel dependencies.
 * Provides ViewModels for Compose screens.
 */
val viewModelModule = module {
    // ViewModels - using Koin viewModelOf for automatic lifecycle management
    viewModelOf(::AboutViewModel)
    viewModelOf(::AnnouncementsViewModel)
    viewModelOf(::AdGateViewModel)
    viewModelOf(::NavigationTabsViewModel)
    viewModelOf(::DigViewModel)
    viewModelOf(::FavoriteImagesViewModel)
    viewModelOf(::DateJumpPickerViewModel)
    viewModelOf(::ForceUpdateViewModel)
    viewModelOf(::ImageViewModel)
    viewModelOf(::PhotosViewModel)
    viewModelOf(::PhotosFiltersViewModel)
    viewModelOf(::PopularPhotosViewModel)
    viewModelOf(::RemoveAdsCardViewModel)
    viewModelOf(::RoversViewModel)
    viewModelOf(::RoverMissionInfoViewModel)
    viewModelOf(::SupportViewModel)
    viewModelOf(::WhatsNewViewModel)
}
