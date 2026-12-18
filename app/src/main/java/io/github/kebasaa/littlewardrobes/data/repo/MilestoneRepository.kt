package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.LinkedMedia
import io.github.kebasaa.littlewardrobes.data.db.LocalDateSerializer
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDefinitionEntity
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDomain
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.media.MediaStore
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.Serializable

/** When a child reached a milestone (MS-02): on a day, or at about an age. Never both. */
@Serializable
sealed interface Achieved {
    @Serializable
    data class OnDate(
        @Serializable(with = LocalDateSerializer::class) val date: LocalDate,
    ) : Achieved

    /** At about [fromMonths], or between [fromMonths] and [toMonths], which is never smaller. */
    @Serializable
    data class AtAge(val fromMonths: Int, val toMonths: Int? = null) : Achieved
}

/** What the parents enter about a milestone their child reached. */
@Serializable
data class MilestoneDetails(
    /** Null only for a stored record, see [MilestoneRecordEntity.achieved]. Needed to save one. */
    val achieved: Achieved?,
    val notes: String? = null,
)

/**
 * When the milestone was reached. Null if the record does not say it, and the date if it has an age
 * too: changes of two phones are merged field by field, so a record can have neither or both. The
 * next change of the time here puts it right.
 */
val MilestoneRecordEntity.achieved: Achieved?
    get() {
        val from = approxAgeMonths
        return when {
            date != null -> Achieved.OnDate(date)
            from != null -> Achieved.AtAge(from, approxAgeMonthsTo?.takeIf { it > from })
            else -> null
        }
    }

val MilestoneRecordEntity.details: MilestoneDetails get() = MilestoneDetails(achieved, notes)

/** The first possible day, to sort by; null if it is not known. */
fun Achieved.firstDay(birthDate: LocalDate?): LocalDate? = when (this) {
    is Achieved.OnDate -> date
    is Achieved.AtAge -> birthDate?.plusMonths(fromMonths.toLong())
}

/** What the parents enter about a milestone of their own (MS-03). */
@Serializable
data class OwnMilestoneDetails(val name: String, val domain: MilestoneDomain, val notes: String? = null)

val MilestoneDefinitionEntity.details: OwnMilestoneDetails get() = OwnMilestoneDetails(name, domain, notes)

/**
 * The milestones the children reached (MS-01, MS-02) and those the parents defined themselves
 * (MS-03). The built-in ones are in `AppContainer.milestoneCatalogue`.
 *
 * A child has at most one record of a milestone. Both parents may record the same one before their
 * phones sync: the fixed ID makes it the same row on both, so that the merge (WP-8.1) puts the two
 * together and asks about what differs.
 */
