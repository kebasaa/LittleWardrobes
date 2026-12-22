package io.github.kebasaa.littlewardrobes.domain.hlc

/** The phone's clock; tests pass a fake one. */
fun interface WallClock {
    fun millis(): Long

    companion object {
        val System: WallClock = WallClock { java.lang.System.currentTimeMillis() }
    }
}

/**
 * Keeps one number across restarts for [HlcClock]: a wall time that no issued timestamp exceeds.
 * It belongs to this installation and must not be copied to another phone.
 */
interface HlcStore {
    /** The stored limit, or null on a fresh install. */
    fun readLimit(): Long?

    /** Stores [wallMillis]; it must be on disk when this returns. */
    fun writeLimit(wallMillis: Long)
}

/**
 * Makes the [Hlc] timestamps of this device. Each one is later than all earlier ones and than
 * everything passed to [observe], also if the phone's clock is set back or the app restarts.
 *
 * Instead of writing the last value to disk for every timestamp, the clock stores a limit slightly
 * ahead ([RESERVE_MILLIS]) and starts after that limit next time. Copying a whole wardrobe thus
 * costs one write, and a crash can never lead to a timestamp being issued twice.
 *
 * Thread-safe. There must be only one per installation (AppContainer.localDevice). The first use
 * reads from disk.
 *
 * @param deviceId asked for every timestamp, so a new device identity (WP-9.1) applies at once.
 */
class HlcClock(
    private val deviceId: () -> String,
    private val wallClock: WallClock,
    private val store: HlcStore,
) {
    private var started = false
    private var limit = NO_LIMIT
    private var wallMillis = 0L
    private var counter = 0

    /** The ID of this device, as in its timestamps. */
    val device: String get() = deviceId()

    /** The timestamp for a change made now on this device. */
    @Synchronized
    fun next(): Hlc {
        start()
        val now = wallClock.millis()
        if (now > wallMillis) {
            wallMillis = now
            counter = 0
        } else if (counter < Hlc.MAX_COUNTER) {
            counter++
        } else {
            wallMillis++
            counter = 0
        }
        reserve()
        return Hlc(wallMillis, counter, deviceId())
    }

    /**
     * Makes every later timestamp of this device later than [seen]. To be called for timestamps
     * from other devices (merge, import). `SyncedWriter` does it for the rows it changes.
     */
    @Synchronized
    fun observe(seen: Hlc) {
        start()
        if (seen.wallMillis > wallMillis || (seen.wallMillis == wallMillis && seen.counter > counter)) {
            wallMillis = seen.wallMillis
            counter = seen.counter
            reserve()
        }
    }

    private fun start() {
        if (started) return
        val stored = store.readLimit()
        if (stored != null) {
            // The last timestamp before the restart was at most this one.
            limit = stored
            wallMillis = stored
            counter = Hlc.MAX_COUNTER
        }
        started = true
    }

    private fun reserve() {
        if (wallMillis <= limit) return
        val newLimit = wallMillis + RESERVE_MILLIS
        store.writeLimit(newLimit)
        limit = newLimit
    }

    companion object {
        /** After a restart, timestamps are at most this far ahead of the phone's clock. */
        const val RESERVE_MILLIS: Long = 1_000L

        private const val NO_LIMIT = -1L
    }
}
