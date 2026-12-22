package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Query
import androidx.room.Upsert
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Dao
interface MilestoneDefinitionDao : SyncedDao<MilestoneDefinitionEntity> {
    @Query("SELECT * FROM MilestoneDefinition WHERE id = :id")
    override suspend fun findById(id: String): MilestoneDefinitionEntity?

    @Query("SELECT * FROM MilestoneDefinition WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<MilestoneDefinitionEntity?>

    /** The custom milestones, also the archived ones. */
    @Query("SELECT * FROM MilestoneDefinition WHERE deletedAt IS NULL ORDER BY createdAt")
    fun observeAll(): Flow<List<MilestoneDefinitionEntity>>
}

@Dao
interface MilestoneRecordDao : SyncedDao<MilestoneRecordEntity> {
    @Query("SELECT * FROM MilestoneRecord WHERE id = :id")
    override suspend fun findById(id: String): MilestoneRecordEntity?

    @Query("SELECT * FROM MilestoneRecord WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<MilestoneRecordEntity?>

    /** In the order they were recorded. By date, with approximate ages: [TimelineDao]. */
    @Query("SELECT * FROM MilestoneRecord WHERE childId = :childId AND deletedAt IS NULL ORDER BY createdAt")
    fun observeByChild(childId: String): Flow<List<MilestoneRecordEntity>>
}

@Dao
interface TimelineEventDao : SyncedDao<TimelineEventEntity> {
    @Query("SELECT * FROM TimelineEvent WHERE id = :id")
    override suspend fun findById(id: String): TimelineEventEntity?

    @Query("SELECT * FROM TimelineEvent WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<TimelineEventEntity?>

    /** Newest first. */
    @Query(
        """
        SELECT * FROM TimelineEvent
        WHERE childId = :childId AND deletedAt IS NULL
        ORDER BY date DESC, createdAt DESC
        """,
    )
    fun observeByChild(childId: String): Flow<List<TimelineEventEntity>>

    /** The day of a child's newest photo until [today], whichever phone added it. */
    @Query(
        """
        SELECT MAX(date) FROM TimelineEvent
        WHERE childId = :childId AND type = 'CHILD_PHOTO' AND deletedAt IS NULL AND date <= :today
        """,
    )
    fun observeLastPhotoDay(childId: String, today: LocalDate): Flow<LocalDate?>

    /** The same once, e.g. within a transaction. */
    @Query(
        """
        SELECT MAX(date) FROM TimelineEvent
        WHERE childId = :childId AND type = 'CHILD_PHOTO' AND deletedAt IS NULL AND date <= :today
        """,
    )
    suspend fun findLastPhotoDay(childId: String, today: LocalDate): LocalDate?
}

/** A reminder that is on, with what decides when it is due. */
data class ActivePhotoReminder(
    @Embedded val reminder: PhotoReminderEntity,
    val birthDate: LocalDate,
    /** The day of the child's newest photo. */
    val lastPhotoDay: LocalDate?,
)

/** The photo reminders of this phone. They are not synced, so they are written without `SyncedWriter`. */
@Dao
interface PhotoReminderDao {
    @Query("SELECT * FROM PhotoReminder WHERE childId = :childId")
    fun observeByChild(childId: String): Flow<PhotoReminderEntity?>

    @Query("SELECT * FROM PhotoReminder WHERE childId = :childId")
    suspend fun findByChild(childId: String): PhotoReminderEntity?

    /** Also those that are off. */
    @Query("SELECT * FROM PhotoReminder ORDER BY childId")
    suspend fun findAll(): List<PhotoReminderEntity>

    @Upsert
    suspend fun save(reminder: PhotoReminderEntity)

