package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Children and expected babies, always in separate lists (work_plan.md B11). */
@Dao
interface ChildDao : SyncedDao<ChildEntity> {
    @Query("SELECT * FROM Child WHERE id = :id")
    override suspend fun findById(id: String): ChildEntity?

    /** A child or an expected baby, also an archived one. */
    @Query("SELECT * FROM Child WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<ChildEntity?>

    /** The children for the selection, the switcher and everything else that lists children. */
    @Query(
        """
        SELECT * FROM Child
        WHERE birthDate IS NOT NULL AND archivedAt IS NULL AND deletedAt IS NULL
        ORDER BY sortOrder, createdAt
        """,
    )
    fun observeChildren(): Flow<List<ChildEntity>>

    @Query(
        """
        SELECT * FROM Child
        WHERE birthDate IS NOT NULL AND archivedAt IS NOT NULL AND deletedAt IS NULL
        ORDER BY sortOrder, createdAt
        """,
    )
    fun observeArchivedChildren(): Flow<List<ChildEntity>>

    /** The expected babies of all ongoing pregnancies, e.g. to receive a copy of clothes. */
    @Query(
        """
        SELECT baby.* FROM Child AS baby
        JOIN Pregnancy AS pregnancy ON pregnancy.id = baby.pregnancyId
        WHERE baby.birthDate IS NULL AND baby.archivedAt IS NULL AND baby.deletedAt IS NULL
            AND pregnancy.status = 'ONGOING' AND pregnancy.deletedAt IS NULL
        ORDER BY pregnancy.sortOrder, pregnancy.createdAt, baby.babyIndex
        """,
    )
    fun observeExpectedBabies(): Flow<List<ChildEntity>>

    /** The expected babies of one pregnancy, whatever its status. */
    @Query(
        """
        SELECT * FROM Child
        WHERE pregnancyId = :pregnancyId AND birthDate IS NULL
            AND archivedAt IS NULL AND deletedAt IS NULL
        ORDER BY babyIndex
        """,
    )
    fun observeExpectedBabiesOf(pregnancyId: String): Flow<List<ChildEntity>>

    /** All babies of a pregnancy: expected, born, and archived as no longer counted. */
    @Query("SELECT * FROM Child WHERE pregnancyId = :pregnancyId AND deletedAt IS NULL ORDER BY babyIndex")
    fun observeByPregnancy(pregnancyId: String): Flow<List<ChildEntity>>

    /** Those that another phone deleted for good, see [SyncConflictDao.observeErasures]. */
    @Query(
        """
        SELECT * FROM Child
        WHERE deletedAt IS NULL
            AND id IN (SELECT rowId FROM SyncConflict WHERE tableName = 'Child' AND field = 'erased')
        ORDER BY sortOrder, createdAt
        """,
    )
    fun observeErasedElsewhere(): Flow<List<ChildEntity>>
}
