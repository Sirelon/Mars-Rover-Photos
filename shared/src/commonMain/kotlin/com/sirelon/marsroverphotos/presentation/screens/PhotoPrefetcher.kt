package com.sirelon.marsroverphotos.presentation.screens

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Loads the photos just below the visible part of a grid before the user scrolls to them.
 *
 * The network client runs only a few requests per host at a time, so a prefetch nobody needs any
 * more holds back the photos on screen. This class keeps that queue short: a photo is requested
 * once while it stays near the viewport, its request is cancelled when it leaves, and at most
 * [maxParallel] run together, which leaves the other host slots to the photos on screen.
 *
 * Not thread-safe: call [update] from the dispatcher of [scope], which must be single-threaded.
 *
 * @param load downloads one photo; it must stop the download when its coroutine is cancelled.
 */
internal class PhotoPrefetcher(
    private val scope: CoroutineScope,
    maxParallel: Int = MAX_PARALLEL_PREFETCHES,
    private val load: suspend (url: String) -> Unit,
) {
    private class Prefetch(val job: Job) {
        var started = false
    }

    private val slots = Semaphore(maxParallel)

    /** Every photo asked for since it came near the viewport, finished ones included. */
    private val prefetches = mutableMapOf<String, Prefetch>()

    /** Moves the window: [visible] is on screen now, [upcoming] comes next, nearest first. */
    fun update(visible: Collection<String>, upcoming: Collection<String>) {
        val visibleUrls = visible.toSet()
        val upcomingUrls = upcoming.toSet()

        prefetches.entries.removeAll { (url, prefetch) ->
            // A running download of a photo that has come on screen is kept: the grid cell waits for
            // it. One still waiting for a slot is dropped, because the cell requests it right away.
            val keep = url in upcomingUrls || (url in visibleUrls && prefetch.started)
            if (!keep) prefetch.job.cancel()
            !keep
        }

        for (url in upcomingUrls) {
            if (url in visibleUrls || url in prefetches) continue
            prefetches[url] = start(url)
        }
    }

    private fun start(url: String): Prefetch {
        lateinit var prefetch: Prefetch
        val job = scope.launch(start = CoroutineStart.LAZY) {
            slots.withPermit {
                prefetch.started = true
                load(url)
            }
        }
        prefetch = Prefetch(job)
        job.start()
        return prefetch
    }
}

private const val MAX_PARALLEL_PREFETCHES = 2
