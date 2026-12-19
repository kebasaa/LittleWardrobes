package io.github.kebasaa.littlewardrobes.data.merge

import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import io.github.kebasaa.littlewardrobes.domain.merge.FieldConflict
import io.github.kebasaa.littlewardrobes.domain.merge.RowVersion
import kotlinx.serialization.Serializable

// What phones send each other and what MergeRepository takes (work_plan.md B8).

/** A row of the synced [table] (one of [Tables]). */
@Serializable
data class RowKey(val table: String, val id: String) {
    /** Whether it can be a profile: something that the parents delete for good. */
    internal val isProfile: Boolean get() = table == Tables.CHILD || table == Tables.PREGNANCY
}

/** A row as it is in a file. */
data class TableRow(val table: String, val row: RowVersion) {
    val key: RowKey get() = RowKey(table, row.id)
}

/**
 * A row as another phone has it now.
 *
 * @property profiles the children and pregnancies it belongs to ([RowOwners]). A phone that deleted one of them
 *   does not take the row.
 */
@Serializable
data class SentRow(val table: String, val row: RowVersion, val profiles: Set<RowKey>) {
    internal val key: RowKey get() = RowKey(table, row.id)
}

/** A row that was deleted for good. [hlc] says which deletion it was, also when it is passed on. */
@Serializable
data class ErasedRow(val table: String, val id: String, val hlc: Hlc)

/**
 * A part of the changes of a phone, from [ChangeSource.read].
 *
 * @property lastSeq where to go on reading, once this part has been applied.
 * @property isLast whether these were all: then `MergeRepository.finish` is due.
 */
@Serializable
data class ChangeBatch(
    val rows: List<SentRow>,
    val erased: List<ErasedRow>,
    val lastSeq: Long,
    val isLast: Boolean,
)

/** A question for the user about a value of the row [key]. */
data class RowConflict(val key: RowKey, val conflict: FieldConflict)

/**
 * What a merge has done, or would do.
 *
 * @property added rows that are new here. Rows that were removed already are not counted.
 * @property changed rows that look different now, or are removed or back.
 * @property conflicts the new ones in `SyncConflict`.
 * @property deletedHere the children and pregnancies among the rows that were deleted for good on this phone.
 *   In a sync they are refused. In an import it depends on `bringBackDeleted`.
 */
data class MergeReport(
    val added: List<RowKey>,
    val changed: List<RowKey>,
    val conflicts: List<RowConflict>,
    val deletedHere: List<RowKey>,
)
