package com.sirelon.marsroverphotos.utils

import kotlin.random.Random

/**
 * Random generator utilities for KMP.
 * Created on 12/21/17 12:12 for genetator-android.
 * Migrated to KMP using kotlin.random.Random
 */
object RandomGenerator {
    /**
     * Generate a random UUID string.
     * @return UUID in format: xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx
     */
    fun randomUUID(): String {
        val hexChars = "0123456789abcdef"
        val uuid = CharArray(36)

        for (i in uuid.indices) {
            when (i) {
                8, 13, 18, 23 -> uuid[i] = '-'
                14 -> uuid[i] = '4' // UUID version 4
                19 -> uuid[i] = hexChars[Random.nextInt(0, 4) + 8] // 8, 9, a, or b
                else -> uuid[i] = hexChars[Random.nextInt(0, 16)]
            }
        }

        return uuid.concatToString()
    }
}
