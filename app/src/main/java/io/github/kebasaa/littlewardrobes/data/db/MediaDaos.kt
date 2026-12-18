package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Query
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaAssetDao : SyncedDao<MediaAssetEntity> {
    @Query("SELECT * FROM MediaAsset WHERE id = :id")
    override suspend fun findById(id: String): MediaAssetEntity?

    @Query("SELECT * FROM MediaAsset WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<MediaAssetEntity?>

    @Query("SELECT * FROM MediaAsset WHERE deletedAt IS NULL ORDER BY createdAt")
    suspend fun findAll(): List<MediaAssetEntity>

    /**
     * The assets the cleanup may remove (work_plan.md B4): since [before], nothing was linked to
     * them, and no child has them as the chosen photo. With `Hlc(wallMillis, 0, "cleanup")` of 30
     * days ago, a link removed later than that still protects its asset.
     */
    @Query(
        """
        SELECT * FROM MediaAsset AS asset
        WHERE asset.deletedAt IS NULL AND asset.updatedAt < :before
            AND NOT EXISTS (
                SELECT 1 FROM MediaLink AS link
                WHERE link.assetId = asset.id AND (link.deletedAt IS NULL OR link.deletedAt >= :before)
            )
            AND NOT EXISTS (
                SELECT 1 FROM Child AS child
                WHERE child.photoAssetId = asset.id AND child.deletedAt IS NULL
            )
        """,
    )
    suspend fun findUnused(before: Hlc): List<MediaAssetEntity>
}

/** An asset as it is attached to a record. */
data class LinkedMedia(
    @Embedded val asset: MediaAssetEntity,
    val linkId: String,
    val ownerTable: String,
    val ownerId: String,
    val role: MediaRole,
    val caption: String?,
    val sortOrder: Int,
)

/** [media] with the date of its record. */
data class DatedMedia(
    @Embedded val media: LinkedMedia,
    val date: LocalDate,
)

@Dao
interface MediaLinkDao : SyncedDao<MediaLinkEntity> {
    @Query("SELECT * FROM MediaLink WHERE id = :id")
    override suspend fun findById(id: String): MediaLinkEntity?

    @Query("SELECT * FROM MediaLink WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<MediaLinkEntity?>

    /** The media of a record, in order: pictures, videos and reports. [ownerTable]: [Tables]. */
    @Query(
        """
        SELECT asset.*, link.id AS linkId, link.ownerTable AS ownerTable, link.ownerId AS ownerId,
            link.role AS role, link.caption AS caption, link.sortOrder AS sortOrder
        FROM MediaLink AS link
        JOIN MediaAsset AS asset ON asset.id = link.assetId
        WHERE link.ownerTable = :ownerTable AND link.ownerId = :ownerId
            AND link.deletedAt IS NULL AND asset.deletedAt IS NULL
        ORDER BY link.sortOrder, link.createdAt
        """,
    )
    fun observeByOwner(ownerTable: String, ownerId: String): Flow<List<LinkedMedia>>

    /**
     * The media of all measurements of a child (GRO-03). Those of one measurement are in the order of
     * [observeByOwner].
     */
    @Query(
        """
        SELECT asset.*, link.id AS linkId, link.ownerTable AS ownerTable, link.ownerId AS ownerId,
            link.role AS role, link.caption AS caption, link.sortOrder AS sortOrder
        FROM Measurement AS measurement
        JOIN MediaLink AS link ON link.ownerTable = 'Measurement' AND link.ownerId = measurement.id
        JOIN MediaAsset AS asset ON asset.id = link.assetId
        WHERE measurement.childId = :childId AND measurement.deletedAt IS NULL
            AND link.deletedAt IS NULL AND asset.deletedAt IS NULL
        ORDER BY link.sortOrder, link.createdAt
        """,
    )
    fun observeByMeasurements(childId: String): Flow<List<LinkedMedia>>

    /** The media of all entries of a pregnancy, oldest first (PREG-04). */
    @Query(
        """
        SELECT asset.*, link.id AS linkId, link.ownerTable AS ownerTable, link.ownerId AS ownerId,
            link.role AS role, link.caption AS caption, link.sortOrder AS sortOrder, entry.date AS date
        FROM PregnancyEntry AS entry
        JOIN MediaLink AS link ON link.ownerTable = 'PregnancyEntry' AND link.ownerId = entry.id
        JOIN MediaAsset AS asset ON asset.id = link.assetId
        WHERE entry.pregnancyId = :pregnancyId AND entry.deletedAt IS NULL
            AND link.deletedAt IS NULL AND asset.deletedAt IS NULL
        ORDER BY entry.date, entry.createdAt, link.sortOrder, link.createdAt
        """,
    )
    fun observeByPregnancy(pregnancyId: String): Flow<List<DatedMedia>>

    /** The media of a child's CHILD_PHOTO events, oldest first (TL-06). */
    @Query(
        """
        SELECT asset.*, link.id AS linkId, link.ownerTable AS ownerTable, link.ownerId AS ownerId,
            link.role AS role, link.caption AS caption, link.sortOrder AS sortOrder, event.date AS date
        FROM TimelineEvent AS event
        JOIN MediaLink AS link ON link.ownerTable = 'TimelineEvent' AND link.ownerId = event.id
        JOIN MediaAsset AS asset ON asset.id = link.assetId
        WHERE event.childId = :childId AND event.type = 'CHILD_PHOTO' AND event.deletedAt IS NULL
            AND link.deletedAt IS NULL AND asset.deletedAt IS NULL
        ORDER BY event.date, event.createdAt, link.sortOrder, link.createdAt
        """,
    )
    fun observeChildPhotos(childId: String): Flow<List<DatedMedia>>
}

/**
 * The profile pictures (CHD-08, work_plan.md B4): looked up, never stored. Only images count, no
 * videos and no reports.
 */
@Dao
interface PictureDao {
    /**
     * The picture of a child or an expected baby: the photo the parents chose, else the newest one
     * by the date of its record, then by when it was added. Null: show the symbol.
     */
    @Query(
        """
        SELECT asset.* FROM (
            SELECT child.photoAssetId AS assetId, 1 AS chosen, NULL AS date, NULL AS addedAt
            FROM Child AS child
            WHERE child.id = :childId
            UNION ALL
            SELECT link.assetId, 0, entry.date, link.createdAt
            FROM (
                SELECT 'TimelineEvent' AS ownerTable, e.id AS ownerId, e.date AS date
                FROM TimelineEvent AS e
                WHERE e.childId = :childId AND e.deletedAt IS NULL
                UNION ALL
                SELECT 'Measurement', m.id, m.date
                FROM Measurement AS m
                WHERE m.childId = :childId AND m.deletedAt IS NULL
                UNION ALL
                SELECT 'MilestoneRecord', r.id,
                    COALESCE(r.date, date(c.birthDate, '+' || r.approxAgeMonths || ' months'))
                FROM MilestoneRecord AS r
                JOIN Child AS c ON c.id = r.childId
                WHERE r.childId = :childId AND r.deletedAt IS NULL
                UNION ALL
                SELECT 'PregnancyEntry', p.id, p.date
                FROM Child AS b
                JOIN Pregnancy AS g ON g.id = b.pregnancyId
                JOIN PregnancyEntry AS p ON p.pregnancyId = g.id
                WHERE b.id = :childId AND g.deletedAt IS NULL AND p.deletedAt IS NULL
            ) AS entry
            JOIN MediaLink AS link ON link.ownerTable = entry.ownerTable AND link.ownerId = entry.ownerId
            WHERE link.role = 'PICTURE' AND link.deletedAt IS NULL
        ) AS picture
        JOIN MediaAsset AS asset ON asset.id = picture.assetId
        WHERE asset.deletedAt IS NULL AND asset.mimeType LIKE 'image/%'
        ORDER BY picture.chosen DESC, picture.date DESC, picture.addedAt DESC
        LIMIT 1
        """,
    )
    fun observeByChild(childId: String): Flow<MediaAssetEntity?>

    /** The newest picture of a pregnancy, the same for all its babies (PREG-14). */
    @Query(
        """
        SELECT asset.* FROM PregnancyEntry AS entry
        JOIN MediaLink AS link ON link.ownerTable = 'PregnancyEntry' AND link.ownerId = entry.id
        JOIN MediaAsset AS asset ON asset.id = link.assetId
        WHERE entry.pregnancyId = :pregnancyId AND entry.deletedAt IS NULL
            AND link.role = 'PICTURE' AND link.deletedAt IS NULL
            AND asset.deletedAt IS NULL AND asset.mimeType LIKE 'image/%'
        ORDER BY entry.date DESC, link.createdAt DESC
        LIMIT 1
        """,
    )
    fun observeByPregnancy(pregnancyId: String): Flow<MediaAssetEntity?>
}
