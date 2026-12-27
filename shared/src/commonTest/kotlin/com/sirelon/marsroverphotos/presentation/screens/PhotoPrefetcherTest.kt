package com.sirelon.marsroverphotos.presentation.screens

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PhotoPrefetcherTest {

    /** Downloads that finish only when told to, so a test controls what is still in flight. */
    private class FakeDownloads {
        val requested = mutableListOf<String>()
        val cancelled = mutableListOf<String>()
        private val running = mutableMapOf<String, CompletableDeferred<Unit>>()

        suspend fun load(url: String) {
            requested += url
            val done = CompletableDeferred<Unit>().also { running[url] = it }
            try {
                done.await()
            } finally {
                if (!done.isCompleted) cancelled += url
                running -= url
            }
        }

        fun finish(url: String) {
            running.getValue(url).complete(Unit)
        }

        fun inFlight(): Set<String> = running.keys.toSet()
    }

    private val downloads = FakeDownloads()

    private fun TestScope.prefetcher(maxParallel: Int = 2) =
        PhotoPrefetcher(backgroundScope, maxParallel, downloads::load)

    private fun photos(range: IntRange) = range.map { "photo$it" }

    @Test
    fun `scrolling requests each photo once`() = runTest {
        val prefetcher = prefetcher(maxParallel = 10)

        for (top in 0..5) {
            prefetcher.update(visible = photos(top..top + 3), upcoming = photos(top + 4..top + 13))
            runCurrent()
        }

        assertEquals(downloads.requested.distinct(), downloads.requested)
    }

    @Test
    fun `a finished photo is not requested again while it stays near`() = runTest {
        val prefetcher = prefetcher()
        prefetcher.update(visible = photos(0..3), upcoming = photos(4..5))
        runCurrent()
        downloads.finish("photo4")
        runCurrent()

        prefetcher.update(visible = photos(1..3), upcoming = photos(4..6))
        runCurrent()

        assertEquals(1, downloads.requested.count { it == "photo4" })
    }

    @Test
    fun `photos that left the window are cancelled`() = runTest {
        val prefetcher = prefetcher()
        prefetcher.update(visible = photos(0..3), upcoming = photos(4..13))
        runCurrent()

        prefetcher.update(visible = photos(50..53), upcoming = photos(54..63))
        runCurrent()

        assertEquals(listOf("photo4", "photo5"), downloads.cancelled)
        assertEquals(setOf("photo54", "photo55"), downloads.inFlight())
    }

    @Test
    fun `a running download survives when its photo comes on screen`() = runTest {
        val prefetcher = prefetcher()
        prefetcher.update(visible = photos(0..3), upcoming = photos(4..13))
        runCurrent()

        prefetcher.update(visible = photos(2..5), upcoming = photos(6..15))
        runCurrent()

        assertTrue(downloads.cancelled.isEmpty())
        assertEquals(setOf("photo4", "photo5"), downloads.inFlight())
    }

    @Test
    fun `a waiting prefetch is dropped when its photo comes on screen`() = runTest {
        val prefetcher = prefetcher()
        prefetcher.update(visible = photos(0..3), upcoming = photos(4..13))
        runCurrent()

        prefetcher.update(visible = photos(4..7), upcoming = photos(8..17))
        downloads.finish("photo4")
        downloads.finish("photo5")
        runCurrent()

        assertEquals(setOf("photo8", "photo9"), downloads.inFlight())
        assertTrue("photo6" !in downloads.requested)
    }

    @Test
    fun `no more than the allowed number run together and the nearest go first`() = runTest {
        val prefetcher = prefetcher(maxParallel = 2)
        prefetcher.update(visible = photos(0..3), upcoming = photos(4..13))
        runCurrent()
        assertEquals(setOf("photo4", "photo5"), downloads.inFlight())

        downloads.finish("photo4")
        runCurrent()

        assertEquals(setOf("photo5", "photo6"), downloads.inFlight())
    }

    @Test
    fun `a photo that comes back after it was cancelled is requested again`() = runTest {
        val prefetcher = prefetcher()
        prefetcher.update(visible = photos(0..3), upcoming = photos(4..5))
        runCurrent()
        prefetcher.update(visible = photos(50..53), upcoming = emptyList())
        runCurrent()

        prefetcher.update(visible = photos(0..3), upcoming = photos(4..5))
        runCurrent()

        assertEquals(setOf("photo4", "photo5"), downloads.inFlight())
    }
}
