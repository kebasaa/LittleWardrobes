package io.github.kebasaa.littlewardrobes.data.repo.base

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.withTransaction
import io.github.kebasaa.littlewardrobes.data.db.SyncConverters
import io.github.kebasaa.littlewardrobes.data.db.SyncMeta
import io.github.kebasaa.littlewardrobes.data.db.SyncedDao
import io.github.kebasaa.littlewardrobes.data.db.SyncedRow
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import kotlinx.serialization.Serializable

// A small database with one synced table, independent of the app's schema.

@Serializable
@Entity(tableName = "TestLine")
data class TestLine(
    @PrimaryKey override val id: String,
    val haveCount: Int = 0,
    val wantCount: Int = 0,
    val note: String? = null,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<TestLine> {
    override fun withSync(sync: SyncMeta): TestLine = copy(sync = sync)
}

@Dao
interface TestLineDao : SyncedDao<TestLine> {
    @Query("SELECT * FROM TestLine WHERE id = :id")
    override suspend fun findById(id: String): TestLine?

    @Query("SELECT * FROM TestLine ORDER BY id")
    suspend fun all(): List<TestLine>

    @Query("SELECT * FROM TestLine WHERE deletedAt IS NULL ORDER BY id")
    suspend fun live(): List<TestLine>
}

@Entity(tableName = "TestChange")
data class TestChange(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    val tableName: String,
    val rowId: String,
    val originDevice: String,
    val hlc: Hlc,
)

@Dao
interface TestChangeDao {
    @Insert
    suspend fun insert(change: TestChange)

    @Query("SELECT * FROM TestChange ORDER BY seq")
    suspend fun all(): List<TestChange>

    @Query("SELECT * FROM TestChange WHERE hlc > :hlc ORDER BY hlc")
    suspend fun after(hlc: Hlc): List<TestChange>
}

@Database(entities = [TestLine::class, TestChange::class], version = 1, exportSchema = false)
@TypeConverters(SyncConverters::class)
abstract class TestDatabase : RoomDatabase() {
    abstract fun lines(): TestLineDao
    abstract fun changes(): TestChangeDao
}

class TestSyncStore(private val db: TestDatabase) : SyncStore {
    /** Set to make the change log fail. */
    var failure: Exception? = null

    override suspend fun <R> inTransaction(block: suspend () -> R): R = db.withTransaction(block)

    override suspend fun appendChange(change: RowChange) {
        failure?.let { throw it }
        db.changes().insert(
            TestChange(
                tableName = change.table,
                rowId = change.rowId,
                originDevice = change.originDevice,
                hlc = change.hlc,
            ),
        )
    }

    override suspend fun householdId(): String = "household"
}
