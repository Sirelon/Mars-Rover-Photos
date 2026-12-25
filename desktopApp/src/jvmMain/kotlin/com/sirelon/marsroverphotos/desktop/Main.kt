package com.sirelon.marsroverphotos.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sirelon.marsroverphotos.di.initKoinDesktop
import com.sirelon.marsroverphotos.presentation.App
import kotlinx.coroutines.delay

// Mars orange (matches Android/iOS splash)
private val SplashBackground = Color(0xFFD84315)

/**
 * True when a run task starts the app in quiet mode (`desktopApp/build.gradle.kts`), which is how an
 * agent starts it: the app has no Dock entry and its window cannot take focus.
 */
private val quiet = System.getProperty("apple.awt.UIElement") == "true"

/**
 * A desktop window is RESUMED only while it has focus, and navigation drops a click below RESUMED
 * (`dropUnlessResumed`). A quiet window never has focus, so the app gets this owner in its place.
 */
private object AlwaysResumed : LifecycleOwner {
    override val lifecycle: Lifecycle = LifecycleRegistry(this).apply { currentState = Lifecycle.State.RESUMED }
}

/**
 * Desktop (JVM) entry point for Mars Rover Photos.
 * Shows a brief branded splash screen before the main UI.
 */
fun main() {
    initKoinDesktop()
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "Mars Rover Photos",
            // A window that can take focus sometimes takes it the moment it opens.
            focusable = !quiet
        ) {
            var showSplash by remember { mutableStateOf(true) }

            Box(Modifier.fillMaxSize()) {
                CompositionLocalProvider(
                    LocalLifecycleOwner provides if (quiet) AlwaysResumed else LocalLifecycleOwner.current
                ) {
                    App(rateAppUrl = "https://play.google.com/store/apps/details?id=com.sirelon.marsroverphotos")
                }

                AnimatedVisibility(
                    visible = showSplash,
                    exit = fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(SplashBackground),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource("icon.png"),
                            contentDescription = "Mars Rover Photos",
                            modifier = Modifier.size(200.dp)
                        )
                    }
                }
            }

            LaunchedEffect(Unit) {
                delay(1500)
                showSplash = false
            }
        }
    }
}