class MilestoneRepository(
    private val database: AppDatabase,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
    private val mediaStore: MediaStore,
) {
    /** What a child has reached, in the order it was recorded: one record for each milestone. */
    fun records(childId: String): Flow<List<MilestoneRecordEntity>> =
        database.milestoneRecordDao().observeByChild(childId)

    /** The parents' own milestones, for all children, oldest first. Also the archived ones. */
    val ownMilestones: Flow<List<MilestoneDefinitionEntity>> =
        database.milestoneDefinitionDao().observeAll()

    /** The photos and videos of a record, in order. */
    fun media(recordId: String): Flow<List<LinkedMedia>> =
        database.mediaLinkDao().observeByOwner(Tables.MILESTONE_RECORD, recordId)

    /** Photos and videos added in a form that is not saved yet, in the order of [assetIds]. */
    fun addedMedia(assetIds: List<String>): Flow<List<MediaAssetEntity>> =
        if (assetIds.isEmpty()) {
            flowOf(emptyList<MediaAssetEntity>())
        } else {
            combine(assetIds.map { database.mediaAssetDao().observeById(it) }) { it.filterNotNull() }
        }

    /**
     * Records that a child reached a milestone, with the photos and videos [attach] (IDs of media
     * assets). One that was removed earlier starts anew, without its former photos.
     *
     * Throws [IllegalArgumentException] if [details] does not say when, or the ages are not possible.
     *
     * @param definitionKey `MilestoneRecordEntity.builtInKey` or `customKey`.
     * @return null if it is recorded already, e.g. by a sync in the meantime. Nothing is stored then.
     */
    suspend fun record(
        childId: String,
        definitionKey: String,
        details: MilestoneDetails,
        attach: List<String> = emptyList(),
    ): MilestoneRecordEntity? {
        val achieved = requireValid(details)
        val id = FixedIds.milestoneRecord(childId, definitionKey)
        // Those of a record that was removed, which keeps them for the undo.
        val formerMedia = media(id).first()
        return writer.transaction {
            val existing = database.milestoneRecordDao().findById(id)
            if (existing != null && existing.sync.deletedAt == null) {
                null
            } else {
                formerMedia.forEach { mediaStore.detach(it.linkId) }
                val added = writer.add(
                    tables.milestoneRecords,
                    MilestoneRecordEntity(
                        id = id,
                        childId = childId,
                        definitionKey = definitionKey,
                        notes = details.notes,
                    ).withAchieved(achieved),
                )
                attachTo(id, attach)
                added
            }
        }
    }

    /**
     * Saves what changed between [before], as the form was opened, and [after]. Everything else
     * stays as it is now, so a change that another phone made in the meantime is kept.
     *
     * Throws [IllegalArgumentException] like [record].
     *
     * @param attach IDs of the media assets to add.
     * @param detach IDs of the links of photos and videos to remove.
     * @return the record as stored; null if it is no longer there.
     */
    suspend fun update(
        id: String,
        before: MilestoneDetails,
        after: MilestoneDetails,
        attach: List<String> = emptyList(),
        detach: List<String> = emptyList(),
    ): MilestoneRecordEntity? {
        val achieved = requireValid(after)
        return writer.transaction {
            val saved = writer.update(tables.milestoneRecords, id) { row ->
                val noted = if (after.notes != before.notes) row.copy(notes = after.notes) else row
                // Date and ages belong together. Also if the time is missing only since the form was opened.
                if (achieved != before.achieved || row.achieved == null) noted.withAchieved(achieved) else noted
            }
            if (saved != null) {
                detach.forEach { mediaStore.detach(it) }
                attachTo(id, attach)
            }
            saved
        }
    }

    /** Removes a record (soft delete); it keeps its photos. Returns false if it is not there. */
    suspend fun remove(id: String): Boolean = writer.remove(tables.milestoneRecords, id)

    /** Undoes [remove]. */
    suspend fun restore(id: String): MilestoneRecordEntity? = writer.restore(tables.milestoneRecords, id)

    /**
     * Adds a milestone of the parents' own, for all children.
     *
     * Throws [IllegalArgumentException] if the name is blank.
     */
    suspend fun addOwn(details: OwnMilestoneDetails): MilestoneDefinitionEntity {
        requireNamed(details)
        return writer.add(
            tables.milestoneDefinitions,
            MilestoneDefinitionEntity(uuidV7(), details.domain, details.name, details.notes),
        )
    }

    /** Saves what changed in a milestone of the parents' own, as [update] does. */
    suspend fun updateOwn(
        id: String,
        before: OwnMilestoneDetails,
        after: OwnMilestoneDetails,
    ): MilestoneDefinitionEntity? {
        requireNamed(after)
        return writer.update(tables.milestoneDefinitions, id) {
            it.copy(
                domain = if (after.domain != before.domain) after.domain else it.domain,
                name = if (after.name != before.name) after.name else it.name,
                notes = if (after.notes != before.notes) after.notes else it.notes,
            )
        }
    }

    /** No longer offers a milestone of the parents' own. The records of it stay. */
    suspend fun archiveOwn(id: String) {
        // Whole milliseconds, as they are stored.
        val now = Instant.ofEpochMilli(System.currentTimeMillis())
        writer.update(tables.milestoneDefinitions, id) { it.copy(archivedAt = it.archivedAt ?: now) }
    }

    /** Undoes [archiveOwn]. */
    suspend fun unarchiveOwn(id: String) {
        writer.update(tables.milestoneDefinitions, id) { it.copy(archivedAt = null) }
    }

    private suspend fun attachTo(id: String, assetIds: List<String>) {
        assetIds.forEach { mediaStore.attach(it, Tables.MILESTONE_RECORD, id, MediaRole.PICTURE) }
    }

    private fun requireNamed(details: OwnMilestoneDetails) =
        require(details.name.isNotBlank()) { "A milestone needs a name" }

    private fun requireValid(details: MilestoneDetails): Achieved {
        val achieved = requireNotNull(details.achieved) { "A milestone needs a date or an age" }
        if (achieved is Achieved.AtAge) {
            require(achieved.fromMonths >= 0) { "An age cannot be negative" }
            require(achieved.toMonths == null || achieved.toMonths >= achieved.fromMonths) {
                "The second age cannot be smaller than the first"
            }
        }
        return achieved
    }

    /** One of the two, and nothing left of the other. */
    private fun MilestoneRecordEntity.withAchieved(achieved: Achieved): MilestoneRecordEntity = when (achieved) {
        is Achieved.OnDate -> copy(date = achieved.date, approxAgeMonths = null, approxAgeMonthsTo = null)
        is Achieved.AtAge ->
            copy(date = null, approxAgeMonths = achieved.fromMonths, approxAgeMonthsTo = achieved.toMonths)
    }
}
