package com.sirelon.marsroverphotos.utils

import kotlin.test.Test
import kotlin.test.assertEquals

class ImageFileExtensionTest {

    @Test
    fun `the extension follows the signature of the bytes`() {
        assertEquals("gif", imageFileExtension("GIF87a....".encodeToByteArray()))
        assertEquals("gif", imageFileExtension("GIF89a....".encodeToByteArray()))
        assertEquals("png", imageFileExtension(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A)))
        assertEquals("jpg", imageFileExtension(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())))
    }

    @Test
    fun `bytes too short to tell are treated as a JPEG`() {
        assertEquals("jpg", imageFileExtension(byteArrayOf()))
        assertEquals("jpg", imageFileExtension("GIF".encodeToByteArray()))
    }
}
