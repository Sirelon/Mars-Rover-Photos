package com.sirelon.marsroverphotos.presentation.viewmodels

import com.sirelon.marsroverphotos.domain.announcements.Announcement
import com.sirelon.marsroverphotos.domain.repositories.AnnouncementsRepository
import com.sirelon.marsroverphotos.domain.settings.AppSettings
import com.sirelon.marsroverphotos.platform.FakePreferences
import com.sirelon.marsroverphotos.platform.RecordingTracker
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class FakeAnnouncementsRepository(private val items: List<Announcement>) : AnnouncementsRepository {
    override suspend fun getAnnouncements(): ImmutableList<Announcement> = items.toImmutableList()
}

@OptIn(ExperimentalCoroutinesApi::class)
class AnnouncementsViewModelTest {

    private val tracker = RecordingTracker()

    private fun announcement(id: String, link: String = "marsrover://dig") =
        Announcement(id = id, icon = "campaign", title = "Title $id", body = "", link = link)

    private fun settings(launches: Int = 2) = AppSettings(FakePreferences()).apply {
        repeat(launches) { recordLaunch(versionName = "5.6.0", nowMillis = 1_000L) }
    }

    private fun viewModel(items: List<Announcement>, settings: AppSettings = settings()) =
        AnnouncementsViewModel(FakeAnnouncementsRepository(items), settings, tracker)

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun nothingOnTheFirstLaunch() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm = viewModel(listOf(announcement("a")), settings(launches = 1))
        assertTrue(vm.isLoading.value)
        advanceUntilIdle()

        assertTrue(vm.announcements.value.isEmpty())
        assertFalse(vm.isLoading.value)
    }

    @Test
    fun showsEveryAnnouncementWithALinkThisBuildCanOpen() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm = viewModel(
            listOf(
                announcement("a"),
                announcement("b", link = "https://example.com/news"),
                announcement("c", link = "marsrover://a-screen-from-a-newer-build"),
            ),
        )
        advanceUntilIdle()

        assertEquals(listOf("a", "b"), vm.announcements.value.map { it.id })
        assertFalse(vm.isLoading.value)
    }

    @Test
    fun openedAndDismissedCardsStayGoneOnTheNextLaunch() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val settings = settings()
        val items = listOf(announcement("a"), announcement("b"), announcement("c"))
        val vm = viewModel(items, settings)
        advanceUntilIdle()

        vm.onOpened(items[0])
        vm.onDismissed(items[1])
        assertEquals(listOf("c"), vm.announcements.value.map { it.id })

        val nextLaunch = viewModel(items, settings)
        advanceUntilIdle()
        assertEquals(listOf("c"), nextLaunch.announcements.value.map { it.id })
        assertEquals(1, tracker.named("announcement_opened").size)
        assertEquals(1, tracker.named("announcement_dismissed").size)
    }
}
