package com.sirelon.marsroverphotos.utils

private val GifSignature = "GIF8".encodeToByteArray()
private val PngSignature = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)

/**
 * The file extension that matches what [bytes] really hold. The Photos library reads the type of a
 * saved file from its name, and not every NASA source serves JPEG: the Pathfinder archive is GIF.
 */
fun imageFileExtension(bytes: ByteArray): String = when {
    bytes.startsWith(GifSignature) -> "gif"
    bytes.startsWith(PngSignature) -> "png"
    else -> "jpg"
}

private fun ByteArray.startsWith(signature: ByteArray): Boolean =
    size >= signature.size && signature.indices.all { this[it] == signature[it] }
