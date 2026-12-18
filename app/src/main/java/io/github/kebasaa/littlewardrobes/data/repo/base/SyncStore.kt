package io.github.kebasaa.littlewardrobes.data.repo.base

import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc

/**
 * What [SyncedWriter] needs from the database besides the tables it writes. WP-1.2 implements it
 * on `AppDatabase`, its `ChangeLog` table and the household row.
 */
interface SyncStore {
    /**
     * Runs [block] in one database transaction that is rolled back if [block] throws:
     * `database.withTransaction(block)` (androidx.room), which also allows nested calls.
     *
     * Transactions must run one after the other. [SyncedWriter] takes its timestamps inside them,
     * so changes become visible in the order of their timestamps and a sync that asks for
     * "everything after X" cannot miss one.
     */
    suspend fun <R> inTransaction(block: suspend () -> R): R

    /** Adds a row to `ChangeLog`. Called inside [inTransaction]. */
    suspend fun appendChange(change: RowChange)

    /** The ID of this phone's household, for new rows. Called inside [inTransaction]. */
    suspend fun householdId(): String
}

/** One `ChangeLog` entry: the row [rowId] of [table] changed at [hlc], made by [originDevice]. */
data class RowChange(
    val table: String,
    val rowId: String,
    val originDevice: String,
    val hlc: Hlc,
)
