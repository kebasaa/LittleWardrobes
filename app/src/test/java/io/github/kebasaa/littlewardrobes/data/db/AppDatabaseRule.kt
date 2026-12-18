package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Room
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.domain.hlc.FakeHlcStore
import io.github.kebasaa.littlewardrobes.domain.hlc.FakeWallClock
import io.github.kebasaa.littlewardrobes.domain.hlc.HlcClock
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment

/**
 * A phone with an empty in-memory database, for the tests of DAOs and repositories:
 * `@get:Rule val phone = AppDatabaseRule()` in a Robolectric test. Rows are added with [writer], as
 * in the app; each one is later than the one before.
 */
class AppDatabaseRule(deviceId: String = "phone") : ExternalResource() {
    val wall = FakeWallClock(1_000)
    private val clock = HlcClock({ deviceId }, wall, FakeHlcStore())

    lateinit var db: AppDatabase
        private set
    lateinit var tables: SyncedTables
        private set
    lateinit var writer: SyncedWriter
        private set

    override fun before() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java).build()
        tables = SyncedTables(db)
        writer = SyncedWriter(DatabaseSyncStore(db, clock), clock)
    }

    override fun after() {
        db.close()
    }
}
