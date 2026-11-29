package com.sirelon.marsroverphotos.presentation.viewmodels

import com.sirelon.marsroverphotos.platform.AppStore
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The gate locks people out of the app, so the cases worth pinning down are the ones where it
 * must stay open: no store, no requirement, an up-to-date build, and a store with nothing to give.
 */
class ForceUpdateGateTest {

    private suspend fun required(
        store: AppStore? = AppStore.APP_STORE,
        installed: String = "5.6.0",
        requiredVersion: String? = "5.7.0",
        offered: Boolean? = null,
    ) = isUpdateRequired(store, installed, requiredVersion) { offered }

    @Test
    fun olderBuildOnTheAppStoreIsBlocked() = runTest {
        assertTrue(required())
    }

    @Test
    fun versionsCompareNumerically() = runTest {
        assertTrue(required(installed = "5.9.0", requiredVersion = "5.10.0"))
        assertFalse(required(installed = "5.10.0", requiredVersion = "5.9.0"))
    }

    @Test
    fun buildAtOrAboveTheRequirementIsNotBlocked() = runTest {
        assertFalse(required(installed = "5.7.0"))
        assertFalse(required(installed = "5.8.1"))
    }

    @Test
    fun noRequirementNeverBlocks() = runTest {
        assertFalse(required(requiredVersion = null))
    }

    @Test
    fun aBuildWithNoStoreNeverBlocks() = runTest {
        assertFalse(required(store = null))
    }

    @Test
    fun anUnknownInstalledVersionNeverBlocks() = runTest {
        assertFalse(required(installed = "unknown"))
    }

    @Test
    fun playBlocksOnlyWhenItOffersTheUpdate() = runTest {
        assertTrue(required(store = AppStore.GOOGLE_PLAY, offered = true))
        assertFalse(required(store = AppStore.GOOGLE_PLAY, offered = false))
    }

    @Test
    fun theStoreIsOnlyAskedWhenTheBuildIsTooOld() = runTest {
        var asked = 0
        isUpdateRequired(AppStore.GOOGLE_PLAY, installedVersion = "5.7.0", requiredVersion = "5.7.0") {
            asked++
            true
        }
        assertEquals(0, asked)
    }
}
