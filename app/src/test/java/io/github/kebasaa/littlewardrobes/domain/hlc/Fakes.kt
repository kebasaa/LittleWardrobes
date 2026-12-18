package io.github.kebasaa.littlewardrobes.domain.hlc

/** A phone clock that the test sets. */
class FakeWallClock(var now: Long) : WallClock {
    override fun millis(): Long = now
}

/** Keeps the clock limit in memory. A second [HlcClock] on the same store is an app restart. */
class FakeHlcStore : HlcStore {
    var limit: Long? = null
    var writes = 0

    override fun readLimit(): Long? = limit

    override fun writeLimit(wallMillis: Long) {
        limit = wallMillis
        writes++
    }
}
