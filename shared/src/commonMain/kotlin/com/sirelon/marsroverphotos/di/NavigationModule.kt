@file:OptIn(KoinExperimentalAPI::class)

package com.sirelon.marsroverphotos.di

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.metadata
import androidx.navigation3.ui.NavDisplay
import androidx.compose.ui.platform.LocalUriHandler
import com.sirelon.marsroverphotos.presentation.navigation.AppDestination
import com.sirelon.marsroverphotos.presentation.navigation.LocalAppNavigator
import com.sirelon.marsroverphotos.presentation.theme.AppMotion
import com.sirelon.marsroverphotos.presentation.navigation.dropUnlessResumed
import com.sirelon.marsroverphotos.presentation.screens.AboutScreen
import com.sirelon.marsroverphotos.presentation.screens.AdminPhotosScreen
import com.sirelon.marsroverphotos.presentation.screens.FavoriteScreen
import com.sirelon.marsroverphotos.presentation.screens.dig.DigScreen
import com.sirelon.marsroverphotos.presentation.screens.ImagesScreen
import com.sirelon.marsroverphotos.presentation.screens.PopularScreen
import com.sirelon.marsroverphotos.presentation.screens.RoverMissionInfoScreen
import com.sirelon.marsroverphotos.presentation.screens.RoversScreen
import com.sirelon.marsroverphotos.presentation.screens.UkraineScreen
import com.sirelon.marsroverphotos.presentation.screens.whatsnew.AllVersionsScreen
import com.sirelon.marsroverphotos.presentation.screens.support.SupportScreen
import com.sirelon.marsroverphotos.presentation.screens.whatsnew.WhatsNewStoryScreen
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.module
import org.koin.dsl.navigation3.navigation

internal object ImagesDestinationKey : NavMetadataKey<Boolean>

val navigationModule = module {
    navigation<AppDestination.Rovers> {
        val navigator = LocalAppNavigator.current
        val uriHandler = LocalUriHandler.current
        RoversScreen(
            onNavigateToPhotos = dropUnlessResumed { roverId ->
                navigator.navigate(AppDestination.Photos(roverId))
            },
            onMissionInfoClick = dropUnlessResumed { roverId ->
                navigator.navigate(AppDestination.Mission(roverId))
            },
            onOpenWhatsNewStory = dropUnlessResumed { version ->
                navigator.navigate(AppDestination.WhatsNewStory(version))
            },
            onOpenLink = dropUnlessResumed { link ->
                navigator.openLink(link, openWeb = uriHandler::openUri)
            },
        )
    }

    // AppDestination.Photos and its dialog destinations (PhotosDateJumpPicker, PhotosFilters)
    // are declared as raw NavEntry in AppNavigation: they need a camera-independent contentKey so
    // the shared PhotosViewModel survives camera-filter changes, and the dialogs name the Photos
    // entry as their ViewModelStore parent (see SharedViewModelStoreNavEntryDecorator).

    navigation<AppDestination.Images>(
        metadata = metadata { put(ImagesDestinationKey, true) } +
            // Open fade for Photos→viewer: matches the shared-element bounds duration so the photo
            // morph and the outgoing screen fade move together (see AppMotion).
            NavDisplay.transitionSpec { EnterTransition.None togetherWith fadeOut(tween(AppMotion.SharedContainerMs, easing = AppMotion.Emphasized)) },
    ) { destination ->
        val navigator = LocalAppNavigator.current
        ImagesScreen(
            photoIds = destination.photoIds,
            selectedId = destination.selectedId,
            source = destination.source,
            roverId = destination.roverId,
            camera = destination.camera,
            cameras = destination.cameras,
            onBack = dropUnlessResumed { navigator.goBack() }
        )
    }

    navigation<AppDestination.Dig> {
        val navigator = LocalAppNavigator.current
        DigScreen(
            onOpenPhoto = dropUnlessResumed { photoId ->
                navigator.navigate(AppDestination.Images(photoIds = listOf(photoId), selectedId = photoId))
            },
        )
    }

    navigation<AppDestination.Favorite> {
        val navigator = LocalAppNavigator.current
        FavoriteScreen(
            onNavigateToImages = dropUnlessResumed { image ->
                navigator.navigate(
                    AppDestination.Images(
                        selectedId = image.id,
                        source = AppDestination.ImagesSource.FAVORITES,
                    )
                )
            },
            onNavigateToRovers = { navigator.selectTopLevel(AppDestination.Rovers) }
        )
    }

    navigation<AppDestination.Popular> {
        val navigator = LocalAppNavigator.current
        PopularScreen(
            onNavigateToImages = dropUnlessResumed { image ->
                navigator.navigate(
                    AppDestination.Images(
                        selectedId = image.id,
                        source = AppDestination.ImagesSource.POPULAR,
                    )
                )
            }
        )
    }

    navigation<AppDestination.Mission> { destination ->
        val navigator = LocalAppNavigator.current
        RoverMissionInfoScreen(
            roverId = destination.roverId,
            onBack = dropUnlessResumed { navigator.goBack() },
            onCameraClick = dropUnlessResumed { cameraAbbrev ->
                navigator.navigate(
                    AppDestination.Photos(
                        roverId = destination.roverId,
                        camera = cameraAbbrev
                    )
                )
            },
            onBrowsePhotos = dropUnlessResumed {
                navigator.navigate(
                    AppDestination.Photos(
                        roverId = destination.roverId,
                        camera = null,
                    )
                )
            },
        )
    }

    navigation<AppDestination.About> {
        AboutScreen()
    }

    navigation<AppDestination.Ukraine> {
        val navigator = LocalAppNavigator.current
        UkraineScreen(onBack = dropUnlessResumed { navigator.goBack() })
    }

    navigation<AppDestination.AdminPhotos> {
        val navigator = LocalAppNavigator.current
        AdminPhotosScreen(onBack = dropUnlessResumed { navigator.goBack() })
    }

    navigation<AppDestination.AllVersions> {
        AllVersionsScreen()
    }

    navigation<AppDestination.Support> {
        SupportScreen()
    }

    navigation<AppDestination.WhatsNewStory> { destination ->
        WhatsNewStoryScreen(version = destination.version, startPage = destination.page)
    }
}
