package com.sirelon.marsroverphotos.presentation.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeepLinkParserTest {

    @Test
    fun customScheme_rover_parsesId() {
        assertEquals(DeepLink.Rover(5), parseDeepLink("marsrover://rover/5"))
    }

    @Test
    fun webLink_rover_parsesId() {
        assertEquals(DeepLink.Rover(3), parseDeepLink("https://marsroverphotos.app/rover/3"))
    }

    @Test
    fun hostCasing_isIgnored() {
        assertEquals(DeepLink.Rover(7), parseDeepLink("marsrover://ROVER/7"))
        assertEquals(DeepLink.Rover(7), parseDeepLink("https://MarsRoverPhotos.app/Rover/7"))
    }

    @Test
    fun trailingSlash_isTolerated() {
        assertEquals(DeepLink.Rover(6), parseDeepLink("marsrover://rover/6/"))
    }

    @Test
    fun queryAndFragment_areStripped() {
        assertEquals(DeepLink.Rover(5), parseDeepLink("marsrover://rover/5?utm_source=push"))
        assertEquals(DeepLink.Rover(8), parseDeepLink("https://marsroverphotos.app/rover/8#top"))
    }

    @Test
    fun whatsNew_withVersion_parsesVersion() {
        assertEquals(DeepLink.WhatsNew("4.2.0"), parseDeepLink("marsrover://whatsnew/4.2.0"))
    }

    @Test
    fun whatsNew_withoutVersion_parsesToNullVersion() {
        assertEquals(DeepLink.WhatsNew(null), parseDeepLink("marsrover://whatsnew"))
        assertEquals(DeepLink.WhatsNew(null), parseDeepLink("marsrover://whatsnew/"))
    }

    @Test
    fun nonNumericId_returnsNull() {
        assertNull(parseDeepLink("marsrover://rover/curiosity"))
        assertNull(parseDeepLink("https://marsroverphotos.app/rover/abc"))
    }

    @Test
    fun missingId_returnsNull() {
        assertNull(parseDeepLink("marsrover://rover"))
        assertNull(parseDeepLink("marsrover://rover/"))
        assertNull(parseDeepLink("https://marsroverphotos.app/rover"))
    }

    @Test
    fun mission_parsesRoverId() {
        assertEquals(DeepLink.Mission(5), parseDeepLink("marsrover://mission/5"))
        assertEquals(DeepLink.Mission(3), parseDeepLink("https://marsroverphotos.app/mission/3"))
        assertNull(parseDeepLink("marsrover://mission"))
        assertNull(parseDeepLink("marsrover://mission/curiosity"))
    }

    @Test
    fun screenLinks_parseWithoutId() {
        assertEquals(DeepLink.Dig, parseDeepLink("marsrover://dig"))
        assertEquals(DeepLink.Favorites, parseDeepLink("marsrover://favorites"))
        assertEquals(DeepLink.Popular, parseDeepLink("marsrover://popular/"))
        assertEquals(DeepLink.About, parseDeepLink("marsrover://About"))
        assertEquals(DeepLink.Support, parseDeepLink("marsrover://support?utm_source=push"))
        assertEquals(DeepLink.Ukraine, parseDeepLink("marsrover://ukraine"))
    }

    @Test
    fun openableLink_acceptsAppLinksAndHttpsOnly() {
        assertTrue(isOpenableLink("marsrover://dig"))
        assertTrue(isOpenableLink("https://example.com/blog/post"))
        assertFalse(isOpenableLink("http://example.com"))
        assertFalse(isOpenableLink("marsrover://screen-from-a-newer-build"))
        assertFalse(isOpenableLink(""))
    }

    @Test
    fun unknownKind_returnsNull() {
        // Single-photo links are not a supported form: nothing emits them and only cached photos
        // could have been shown.
        assertNull(parseDeepLink("marsrover://photo/12345"))
        assertNull(parseDeepLink("https://marsroverphotos.app/photo/99"))
    }

    @Test
    fun unrelatedHost_returnsNull() {
        assertNull(parseDeepLink("https://example.com/rover/5"))
    }

    @Test
    fun malformedInput_returnsNull() {
        assertNull(parseDeepLink(""))
        assertNull(parseDeepLink("not a uri"))
        assertNull(parseDeepLink("marsrover://"))
    }

    @Test
    fun idOutOfLongRange_returnsNull() {
        assertNull(parseDeepLink("marsrover://rover/99999999999999999999"))
    }
}
