package io.github.kebasaa.littlewardrobes.domain.hlc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HlcClockTest {
    private val wall = FakeWallClock(1_000_000)
    private val store = FakeHlcStore()
    private var deviceId = "a"

    private fun newClock() = HlcClock({ deviceId }, wall, store)

    @Test
    fun followsThePhonesClock() {
        val clock = newClock()
        assertEquals(Hlc(1_000_000, 0, "a"), clock.next())
        wall.now += 5
        assertEquals(Hlc(1_000_005, 0, "a"), clock.next())
    }

    @Test
    fun countsWithinAMillisecondAndWhenThePhonesClockGoesBack() {
        val clock = newClock()
        clock.next()
        assertEquals(Hlc(1_000_000, 1, "a"), clock.next())
        wall.now = 5
        assertEquals(Hlc(1_000_000, 2, "a"), clock.next())
    }

    @Test
    fun staysInOrderWhenTheCounterIsFull() {
        val clock = newClock()
        clock.observe(Hlc(1_000_000, Hlc.MAX_COUNTER, "b"))
        assertEquals(Hlc(1_000_001, 0, "a"), clock.next())
    }

    @Test
    fun isLaterThanWhatItHasSeen() {
        val clock = newClock()
        val seen = Hlc(2_000_000, 7, "b")
        clock.observe(seen)
        assertEquals(Hlc(2_000_000, 8, "a"), clock.next())

        // Something older changes nothing.
        clock.observe(Hlc(5, 0, "b"))
        assertEquals(Hlc(2_000_000, 9, "a"), clock.next())
    }

    @Test
    fun isLaterAfterARestartEvenIfThePhonesClockWentBack() {
        var last = newClock().next()
        for (now in listOf(1_000_000L, 1_000_001L, 5L, 2_000_000L, 1_999_999L)) {
            wall.now = now
            val clock = newClock()
            repeat(3) {
                val next = clock.next()
                assertTrue("$next after $last", next > last)
                last = next
            }
        }
    }

    @Test
    fun isLaterThanWhatItHasSeenBeforeARestart() {
        val seen = Hlc(2_000_000, 7, "b")
        newClock().observe(seen)
        assertTrue(newClock().next() > seen)
    }

    @Test
    fun aRestartPutsItAheadOfThePhonesClockByAtMostTheReserve() {
        newClock().next()
        val next = newClock().next()
        assertTrue(next.wallMillis <= wall.now + HlcClock.RESERVE_MILLIS + 1)
    }

    @Test
    fun manyChangesAtOnceWriteToDiskOnce() {
        val clock = newClock()
        repeat(1_000) { clock.next() }
        assertEquals(1, store.writes)
    }

    @Test
    fun usesANewDeviceIdAtOnce() {
        val clock = newClock()
        clock.next()
        deviceId = "b"
        assertEquals("b", clock.next().deviceId)
    }
}
