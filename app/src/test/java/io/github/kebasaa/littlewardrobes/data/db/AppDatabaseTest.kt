package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Room
import app.cash.turbine.test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.time.Duration.Companion.seconds
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Room under Robolectric, with an in-memory database: the pattern for all DAO tests. */
@RunWith(RobolectricTestRunner::class)
class AppDatabaseTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: PlaceholderDao

    @Before
    fun openDatabase() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java).build()
        dao = db.placeholderDao()
    }

    @After
    fun closeDatabase() {
        db.close()
    }

    @Test
    fun insertedRowsAreReadBackInOrder() = runTest {
        val b = PlaceholderEntity(id = "b", name = "second")
        val a = PlaceholderEntity(id = "a", name = "first")
        dao.insert(b)
        dao.insert(a)

        assertEquals(listOf(a, b), dao.observeAll().first())
    }

    @Test
    fun observerSeesAnInsert() = runTest {
        val row = PlaceholderEntity(id = "a", name = "first")
        // Generous timeout: the first query also opens the database.
        dao.observeAll().test(timeout = 10.seconds) {
            assertEquals(emptyList<PlaceholderEntity>(), awaitItem())

            dao.insert(row)
            // Wait for the emission that follows the insert.
            var rows = awaitItem()
            while (rows.isEmpty()) rows = awaitItem()
            assertEquals(listOf(row), rows)

            cancelAndIgnoreRemainingEvents()
        }
    }
}
