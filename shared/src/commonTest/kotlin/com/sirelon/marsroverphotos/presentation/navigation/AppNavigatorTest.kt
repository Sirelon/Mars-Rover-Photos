package com.sirelon.marsroverphotos.presentation.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import kotlin.test.Test
import kotlin.test.assertEquals

class AppNavigatorTest {

    private val missingStory = AppDestination.WhatsNewStory(version = "99.0.0")

    private fun navigatorOf(vararg entries: NavKey) = AppNavigator(NavBackStack(*entries))

    @Test
    fun `redirectTop swaps the top entry for the destination`() {
        val navigator = navigatorOf(AppDestination.Rovers, missingStory)

        navigator.redirectTop(AppDestination.AllVersions)

        assertEquals(
            listOf<NavKey>(AppDestination.Rovers, AppDestination.AllVersions),
            navigator.backStack.toList(),
        )
    }

    @Test
    fun `redirectTop returns to the destination when it is under the top entry`() {
        val navigator = navigatorOf(AppDestination.About, AppDestination.AllVersions, missingStory)

        navigator.redirectTop(AppDestination.AllVersions)

        assertEquals(
            listOf<NavKey>(AppDestination.About, AppDestination.AllVersions),
            navigator.backStack.toList(),
        )
    }

    @Test
    fun `redirectTop never leaves two equal entries in the stack`() {
        val navigator = navigatorOf(
            AppDestination.About,
            AppDestination.AllVersions,
            AppDestination.WhatsNewStory(version = "5.5.0"),
            missingStory,
        )

        navigator.redirectTop(AppDestination.AllVersions)

        assertEquals(
            listOf<NavKey>(AppDestination.About, AppDestination.AllVersions),
            navigator.backStack.toList(),
        )
    }
}
