package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

@Dao
interface PregnancyDao : SyncedDao<PregnancyEntity> {
    @Query("SELECT * FROM Pregnancy WHERE id = :id")
    override suspend fun findById(id: String): PregnancyEntity?

    @Query("SELECT * FROM Pregnancy WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<PregnancyEntity?>

    /** The pregnancy that a child is linked to, if it is not removed (for the corrected age, GRO-07). */
    @Query(
        """
        SELECT Pregnancy.* FROM Pregnancy JOIN Child ON Child.pregnancyId = Pregnancy.id
        WHERE Child.id = :childId AND Pregnancy.deletedAt IS NULL
        """,
    )
    fun observeOfChild(childId: String): Flow<PregnancyEntity?>

    @Query("SELECT * FROM Pregnancy WHERE status = :status AND deletedAt IS NULL ORDER BY sortOrder, createdAt")
    fun observeByStatus(status: PregnancyStatus): Flow<List<PregnancyEntity>>

    @Query("SELECT * FROM Pregnancy WHERE deletedAt IS NULL ORDER BY sortOrder, createdAt")
    fun observeAll(): Flow<List<PregnancyEntity>>

    /** All live ones, for the merge. */
    @Query("SELECT id FROM Pregnancy WHERE deletedAt IS NULL")
    suspend fun findIds(): List<String>

    /** Those that another phone deleted for good, see [SyncConflictDao.observeErasures]. */
    @Query(
        """
        SELECT * FROM Pregnancy
        WHERE deletedAt IS NULL
            AND id IN (SELECT rowId FROM SyncConflict WHERE tableName = 'Pregnancy' AND field = 'erased')
        ORDER BY sortOrder, createdAt
        """,
    )
    fun observeErasedElsewhere(): Flow<List<PregnancyEntity>>
}

@Dao
interface PregnancyEntryDao : SyncedDao<PregnancyEntryEntity> {
    @Query("SELECT * FROM PregnancyEntry WHERE id = :id")
    override suspend fun findById(id: String): PregnancyEntryEntity?

    @Query("SELECT * FROM PregnancyEntry WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<PregnancyEntryEntity?>

    /** Oldest first. With the values of the babies: [observeWithBabyValues]. */
    @Query(
        """
        SELECT * FROM PregnancyEntry
        WHERE pregnancyId = :pregnancyId AND deletedAt IS NULL
        ORDER BY date, createdAt
        """,
    )
    fun observeByPregnancy(pregnancyId: String): Flow<List<PregnancyEntryEntity>>

    /** The values of all babies in all entries of a pregnancy. */
    @Query(
        """
        SELECT baby.* FROM PregnancyBabyValues AS baby
        JOIN PregnancyEntry AS entry ON entry.id = baby.entryId
        WHERE entry.pregnancyId = :pregnancyId AND entry.deletedAt IS NULL AND baby.deletedAt IS NULL
        ORDER BY entry.date, entry.createdAt, baby.babyIndex
        """,
    )
    fun observeBabyValues(pregnancyId: String): Flow<List<PregnancyBabyValuesEntity>>
}

@Dao
interface PregnancyBabyValuesDao : SyncedDao<PregnancyBabyValuesEntity> {
    @Query("SELECT * FROM PregnancyBabyValues WHERE id = :id")
    override suspend fun findById(id: String): PregnancyBabyValuesEntity?

    /** The values of one baby; its ID is `FixedIds.pregnancyBabyValues(entryId, babyIndex)`. */
    @Query("SELECT * FROM PregnancyBabyValues WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<PregnancyBabyValuesEntity?>

    /** The values of all babies in one entry. */
    @Query("SELECT * FROM PregnancyBabyValues WHERE entryId = :entryId AND deletedAt IS NULL ORDER BY babyIndex")
    fun observeByEntry(entryId: String): Flow<List<PregnancyBabyValuesEntity>>
}

/** An entry with the values of each baby that has any, by `babyIndex`. */
data class PregnancyEntryWithBabyValues(
    val entry: PregnancyEntryEntity,
    val babyValues: List<PregnancyBabyValuesEntity>,
)

/** The entries of a pregnancy, oldest first. */
fun PregnancyEntryDao.observeWithBabyValues(pregnancyId: String): Flow<List<PregnancyEntryWithBabyValues>> =
    combine(observeByPregnancy(pregnancyId), observeBabyValues(pregnancyId)) { entries, values ->
        val valuesByEntry = values.groupBy { it.entryId }
        entries.map { PregnancyEntryWithBabyValues(it, valuesByEntry[it.id].orEmpty()) }
    }
