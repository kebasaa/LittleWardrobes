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
import io.github.kebasaa.littlewardrobes.data.db.TimelineKind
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
    /** The names of the babies, in the order of [babyNumbers]. Those left out have none. */
    val names: List<String?> = emptyList(),
    val note: String? = null,
    /** The numbers of the babies the parents have set aside. */
    val setAside: Set<Int> = emptySet(),
    /** By the number of the baby. Those whose gender is not known are left out. */
    val genders: Map<Int, Gender> = emptyMap(),
) {
    /** The babies that are counted: the first [babyCount] numbers from 1 that are not [setAside]. */
    val babyNumbers: List<Int>
        get() = generateSequence(1) { it + 1 }.filter { it !in setAside }.take(babyCount).toList()

    fun nameOf(number: Int): String? = names.getOrNull(babyNumbers.indexOf(number))

    fun genderOf(number: Int): Gender = genders[number] ?: Gender.NEUTRAL
}

/** What is in the record of [PregnancyProfile]. */
val PregnancyProfile.details: PregnancyDetails
    get() = PregnancyDetails(
        dueDate = pregnancy.dueDate,
        dueDateBasis = pregnancy.dueDateBasis,
        babyCount = names.size,
        names = names,
        note = pregnancy.note,
        setAside = (1..(babyNumbers.maxOrNull() ?: 0)).toSet() - babyNumbers.toSet(),
        genders = babies.associate { it.number to it.gender }.filterValues { it != Gender.NEUTRAL },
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

/** What the parents enter about the birth of a baby (PREG-07). Only the date is needed. */
data class BabyBirth(
    val birthDate: LocalDate,
    val name: String? = null,
    val gender: Gender = Gender.NEUTRAL,
    val weightG: Int? = null,
    val lengthCm: Double? = null,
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
 * `FixedIds.expectedBaby(pregnancyId, index)`, so two phones always mean the same row. If the number is
 * lowered, the parents choose which baby is set aside: its row is archived with all its inventory, and
 * comes back if the number is raised again. Which babies are counted is in [countedBabies].
 *
 * A birth completes the pregnancy, also if only some of the babies are entered: the others are set aside in
 * the same way, and their birth can be entered later ([recordBirth]).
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

    /**
     * The babies whose wardrobe is shown with their pregnancy (PREG-13): the expected ones, and those that were left
     * out when the birth of another one was entered ([wasLeftOutBy]), which are still to come.
     */
    val babiesWithWardrobe: Flow<List<ChildEntity>> = combine(
        database.childDao().observeExpectedBabies(),
        database.childDao().observeSetAsideAfterBirth(),
        database.pregnancyDao().observeAll(),
    ) { expected, setAside, pregnancies ->
        val byId = pregnancies.associateBy { it.id }
        expected + setAside.filter { baby -> byId[baby.pregnancyId]?.let { baby.wasLeftOutBy(it) } == true }
    }.distinctUntilChanged()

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

    /** Adds a pregnancy after the others, with the profile of each baby, all or nothing. */
    suspend fun create(details: PregnancyDetails): PregnancyEntity {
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
            for (number in details.babyNumbers) {
                addBaby(added.id, number, details.nameOf(number), details.genderOf(number))
            }
            added
        }
    }

    /**
     * Saves what changed between [before], as the form was opened, and [after]. Everything else stays
     * as it is now, so a change that another phone made in the meantime is kept.
     *
     * After a birth the babies are children: their number, names and genders are no longer changed here.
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
                if (after.babyNumbers != before.babyNumbers) {
                    for (number in after.babyNumbers) {
                        addBaby(id, number, after.nameOf(number), after.genderOf(number))
                        setCounted(id, number, isCounted = true)
                    }
                    for (number in before.babyNumbers - after.babyNumbers.toSet()) {
                        setCounted(id, number, isCounted = false)
                    }
                    // For a baby that another phone has added since the form was opened.
                    alignBabies(saved)
                }
                for (number in after.babyNumbers) {
                    writer.update(tables.children, FixedIds.expectedBaby(id, number)) { baby ->
                        baby.copy(
                            name = merged(before.nameOf(number), after.nameOf(number), baby.name),
                            gender = merged(before.genderOf(number), after.genderOf(number), baby.gender),
                        )
                    }
                }
            }
            saved
        }
    }

    /**
     * Makes a picture of the pregnancy the profile photo of one baby (PREG-14). It stays until it is
     * changed or removed here, also after the birth, and even if its entry is removed. After the birth
     * it belongs to the child's own profile, so nothing is changed here any more.
     *
     * @param assetId null removes the photo, and the baby icon is shown again.
     */
    suspend fun choosePhoto(pregnancyId: String, babyNumber: Int, assetId: String?) {
        writer.update(tables.children, FixedIds.expectedBaby(pregnancyId, babyNumber)) { baby ->
            if (baby.birthDate != null) baby else baby.copy(photoAssetId = assetId)
        }
    }

    /**
     * Brings the profiles of the expected babies in line with the number of babies, as [countedBabies]
     * says. Needed after a merge: if both phones changed the number, the later one counts, but the
     * profiles may have been archived for the other one. Both phones come to the same result.
     *
     * Only to be called once **all** changes have arrived: while some are missing, it could set aside
     * another baby than the parents chose. Until it has run, [PregnancyProfile.babyNumbers] is right
     * already.
     *
     * It changes nothing but `archivedAt`, and nothing at all if everything fits. It adds no profile:
     * the phone that raised the number has done so, and an empty one added here could hide its name.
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

    /**
     * Undoes [close]. The notes stay. A baby that never had a profile, because the pregnancy was added for a child
     * who had one already ([createFor], [unlink]), gets it now.
     */
    suspend fun reopen(id: String) {
        val babies = database.childDao().observeByPregnancy(id).first()
        writer.transaction {
            val saved = writer.update(tables.pregnancies, id) { row ->
                if (row.status != PregnancyStatus.CLOSED) {
                    row
                } else {
                    row.copy(status = PregnancyStatus.ONGOING, endDate = null)
                }
            }
            if (saved != null && saved.status == PregnancyStatus.ONGOING) {
                val known = babies.mapNotNull { it.babyIndex }.toSet()
                for (number in countedBabies(babies, saved.babyCount)) {
                    if (number !in known) addBaby(id, number, name = null, gender = Gender.NEUTRAL)
                }
            }
        }
    }

    /**
     * Completes the pregnancy by a birth (PREG-07). The profile that each baby has had since the pregnancy
     * was added becomes that of a child: the same row, so its wardrobe, its options and the chosen photo
     * carry on untouched. The children are placed after the others.
     *
     * Babies without an entry in [births] are set aside with everything recorded for them, as if the parents
     * had lowered the number of babies. They can be entered later, also on this way.
     *
     * If another phone has entered the same birth, the rows are the same too, so there is one child each.
     *
     * @param births by the number of the baby.
     * @param before the babies as the form was opened. A name or a gender that was not changed there stays as it is
     *   now, so that one that another phone has entered in the meantime is kept.
     * @return the children, in the order of their numbers; none if the pregnancy is no longer there.
     */
    suspend fun recordBirth(
        id: String,
        births: Map<Int, BabyBirth>,
        before: List<ExpectedBaby> = emptyList(),
    ): List<ChildEntity> {
        require(births.isNotEmpty() && births.keys.all { it in 1..MAX_BABIES }) { "No possible baby" }
        val babies = database.childDao().observeByPregnancy(id).first()
        val last = database.childDao().observeChildren().first().maxOfOrNull { it.sortOrder } ?: -1
        return writer.transaction {
            complete(id, babies, births.mapValues { it.value.birthDate }) ?: return@transaction emptyList()
            births.entries.sortedBy { it.key }.mapIndexedNotNull { position, (number, birth) ->
                val opened = before.find { it.number == number }
                addBaby(id, number, birth.name, birth.gender)
                writer.update(tables.children, FixedIds.expectedBaby(id, number)) { baby ->
                    baby.copy(
                        name = if (opened == null) birth.name else merged(opened.name, birth.name, baby.name),
                        birthDate = birth.birthDate,
                        // If it is born already, the other phone may have entered them meanwhile.
                        birthWeightG = birth.weightG ?: baby.birthWeightG.takeIf { baby.birthDate != null },
                        birthLengthCm = birth.lengthCm ?: baby.birthLengthCm.takeIf { baby.birthDate != null },
                        gender = if (opened == null) birth.gender else merged(opened.gender, birth.gender, baby.gender),
                        sortOrder = if (baby.birthDate == null) last + 1 + position else baby.sortOrder,
                        archivedAt = null,
                    )
                }
            }
        }
    }

    /**
     * Undoes [recordBirth], for a birth that was entered by mistake: the pregnancy is ongoing again, with the
     * babies that were counted before, also those that the birth has set aside. Only the dates of birth are
     * taken out of their rows. Everything else stays there, also what was recorded since
     * ([hasRecordsSinceBirth]): it is not shown before a birth is entered again.
     *
     * If a child that was linked ([link]) is from this pregnancy too, the pregnancy stays completed by that
     * child, and the others are set aside.
     *
     * @return whether the pregnancy is ongoing again.
     */
    suspend fun undoBirth(id: String): Boolean {
        val rows = database.childDao().observeByPregnancy(id).first()
        val (babies, linked) = rows.filter { it.birthDate != null }.partition { it.beganAsPregnancy() }
        if (babies.isEmpty()) return false
        val isOngoing = linked.isEmpty()
        val completed = database.pregnancyDao().observeById(id).first()
        val setAsideByBirth = rows.filter { baby -> completed != null && baby.wasLeftOutBy(completed) }
        val count = (babies + setAsideByBirth).size
        return writer.transaction {
            writer.update(tables.pregnancies, id) { row ->
                if (isOngoing) {
                    row.copy(status = PregnancyStatus.ONGOING, endDate = null, babyCount = count)
                } else {
                    row.copy(endDate = linked.mapNotNull { it.birthDate }.min(), babyCount = linked.size)
                }
            } ?: return@transaction false
            for (baby in babies) {
                // The profile of the child may have been archived, which says nothing about the baby.
                writer.update(tables.children, baby.id) { it.copy(birthDate = null, archivedAt = null) }
                if (!isOngoing) baby.babyIndex?.let { setCounted(id, it, isCounted = false) }
            }
            if (isOngoing) {
                setAsideByBirth.mapNotNull { it.babyIndex }.forEach { setCounted(id, it, isCounted = true) }
            }
            isOngoing
        }
    }

    /** Whether something would be hidden by [undoBirth], such as measurements, milestones or photos. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun hasRecordsSinceBirth(id: String): Flow<Boolean> = database.childDao().observeByPregnancy(id)
        .map { rows -> rows.filter { it.birthDate != null && it.beganAsPregnancy() }.map { it.id } }
        .distinctUntilChanged()
        .flatMapLatest { childIds ->
            if (childIds.isEmpty()) {
                flowOf(false)
            } else {
                combine(childIds.map { database.timelineDao().observeByChild(it) }) { timelines ->
                    timelines.any { rows -> rows.any { it.kind != TimelineKind.PREGNANCY_ENTRY } }
                }
            }
        }
        .distinctUntilChanged()

    /**
     * Adds a pregnancy afterwards, for a child who already has a profile (PREG-08). It is completed from the
     * start, so it is never a profile of its own, and it has no expected babies.
     *
     * @return null if there is no such child, or if it has a pregnancy already.
     */
    suspend fun createFor(childId: String, dueDate: LocalDate? = null): PregnancyEntity? {
        val child = linkableChild(childId) ?: return null
        val last = database.pregnancyDao().observeAll().first().maxOfOrNull { it.sortOrder } ?: -1
        return writer.transaction {
            val added = writer.add(
                tables.pregnancies,
                PregnancyEntity(
                    id = uuidV7(),
                    dueDate = dueDate,
                    status = PregnancyStatus.BORN,
                    endDate = child.birthDate,
                    sortOrder = last + 1,
                ),
            )
            writer.update(tables.children, childId) { it.copy(pregnancyId = added.id, babyIndex = 1) }
            added
        }
    }

    /**
     * Says that a child who already has a profile is baby [number] of a pregnancy (PREG-08), which completes
     * it like a birth. A profile that was prepared for this baby is set aside: its wardrobe stays with the
     * pregnancy.
     *
     * @return false if one of the two is no longer there, or the child has a pregnancy already.
     */
    suspend fun link(childId: String, pregnancyId: String, number: Int): Boolean {
        require(number in 1..MAX_BABIES) { "No possible baby" }
        val birthDate = linkableChild(childId)?.birthDate ?: return false
        val babies = database.childDao().observeByPregnancy(pregnancyId).first()
        return writer.transaction {
            complete(pregnancyId, babies, mapOf(number to birthDate)) ?: return@transaction false
            setCounted(pregnancyId, number, isCounted = false)
            writer.update(tables.children, childId) { it.copy(pregnancyId = pregnancyId, babyIndex = number) }
            true
        }
    }

    /**
     * Undoes [link] and [createFor]. Nothing is lost: if the pregnancy has no other child, it becomes a closed
     * record, which can be reopened. A child whose profile began as this pregnancy stays with it.
     */
    suspend fun unlink(childId: String) {
        val child = database.childDao().observeById(childId).first() ?: return
        val pregnancyId = child.pregnancyId ?: return
        val number = child.babyIndex ?: return
        if (child.beganAsPregnancy()) return
        val others = database.childDao().observeByPregnancy(pregnancyId).first()
            .filter { it.birthDate != null && it.id != childId }
        writer.transaction {
            writer.update(tables.children, childId) { it.copy(pregnancyId = null, babyIndex = null) }
            writer.update(tables.pregnancies, pregnancyId) { row ->
                if (others.isEmpty()) {
                    row.copy(status = PregnancyStatus.CLOSED, endDate = null, babyCount = 1)
                } else {
                    row.copy(endDate = others.mapNotNull { it.birthDate }.min(), babyCount = others.size)
                }
            }
            // The profile that was prepared for this baby, if there is one.
            if (others.isEmpty()) setCounted(pregnancyId, number, isCounted = true)
        }
    }

    private suspend fun linkableChild(id: String): ChildEntity? {
        val child = database.childDao().observeById(id).first() ?: return null
        if (child.birthDate == null) return null
        val linked = child.pregnancyId?.let { database.pregnancyDao().observeById(it).first() }
        return child.takeIf { linked == null }
    }

    /**
     * Sets the pregnancy to `BORN` with the babies in [born] and those born before; sets the others of
     * [babies], which are all rows of this pregnancy, aside. Called inside a transaction.
     *
     * @param born the dates of birth by the number of the baby.
     * @return null if the pregnancy is no longer there.
     */
    private suspend fun complete(
        id: String,
        babies: List<ChildEntity>,
        born: Map<Int, LocalDate>,
    ): PregnancyEntity? {
        val dates = mutableMapOf<Int, LocalDate>()
        for (baby in babies) {
            val birthDate = baby.birthDate ?: continue
            baby.babyIndex?.let { dates[it] = birthDate }
        }
        dates += born
        val saved = writer.update(tables.pregnancies, id) {
            it.copy(status = PregnancyStatus.BORN, endDate = dates.values.min(), babyCount = dates.size)
        }
        if (saved != null) {
            babies.filter { it.birthDate == null }.mapNotNull { it.babyIndex }.filter { it !in dates }
                .forEach { setCounted(id, it, isCounted = false) }
        }
        return saved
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
        gender: Gender,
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
        val babies = (1..maxOf(MAX_BABIES, pregnancy.babyCount))
            .mapNotNull { tables.children.dao.findById(FixedIds.expectedBaby(pregnancy.id, it)) }
            .filter { it.sync.deletedAt == null }
        val counted = countedBabies(babies, pregnancy.babyCount)
        for (number in babies.mapNotNull { it.babyIndex }) {
            setCounted(pregnancy.id, number, isCounted = number in counted)
        }
    }

    /** Sets the profile of a baby aside or brings it back, with everything in it. */
    private suspend fun setCounted(pregnancyId: String, number: Int, isCounted: Boolean) {
        // Whole milliseconds, as they are stored.
        val now = Instant.ofEpochMilli(System.currentTimeMillis())
        writer.update(tables.children, FixedIds.expectedBaby(pregnancyId, number)) { baby ->
            when {
                baby.birthDate != null -> baby
                isCounted -> baby.copy(archivedAt = null)
                else -> baby.copy(archivedAt = baby.archivedAt ?: now)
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
    ) { babies, photos ->
        val photoByBaby = photos.associate { it.childId to it.asset }
        fun babyOf(number: Int): ExpectedBaby {
            val rows = babies.filter { it.babyIndex == number }
            // A child linked afterwards stands for the baby, before the profile that was prepared for it.
            val row = rows.firstOrNull { it.birthDate != null } ?: rows.firstOrNull()
            return ExpectedBaby(
                number = number,
                name = row?.name?.ifBlank { null },
                gender = row?.gender ?: Gender.NEUTRAL,
                photo = row?.let { photoByBaby[it.id] },
                birthWeightG = row?.birthWeightG,
                birthLengthCm = row?.birthLengthCm,
            )
        }
        val numbers = babies.mapNotNull { it.babyIndex }.distinct()
        val born = babies.filter { it.birthDate != null }
        val bornNumbers = born.mapNotNull { it.babyIndex }.toSet()
        val counted = countedBabies(babies, pregnancy)
        val isCompleted = pregnancy.status == PregnancyStatus.BORN
        PregnancyProfile(
            // The date of birth may have been corrected in the child's own profile.
            pregnancy = if (isCompleted && born.isNotEmpty()) {
                pregnancy.copy(endDate = born.mapNotNull { it.birthDate }.min())
            } else {
                pregnancy
            },
            babies = counted.map { babyOf(it) },
            otherNames = (numbers - counted.toSet())
                .mapNotNull { number -> babyOf(number).name?.let { number to it } }
                .toMap(),
            unborn = (if (isCompleted) numbers else counted)
                .filter { it !in bornNumbers }
                .map { babyOf(it) },
        )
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

/**
 * The numbers of the [babies] of one pregnancy that are counted, in order. There are always [babyCount],
 * at least one, and never fewer than are born.
 *
 * Usually these are the babies that are not archived. Only after a merge there can be too many or too few
 * of them, if both phones changed the number. Then both have to come to the same result:
 * - Too many: those with the lowest numbers are counted.
 * - Too few, e.g. because each parent set aside another baby: the one that was set aside first is counted
 *   again. So the later choice counts.
 *
 * A baby whose row has not arrived yet is counted if no other one is left.
 */
internal fun countedBabies(babies: List<ChildEntity>, babyCount: Int): List<Int> {
    // After the birth, "archived" is about the child's own profile.
    val (counted, setAside) = babies.partition { it.birthDate != null || it.archivedAt == null }
    val bornCount = babies.filter { it.birthDate != null }.mapNotNull { it.babyIndex }.distinct().size
    val known = counted.sortedWith(compareBy({ it.birthDate == null }, { it.babyIndex })) +
        setAside.sortedWith(compareBy({ it.sync.fieldClocks[ARCHIVED_AT] ?: it.sync.updatedAt }, { it.babyIndex }))
    return (known.asSequence().mapNotNull { it.babyIndex } + generateSequence(1) { it + 1 })
        .distinct()
        .take(maxOf(babyCount, bornCount, 1))
        .sorted()
        .toList()
}

/**
 * The same for the [babies] of this [pregnancy] as this phone has them. After the birth these are the children that
 * are born, whatever `babyCount` says: if a twin was deleted for good on this phone but kept on another one (CHD-10),
 * the number that both share counts a child that is not here.
 */
internal fun countedBabies(babies: List<ChildEntity>, pregnancy: PregnancyEntity): List<Int> {
    val born = babies.filter { it.birthDate != null }.mapNotNull { it.babyIndex }.distinct().sorted()
    val isCompleted = pregnancy.status == PregnancyStatus.BORN && born.isNotEmpty()
    return if (isCompleted) born else countedBabies(babies, pregnancy.babyCount)
}

/**
 * Whether this baby is set aside because its birth was not entered with that of the others. The birth sets it aside
 * after the status of its [pregnancy] was changed; the parents, who count one baby fewer, do so before it.
 */
internal fun ChildEntity.wasLeftOutBy(pregnancy: PregnancyEntity): Boolean {
    val completedAt = pregnancy.sync.fieldClocks[STATUS] ?: return false
    val setAsideAt = sync.fieldClocks[ARCHIVED_AT] ?: return false
    return birthDate == null && archivedAt != null && setAsideAt > completedAt
}

/** The field of `Child`, as in `SyncMeta.fieldClocks`. */
private const val ARCHIVED_AT = "archivedAt"

/** The field of `Pregnancy`. */
private const val STATUS = "status"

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
