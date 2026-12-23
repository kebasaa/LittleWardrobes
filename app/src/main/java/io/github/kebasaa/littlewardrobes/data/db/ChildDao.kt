package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Where the profile of a child comes from: its ID, and the pregnancy it began or was linked with. */
data class ChildOrigin(val id: String, val pregnancyId: String? = null, val babyIndex: Int? = null)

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

    /**
     * The IDs of all profiles: those of [observeChildren] and of the ongoing pregnancies. Read together, so that a
     * birth, or undoing it, is never seen half done.
     */
    @Query(
        """
        SELECT id FROM Child
        WHERE birthDate IS NOT NULL AND archivedAt IS NULL AND deletedAt IS NULL
        UNION ALL
        SELECT id FROM Pregnancy WHERE status = 'ONGOING' AND deletedAt IS NULL
        """,
    )
    fun observeProfileIds(): Flow<List<String>>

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

    /**
     * The babies of all pregnancies that were never born, also of closed ones, for their numbers: unnamed twins of
     * a closed pregnancy are "Baby 1" and "Baby 2" when their clothes are copied or moved.
     */
    @Query(
        """
        SELECT baby.* FROM Child AS baby
        JOIN Pregnancy AS pregnancy ON pregnancy.id = baby.pregnancyId
        WHERE baby.birthDate IS NULL AND baby.archivedAt IS NULL AND baby.deletedAt IS NULL
            AND pregnancy.deletedAt IS NULL
        ORDER BY pregnancy.sortOrder, pregnancy.createdAt, baby.babyIndex
        """,
    )
    fun observeUnbornBabies(): Flow<List<ChildEntity>>

    /**
     * The babies of pregnancies completed by a birth that are not born and not counted. Not the profile that a linked
     * child has taken the place of (`PregnancyRepository.link`).
     */
    @Query(
        """
        SELECT baby.* FROM Child AS baby
        JOIN Pregnancy AS pregnancy ON pregnancy.id = baby.pregnancyId
        WHERE baby.birthDate IS NULL AND baby.archivedAt IS NOT NULL AND baby.deletedAt IS NULL
            AND pregnancy.status = 'BORN' AND pregnancy.deletedAt IS NULL
            AND NOT EXISTS (
                SELECT 1 FROM Child AS born
                WHERE born.pregnancyId = baby.pregnancyId AND born.babyIndex = baby.babyIndex
                    AND born.birthDate IS NOT NULL AND born.deletedAt IS NULL
            )
        ORDER BY pregnancy.sortOrder, pregnancy.createdAt, baby.babyIndex
        """,
    )
    fun observeSetAsideAfterBirth(): Flow<List<ChildEntity>>

    /**
     * Every child and expected baby there is or was, also archived and removed ones: the order in which they were
     * added gives each its colour ([ChildOrigin]).
     */
    @Query("SELECT id, pregnancyId, babyIndex FROM Child")
    fun observeOrigins(): Flow<List<ChildOrigin>>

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
