package com.pifu.ledger.util

import java.security.SecureRandom
import java.util.UUID

/**
 * Generates RFC 9562 time-ordered UUIDv7 strings for local-first primary keys.
 */
object UuidV7 {
    private val random = SecureRandom()

    fun generate(timestampMs: Long = System.currentTimeMillis()): String {
        val value = ByteArray(16)
        random.nextBytes(value)

        // 48-bit big-endian Unix epoch milliseconds
        value[0] = ((timestampMs shr 40) and 0xFF).toByte()
        value[1] = ((timestampMs shr 32) and 0xFF).toByte()
        value[2] = ((timestampMs shr 24) and 0xFF).toByte()
        value[3] = ((timestampMs shr 16) and 0xFF).toByte()
        value[4] = ((timestampMs shr 8) and 0xFF).toByte()
        value[5] = (timestampMs and 0xFF).toByte()

        // Version 7
        value[6] = ((value[6].toInt() and 0x0F) or 0x70).toByte()
        // Variant RFC 4122 (10xxxxxx)
        value[8] = ((value[8].toInt() and 0x3F) or 0x80).toByte()

        var msb = 0L
        var lsb = 0L
        for (i in 0..7) {
            msb = (msb shl 8) or (value[i].toLong() and 0xFF)
        }
        for (i in 8..15) {
            lsb = (lsb shl 8) or (value[i].toLong() and 0xFF)
        }
        return UUID(msb, lsb).toString()
    }
}
