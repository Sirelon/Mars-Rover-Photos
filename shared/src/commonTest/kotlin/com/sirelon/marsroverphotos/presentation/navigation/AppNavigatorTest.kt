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

    @Test
    fun `a tab link replaces the stack`() {
        val navigator = navigatorOf(AppDestination.Rovers, AppDestination.Photos(roverId = 5))

        navigator.open(DeepLink.Dig)

        assertEquals(listOf<NavKey>(AppDestination.Dig), navigator.backStack.toList())
    }

    @Test
    fun `a screen link is pushed on top`() {
        val navigator = navigatorOf(AppDestination.Favorite)

        navigator.open(DeepLink.Mission(roverId = 5))

        assertEquals(
            listOf<NavKey>(AppDestination.Favorite, AppDestination.Mission(roverId = 5)),
            navigator.backStack.toList(),
        )
    }

    @Test
    fun `openLink sends web pages out and ignores unknown links`() {
        val navigator = navigatorOf(AppDestination.Rovers)
        val opened = mutableListOf<String>()

        navigator.openLink("https://example.com/post", opened::add)
        navigator.openLink("marsrover://not-a-screen", opened::add)
        navigator.openLink("marsrover://support", opened::add)

        assertEquals(listOf("https://example.com/post"), opened)
        assertEquals(
            listOf<NavKey>(AppDestination.Rovers, AppDestination.Support),
            navigator.backStack.toList(),
        )
    }
}