    /** The reminders that are on, for children that are listed (see [ChildDao]). */
    @Query(
        """
        SELECT reminder.*, child.birthDate AS birthDate,
            (
                SELECT MAX(event.date) FROM TimelineEvent AS event
                WHERE event.childId = reminder.childId AND event.type = 'CHILD_PHOTO'
                    AND event.deletedAt IS NULL AND event.date <= :today
            ) AS lastPhotoDay
        FROM PhotoReminder AS reminder
        JOIN Child AS child ON child.id = reminder.childId
        WHERE reminder.enabled = 1
            AND child.birthDate IS NOT NULL AND child.archivedAt IS NULL AND child.deletedAt IS NULL
        ORDER BY reminder.nextDue, reminder.childId
        """,
    )
    suspend fun findActive(today: LocalDate): List<ActivePhotoReminder>
}

/** Where a [TimelineRow] comes from; [table] is also the `ownerTable` of its media. */
enum class TimelineKind(val table: String) {
    MEASUREMENT(Tables.MEASUREMENT),
    CLOTHING_SIZE(Tables.CLOTHING_SIZE_RECORD),
    SHOE_SIZE(Tables.SHOE_SIZE_RECORD),
    MILESTONE(Tables.MILESTONE_RECORD),
    CHILD_PHOTO(Tables.TIMELINE_EVENT),
    OTHER_EVENT(Tables.TIMELINE_EVENT),
    PREGNANCY_ENTRY(Tables.PREGNANCY_ENTRY),
}

/** One entry of a child's timeline: a view of the record [id] in the table of [kind]. */
data class TimelineRow(
    val kind: TimelineKind,
    val id: String,
    val childId: String,
    val date: LocalDate,
    /** [date] was calculated from an approximate age (GEN-02). */
    val isDateApproximate: Boolean,
    /** What the parents called it, else null. For a custom milestone, its name. */
    val title: String?,
    /**
     * What the record is, if [kind] does not say it: the clothing or shoe size, the milestone's
     * `definitionKey`, or the name of the [PregnancyEntryKind].
     */
    val subject: String?,
    val note: String?,
    /** The first picture or video, null if there is none. Never a report. */
    val thumbnailAssetId: String?,
)

/** The unified timeline (work_plan.md B3, TL-01). */
@Dao
interface TimelineDao {
    /**
     * Everything recorded for a child, newest first, with the entries of the linked pregnancy
     * (PREG-09) unless that one was closed.
     *
     * An expected baby has no timeline: its entries are on the page of the pregnancy.
     */
    @Query(
        """
        SELECT entry.kind AS kind, entry.id AS id, entry.childId AS childId, entry.date AS date,
            entry.isDateApproximate AS isDateApproximate, entry.title AS title,
            entry.subject AS subject, entry.note AS note,
            (
                SELECT link.assetId FROM MediaLink AS link
                JOIN MediaAsset AS asset ON asset.id = link.assetId
                WHERE link.ownerTable = entry.ownerTable AND link.ownerId = entry.id
                    AND link.role = 'PICTURE' AND link.deletedAt IS NULL AND asset.deletedAt IS NULL
                ORDER BY link.sortOrder, link.createdAt LIMIT 1
            ) AS thumbnailAssetId
        FROM (
            SELECT 'MEASUREMENT' AS kind, 'Measurement' AS ownerTable, m.id AS id,
                m.childId AS childId, m.date AS date, 0 AS isDateApproximate, NULL AS title,
                NULL AS subject, m.note AS note, m.createdAt AS createdAt
            FROM Measurement AS m
            WHERE m.childId = :childId AND m.deletedAt IS NULL
            UNION ALL
            SELECT 'CLOTHING_SIZE', 'ClothingSizeRecord', s.id,
                s.childId, s.date, 0, NULL,
                s.sizeKey, NULL, s.createdAt
            FROM ClothingSizeRecord AS s
            WHERE s.childId = :childId AND s.deletedAt IS NULL
            UNION ALL
            SELECT 'SHOE_SIZE', 'ShoeSizeRecord', f.id,
                f.childId, f.date, 0, NULL,
                f.sizeKey, NULL, f.createdAt
            FROM ShoeSizeRecord AS f
            WHERE f.childId = :childId AND f.deletedAt IS NULL
            UNION ALL
            SELECT 'MILESTONE', 'MilestoneRecord', r.id,
                r.childId, COALESCE(r.date, date(c.birthDate, '+' || r.approxAgeMonths || ' months')),
                r.date IS NULL, d.name,
                r.definitionKey, r.notes, r.createdAt
            FROM MilestoneRecord AS r
            JOIN Child AS c ON c.id = r.childId
            LEFT JOIN MilestoneDefinition AS d ON r.definitionKey = 'custom:' || d.id
            WHERE r.childId = :childId AND r.deletedAt IS NULL
                AND (r.date IS NOT NULL OR (r.approxAgeMonths IS NOT NULL AND c.birthDate IS NOT NULL))
            UNION ALL
            SELECT CASE e.type WHEN 'CHILD_PHOTO' THEN 'CHILD_PHOTO' ELSE 'OTHER_EVENT' END,
                'TimelineEvent', e.id,
                e.childId, e.date, 0, e.title,
                NULL, e.description, e.createdAt
            FROM TimelineEvent AS e
            WHERE e.childId = :childId AND e.deletedAt IS NULL
            UNION ALL
            SELECT 'PREGNANCY_ENTRY', 'PregnancyEntry', p.id,
                b.id, p.date, 0, p.title,
                p.kind, p.notes, p.createdAt
            FROM Child AS b
            JOIN Pregnancy AS g ON g.id = b.pregnancyId
            JOIN PregnancyEntry AS p ON p.pregnancyId = g.id
            WHERE b.id = :childId AND b.birthDate IS NOT NULL
                AND g.status <> 'CLOSED' AND g.deletedAt IS NULL AND p.deletedAt IS NULL
        ) AS entry
        ORDER BY entry.date DESC, entry.createdAt DESC
        """,
    )
    fun observeByChild(childId: String): Flow<List<TimelineRow>>
}
