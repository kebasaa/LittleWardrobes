package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.DueDateBasis
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.LinkedMedia
import io.github.kebasaa.littlewardrobes.data.db.LocalDateSerializer
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.PregnancyBabyValuesEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.db.observeWithBabyValues
import io.github.kebasaa.littlewardrobes.data.media.MediaStore
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

/** What the parents enter about a pregnancy (PREG-01). Everything can be left out. */
@Serializable
data class PregnancyDetails(
    @Serializable(with = LocalDateSerializer::class) val dueDate: LocalDate? = null,
    val dueDateBasis: DueDateBasis? = null,
    val babyCount: Int = 1,
    /** The names of the babies, the first one for baby 1. Those left out have none. */
    val names: List<String?> = emptyList(),
    val note: String? = null,
) {
    /** @param index from 1. */
    fun nameOf(index: Int): String? = names.getOrNull(index - 1)
}

/** What is in the record of [PregnancyProfile]. */
val PregnancyProfile.details: PregnancyDetails
    get() = PregnancyDetails(
        dueDate = pregnancy.dueDate,
        dueDateBasis = pregnancy.dueDateBasis,
        babyCount = names.size,
        names = names,
        note = pregnancy.note,
    )

/** The values of one baby in an entry, as entered and never assessed (PREG-05, PREG-12). */
@Serializable
data class BabyValues(
    val heartRateBpm: Int? = null,
    val estimatedWeightG: Int? = null,
    val crownRumpMm: Double? = null,
    val biparietalMm: Double? = null,
    val headCircumferenceMm: Double? = null,
    val abdominalCircumferenceMm: Double? = null,
    val femurLengthMm: Double? = null,
    val position: String? = null,
) {
    val isEmpty: Boolean get() = this == BabyValues()
}

/** What the parents enter about a check-up or another moment (PREG-03, PREG-05). */
@Serializable
data class PregnancyEntryDetails(
    @Serializable(with = LocalDateSerializer::class) val date: LocalDate,
    val kind: PregnancyEntryKind,
    val title: String? = null,
    /** The practitioner or the place. */
    val provider: String? = null,
    val notes: String? = null,
    val motherWeightKg: Double? = null,
    val bloodPressureSystolic: Int? = null,
    val bloodPressureDiastolic: Int? = null,
    val fundalHeightCm: Double? = null,
    /** By the number of the baby, from 1 (PREG-06). Babies without any value are left out. */
    val babies: Map<Int, BabyValues> = emptyMap(),
)

/** An entry with everything that belongs to it. */
data class PregnancyEntry(
    val id: String,
    val details: PregnancyEntryDetails,
    /** Pictures, videos and reports, in order. */
    val media: List<LinkedMedia>,
)

/** A picture, video or report to attach to an entry. */
data class NewMedia(val assetId: String, val role: MediaRole, val caption: String? = null)

/** What saving an entry does to its pictures, videos and reports. */
data class EntryMediaChanges(
    val attach: List<NewMedia> = emptyList(),
    /** IDs of the links of those to take out. */
    val detach: List<String> = emptyList(),
    /** New captions by the ID of the link; null for none. */
    val captions: Map<String, String?> = emptyMap(),
)

/**
 * The pregnancies with their entries, and the profiles of the expected babies (work_plan.md B11).
 *
 * `Pregnancy.babyCount` says how many babies there are. Each has a `Child` row with the ID
 * `FixedIds.expectedBaby(pregnancyId, index)`, so two phones always mean the same row. One that is no
 * longer counted is archived with all its inventory, and comes back if the number is raised again.
 */
