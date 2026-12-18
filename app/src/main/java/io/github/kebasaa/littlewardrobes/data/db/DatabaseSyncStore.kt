package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.withTransaction
import io.github.kebasaa.littlewardrobes.data.repo.base.RowChange
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncStore
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.domain.hlc.HlcClock
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7

/** The app's database behind `SyncedWriter` (AppContainer.writer). */
class DatabaseSyncStore(
    private val db: AppDatabase,
    private val clock: HlcClock,
) : SyncStore {
    override suspend fun <R> inTransaction(block: suspend () -> R): R = db.withTransaction(block)

    override suspend fun appendChange(change: RowChange) {
        db.changeLogDao().insert(
            ChangeLogEntity(
                tableName = change.table,
                rowId = change.rowId,
                originDevice = change.originDevice,
                hlc = change.hlc,
            ),
        )
    }

    /**
     * On a new phone this makes the household row, the only one the app adds by itself (B3). It
     * therefore exists before any other row, in the same transaction.
     */
    override suspend fun householdId(): String = inTransaction {
        val current = db.householdDao().findCurrent()
        current?.id ?: createHousehold().id
    }

    private suspend fun createHousehold(): HouseholdEntity {
        val household = HouseholdEntity(id = uuidV7())
        return SyncedWriter(this, clock).add(SyncedTables(db).households, household, householdId = household.id)
    }
}
