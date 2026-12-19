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

    /** Whether a record or a profile photo uses the asset. Removed ones count too: that can be undone. */
    @Query(
        """
        SELECT EXISTS (SELECT 1 FROM MediaLink WHERE assetId = :id)
            OR EXISTS (SELECT 1 FROM Child WHERE photoAssetId = :id)
        """,
    )
    suspend fun isUsed(id: String): Boolean

    /**
     * The assets that were removed although something still shows them: another phone's cleanup did not know
     * about it. To be restored after a merge.
     */
    @Query(
        """
        SELECT * FROM MediaAsset AS asset
        WHERE asset.deletedAt IS NOT NULL AND (
            EXISTS (SELECT 1 FROM MediaLink AS link WHERE link.assetId = asset.id AND link.deletedAt IS NULL)
            OR EXISTS (SELECT 1 FROM Child AS child WHERE child.photoAssetId = asset.id AND child.deletedAt IS NULL)
        )
        """,
    )
    suspend fun findRemovedInUse(): List<MediaAssetEntity>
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

    /** The links of records that show the same asset more than once in the same role, oldest first. */
    @Query(
        """
        SELECT * FROM MediaLink AS link
        WHERE link.deletedAt IS NULL AND EXISTS (
            SELECT 1 FROM MediaLink AS other
            WHERE other.ownerTable = link.ownerTable AND other.ownerId = link.ownerId
                AND other.deletedAt IS NULL AND other.assetId = link.assetId AND other.role = link.role
                AND other.id != link.id
        )
        ORDER BY link.createdAt, link.id
        """,
    )
    suspend fun findDuplicates(): List<MediaLinkEntity>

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

/** The photo the parents chose for the child or expected baby [childId]. */
data class ChosenPhoto(
    val childId: String,
    @Embedded val asset: MediaAssetEntity,
)

/**
 * The profile pictures (CHD-08, work_plan.md B4): only photos the parents chose. No picture appears by
 * itself; without a chosen one, the baby icon is shown.
 */
@Dao
interface PictureDao {
    /** The photo of a child or an expected baby. */
    @Query(
        """
        SELECT asset.* FROM Child AS child
        JOIN MediaAsset AS asset ON asset.id = child.photoAssetId
        WHERE child.id = :childId AND asset.deletedAt IS NULL AND asset.mimeType LIKE 'image/%'
        """,
    )
    fun observeByChild(childId: String): Flow<MediaAssetEntity?>

    /** The photos of the babies of a pregnancy, each baby with its own (PREG-14). */
    @Query(
        """
        SELECT child.id AS childId, asset.* FROM Child AS child
        JOIN MediaAsset AS asset ON asset.id = child.photoAssetId
        WHERE child.pregnancyId = :pregnancyId AND child.deletedAt IS NULL
            AND asset.deletedAt IS NULL AND asset.mimeType LIKE 'image/%'
        """,
    )
    fun observeByPregnancy(pregnancyId: String): Flow<List<ChosenPhoto>>
}