class PregnancyRepository(
    private val database: AppDatabase,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
    private val mediaStore: MediaStore,
) {
    /** Those that are profiles of their own: shown at the start and in the switcher. */
    val ongoing: Flow<List<PregnancyProfile>> =
        profilesOf(database.pregnancyDao().observeByStatus(PregnancyStatus.ONGOING))

    /** Closed ones and those before a birth, for Settings. */
    val notOngoing: Flow<List<PregnancyProfile>> =
        profilesOf(
            database.pregnancyDao().observeAll().map { all -> all.filter { it.status != PregnancyStatus.ONGOING } },
        )

    /** Whatever its status; null if there is none with this ID, or no longer. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun pregnancy(id: String): Flow<PregnancyProfile?> = database.pregnancyDao().observeById(id)
        .flatMapLatest { if (it == null) flowOf<PregnancyProfile?>(null) else profileOf(it) }
        .distinctUntilChanged()

    /** Oldest first. */
    fun entries(pregnancyId: String): Flow<List<PregnancyEntry>> = combine(
        database.pregnancyEntryDao().observeWithBabyValues(pregnancyId),
        database.mediaLinkDao().observeByPregnancy(pregnancyId),
    ) { entries, media ->
        val mediaByEntry = media.map { it.media }.groupBy { it.ownerId }
        entries.map { (entry, babies) ->
            PregnancyEntry(entry.id, entry.detailsWith(babies), mediaByEntry[entry.id].orEmpty())
        }
    }.distinctUntilChanged()

    /** The pictures, videos and reports of one entry, in order. */
    fun media(entryId: String): Flow<List<LinkedMedia>> =
        database.mediaLinkDao().observeByOwner(Tables.PREGNANCY_ENTRY, entryId)

    /** Those added in a form that is not saved yet, in the order of [assetIds]. */
    fun addedMedia(assetIds: List<String>): Flow<List<MediaAssetEntity>> =
        if (assetIds.isEmpty()) {
            flowOf(emptyList<MediaAssetEntity>())
        } else {
            combine(assetIds.map { database.mediaAssetDao().observeById(it) }) { it.filterNotNull() }
        }

    /**
     * Adds a pregnancy after the others, with the profile of each baby, all or nothing.
     *
     * @param genders if the parents know them, the first one for baby 1. Those left out are neutral.
     */
    suspend fun create(details: PregnancyDetails, genders: List<Gender> = emptyList()): PregnancyEntity {
        requireValid(details)
        val last = database.pregnancyDao().observeAll().first().maxOfOrNull { it.sortOrder } ?: -1
        return writer.transaction {
            val added = writer.add(
                tables.pregnancies,
                PregnancyEntity(
                    id = uuidV7(),
                    dueDate = details.dueDate,
                    dueDateBasis = details.dueDateBasis,
                    babyCount = details.babyCount,
                    note = details.note,
                    sortOrder = last + 1,
                ),
            )
            for (index in 1..details.babyCount) {
                addBaby(added.id, index, details.nameOf(index), genders.getOrNull(index - 1) ?: Gender.NEUTRAL)
            }
            added
        }
    }

    /**
     * Saves what changed between [before], as the form was opened, and [after]. Everything else stays
     * as it is now, so a change that another phone made in the meantime is kept.
     *
     * After a birth the babies are children: their number and names are no longer changed here.
     *
     * @return the pregnancy as stored; null if it is no longer there.
     */
    suspend fun update(id: String, before: PregnancyDetails, after: PregnancyDetails): PregnancyEntity? {
        requireValid(after)
        return writer.transaction {
            val saved = writer.update(tables.pregnancies, id) { row ->
                val count = if (row.status == PregnancyStatus.BORN) row.babyCount else after.babyCount
                row.copy(
                    dueDate = merged(before.dueDate, after.dueDate, row.dueDate),
                    dueDateBasis = merged(before.dueDateBasis, after.dueDateBasis, row.dueDateBasis),
                    babyCount = merged(before.babyCount, count, row.babyCount),
                    note = merged(before.note, after.note, row.note),
                )
            }
            if (saved != null && saved.status != PregnancyStatus.BORN) {
                if (after.babyCount != before.babyCount) {
                    for (index in 1..saved.babyCount) addBaby(id, index, after.nameOf(index))
                }
                alignBabies(saved)
                for (index in 1..after.babyCount) {
                    val name = after.nameOf(index)
                    if (name != before.nameOf(index)) {
                        writer.update(tables.children, FixedIds.expectedBaby(id, index)) { it.copy(name = name) }
                    }
                }
            }
            saved
        }
    }

    /**
     * Brings the profiles of the expected babies in line with the number of babies. Needed after a
     * merge: if one phone lowered the number and the other one raised it, the later number counts, but
     * the profile of a baby may still be archived, or still be there.
     *
     * It changes nothing but `archivedAt`, and nothing at all if everything fits. So it can run as
     * often as needed, also while a sync has brought only a part of the rows. It adds no profile: the
     * phone that raised the number has done so, and an empty one added here could hide its name.
     */
    suspend fun alignBabies(pregnancyId: String) {
        writer.transaction {
            val pregnancy = database.pregnancyDao().findById(pregnancyId)
            if (pregnancy != null && pregnancy.sync.deletedAt == null) alignBabies(pregnancy)
        }
    }

    /**
     * Closes the record without a birth (PREG-11), with a date and a note if the parents want to add
     * them. [note] is added to the one the pregnancy has. The babies' profiles stay as they are: they
     * are only shown with an ongoing pregnancy.
     */
    suspend fun close(id: String, endDate: LocalDate? = null, note: String? = null) {
        writer.update(tables.pregnancies, id) { row ->
            if (row.status != PregnancyStatus.ONGOING) {
                row
            } else {
                row.copy(
                    status = PregnancyStatus.CLOSED,
                    endDate = endDate,
                    note = listOfNotNull(row.note, note).joinToString("\n").ifEmpty { null },
                )
            }
        }
    }

    /** Undoes [close]. The notes stay. */
    suspend fun reopen(id: String) {
        writer.update(tables.pregnancies, id) { row ->
            if (row.status != PregnancyStatus.CLOSED) {
                row
            } else {
                row.copy(status = PregnancyStatus.ONGOING, endDate = null)
            }
        }
    }

    /**
     * Adds an entry with the values of each baby and its pictures and reports.
     *
     * Throws [IllegalArgumentException] if a value is not above 0.
     */
    suspend fun addEntry(
        pregnancyId: String,
        details: PregnancyEntryDetails,
        attach: List<NewMedia> = emptyList(),
    ): PregnancyEntryEntity {
        requireValid(details)
        val empty = PregnancyEntryDetails(details.date, details.kind)
        return writer.transaction {
            val added = writer.add(
                tables.pregnancyEntries,
                PregnancyEntryEntity(uuidV7(), pregnancyId, details.date, details.kind).changed(empty, details),
            )
            saveBabies(added.id, emptyMap(), details.babies)
            attachTo(added.id, attach)
            added
        }
    }

    /**
     * Saves what changed in an entry, as [update] does.
     *
     * Throws [IllegalArgumentException] like [addEntry].
     *
     * @return the entry as stored; null if it is no longer there.
     */
    suspend fun updateEntry(
        id: String,
        before: PregnancyEntryDetails,
        after: PregnancyEntryDetails,
        media: EntryMediaChanges = EntryMediaChanges(),
    ): PregnancyEntryEntity? {
        requireValid(after)
        return writer.transaction {
            val saved = writer.update(tables.pregnancyEntries, id) { it.changed(before, after) }
            if (saved != null) {
                saveBabies(id, before.babies, after.babies)
                media.detach.forEach { mediaStore.detach(it) }
                media.captions.forEach { (linkId, caption) ->
                    writer.update(tables.mediaLinks, linkId) { it.copy(caption = caption) }
                }
                attachTo(id, media.attach)
            }
            saved
        }
    }

    /** Removes an entry (soft delete). It keeps its values and pictures for [restoreEntry]. */
    suspend fun removeEntry(id: String): Boolean = writer.remove(tables.pregnancyEntries, id)

    /** Undoes [removeEntry]. */
    suspend fun restoreEntry(id: String): PregnancyEntryEntity? = writer.restore(tables.pregnancyEntries, id)

    /** If the baby was counted before, its profile is there already and stays as it is. */
    private suspend fun addBaby(
        pregnancyId: String,
        index: Int,
        name: String?,
        gender: Gender = Gender.NEUTRAL,
    ) {
        val id = FixedIds.expectedBaby(pregnancyId, index)
        if (writer.restore(tables.children, id) == null) {
            writer.add(
                tables.children,
                ChildEntity(id, name = name, gender = gender, pregnancyId = pregnancyId, babyIndex = index),
            )
        }
    }

    /** Called inside a transaction, where only single rows can be read. */
    private suspend fun alignBabies(pregnancy: PregnancyEntity) {
        if (pregnancy.status == PregnancyStatus.BORN) return
        for (index in 1..maxOf(MAX_BABIES, pregnancy.babyCount)) {
            // Whole milliseconds, as they are stored.
            val now = Instant.ofEpochMilli(System.currentTimeMillis())
            writer.update(tables.children, FixedIds.expectedBaby(pregnancy.id, index)) { baby ->
                when {
                    baby.birthDate != null -> baby
                    index <= pregnancy.babyCount -> baby.copy(archivedAt = null)
                    else -> baby.copy(archivedAt = baby.archivedAt ?: now)
                }
            }
        }
    }

    private suspend fun saveBabies(entryId: String, before: Map<Int, BabyValues>, after: Map<Int, BabyValues>) {
        for (index in (before.keys + after.keys).sorted()) {
            val old = before[index] ?: BabyValues()
            val new = after[index] ?: BabyValues()
            if (old == new) continue
            val id = FixedIds.pregnancyBabyValues(entryId, index)
            val saved = writer.update(tables.pregnancyBabyValues, id) { it.changed(old, new) }
            if (saved == null && !new.isEmpty) {
                writer.add(
                    tables.pregnancyBabyValues,
                    PregnancyBabyValuesEntity(id, entryId, index).changed(BabyValues(), new),
                )
            }
        }
    }

    private suspend fun attachTo(entryId: String, media: List<NewMedia>) {
        media.forEach { mediaStore.attach(it.assetId, Tables.PREGNANCY_ENTRY, entryId, it.role, it.caption) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun profilesOf(list: Flow<List<PregnancyEntity>>): Flow<List<PregnancyProfile>> = list
        .flatMapLatest { pregnancies ->
            if (pregnancies.isEmpty()) {
                flowOf(emptyList<PregnancyProfile>())
            } else {
                combine(pregnancies.map { profileOf(it) }) { it.toList() }
            }
        }
        .distinctUntilChanged()

    private fun profileOf(pregnancy: PregnancyEntity): Flow<PregnancyProfile> = combine(
        database.childDao().observeByPregnancy(pregnancy.id),
        database.pictureDao().observeByPregnancy(pregnancy.id),
    ) { babies, picture ->
        val names = List(pregnancy.babyCount.coerceAtLeast(1)) { position ->
            babies.filter { it.babyIndex == position + 1 }
                .firstNotNullOfOrNull { baby -> baby.name?.takeIf { it.isNotBlank() } }
        }
        PregnancyProfile(pregnancy, names, picture)
    }

    private fun requireValid(details: PregnancyDetails) =
        require(details.babyCount in 1..MAX_BABIES) { "Not a possible number of babies" }

    private fun requireValid(details: PregnancyEntryDetails) {
        val values = with(details) {
            listOf<Number?>(motherWeightKg, bloodPressureSystolic, bloodPressureDiastolic, fundalHeightCm)
        } + details.babies.values.flatMap { baby ->
            with(baby) {
                listOf<Number?>(
                    heartRateBpm,
                    estimatedWeightG,
                    crownRumpMm,
                    biparietalMm,
                    headCircumferenceMm,
                    abdominalCircumferenceMm,
                    femurLengthMm,
                )
            }
        }
        require(values.filterNotNull().all { it.toDouble() > 0 && it.toDouble().isFinite() }) {
            "Values must be greater than 0"
        }
    }

    companion object {
        /** The most babies that can be entered. */
        const val MAX_BABIES = 8
    }
}

/** What to store in a field: the value from the form only if it was changed there. */
private fun <T> merged(before: T, after: T, now: T): T = if (after != before) after else now

private fun PregnancyEntryEntity.detailsWith(babies: List<PregnancyBabyValuesEntity>) = PregnancyEntryDetails(
    date = date,
    kind = kind,
    title = title,
    provider = provider,
    notes = notes,
    motherWeightKg = motherWeightKg,
    bloodPressureSystolic = bloodPressureSystolic,
    bloodPressureDiastolic = bloodPressureDiastolic,
    fundalHeightCm = fundalHeightCm,
    babies = babies.associate { it.babyIndex to it.values }.filterValues { !it.isEmpty },
)

private val PregnancyBabyValuesEntity.values: BabyValues
    get() = BabyValues(
        heartRateBpm = heartRateBpm,
        estimatedWeightG = estimatedWeightG,
        crownRumpMm = crownRumpMm,
        biparietalMm = biparietalMm,
        headCircumferenceMm = headCircumferenceMm,
        abdominalCircumferenceMm = abdominalCircumferenceMm,
        femurLengthMm = femurLengthMm,
        position = position,
    )

private fun PregnancyEntryEntity.changed(before: PregnancyEntryDetails, after: PregnancyEntryDetails) = copy(
    date = merged(before.date, after.date, date),
    kind = merged(before.kind, after.kind, kind),
    title = merged(before.title, after.title, title),
    provider = merged(before.provider, after.provider, provider),
    notes = merged(before.notes, after.notes, notes),
    motherWeightKg = merged(before.motherWeightKg, after.motherWeightKg, motherWeightKg),
    bloodPressureSystolic =
        merged(before.bloodPressureSystolic, after.bloodPressureSystolic, bloodPressureSystolic),
    bloodPressureDiastolic =
        merged(before.bloodPressureDiastolic, after.bloodPressureDiastolic, bloodPressureDiastolic),
    fundalHeightCm = merged(before.fundalHeightCm, after.fundalHeightCm, fundalHeightCm),
)

private fun PregnancyBabyValuesEntity.changed(before: BabyValues, after: BabyValues) = copy(
    heartRateBpm = merged(before.heartRateBpm, after.heartRateBpm, heartRateBpm),
    estimatedWeightG = merged(before.estimatedWeightG, after.estimatedWeightG, estimatedWeightG),
    crownRumpMm = merged(before.crownRumpMm, after.crownRumpMm, crownRumpMm),
    biparietalMm = merged(before.biparietalMm, after.biparietalMm, biparietalMm),
    headCircumferenceMm = merged(before.headCircumferenceMm, after.headCircumferenceMm, headCircumferenceMm),
    abdominalCircumferenceMm =
        merged(before.abdominalCircumferenceMm, after.abdominalCircumferenceMm, abdominalCircumferenceMm),
    femurLengthMm = merged(before.femurLengthMm, after.femurLengthMm, femurLengthMm),
    position = merged(before.position, after.position, position),
)
