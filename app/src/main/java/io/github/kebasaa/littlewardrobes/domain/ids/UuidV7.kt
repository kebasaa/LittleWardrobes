package io.github.kebasaa.littlewardrobes.domain.ids

import java.security.SecureRandom
import java.util.Random
import java.util.UUID

private val secureRandom = SecureRandom()

/**
 * A new random row ID: UUID version 7 (RFC 9562), which starts with the time, so that new rows
 * sort after older ones. Rows that are unique by their content use [FixedIds] instead.
 */
fun uuidV7(
    nowMillis: Long = System.currentTimeMillis(),
    random: Random = secureRandom,
): String {
    val randomA = random.nextLong() and 0x0FFFL // 12 bits
    val randomB = random.nextLong() and 0x3FFF_FFFF_FFFF_FFFFL // 62 bits
    val mostSignificant = (nowMillis shl 16) or 0x7000L or randomA // 48 bits of time, version 7
    val leastSignificant = Long.MIN_VALUE or randomB // variant, binary 10
    return UUID(mostSignificant, leastSignificant).toString()
}
