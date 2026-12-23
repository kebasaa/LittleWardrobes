package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.LocalDateSerializer
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.domain.children.ageBasis
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

/** What the parents enter about a child (CHD-02…CHD-05). */
@Serializable
data class ChildDetails(
    @Serializable(with = LocalDateSerializer::class) val birthDate: LocalDate,
    val gender: Gender,
    val name: String? = null,
    val birthWeightG: Int? = null,
    val birthLengthCm: Double? = null,
    val referenceSex: ReferenceSex = ReferenceSex.BOTH,
    /** The photo the parents chose, or null for the baby icon (CHD-08). */
    val photoAssetId: String? = null,
    val sizeSystem: SizeSystem = SizeSystem.EU,
    val fourSeasons: Boolean = false,
    /** Only used without a due date in the pregnancy record (GRO-07). */
    @Serializable(with = LocalDateSerializer::class) val dueDate: LocalDate? = null,
    /** The parents' switch for the corrected age; null: on for a child born early. */
    val correctedAge: Boolean? = null,
)

/** The child profiles (CHD-01). Expected babies belong to the pregnancies (B11), not here. */
class ChildRepository(
    private val database: AppDatabase,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
) {
    /** The children in the parents' order, without archived ones. */
    val children: Flow<List<ChildEntity>> = database.childDao().observeChildren()

    val archivedChildren: Flow<List<ChildEntity>> = database.childDao().observeArchivedChildren()

    /** The IDs of the [children] and of the ongoing pregnancies, from one look at the database. */
    val profileIds: Flow<Set<String>> =
        database.childDao().observeProfileIds().map { it.toSet() }.distinctUntilChanged()

    /** Null if there is no such child, or no longer. */
    fun child(id: String): Flow<ChildEntity?> = database.childDao().observeById(id)

    /**
     * From when the child's age counts where it is compared with others (GRO-07): with the due date of its pregnancy,
     * else its own. Null without a date of birth, or without such a child.
     */
    fun ageBasis(childId: String): Flow<AgeBasis?> =
        combine(child(childId), database.pregnancyDao().observeOfChild(childId)) { child, pregnancy ->
            child?.ageBasis(pregnancy?.dueDate)
        }.distinctUntilChanged()

    /** The due date of the pregnancy a child is linked to; null without one, or if it has none. */
    fun pregnancyDueDate(childId: String): Flow<LocalDate?> =
        database.pregnancyDao().observeOfChild(childId).map { it?.dueDate }.distinctUntilChanged()

    /** The photo the parents chose, else null (CHD-08). */
    fun picture(childId: String): Flow<MediaAssetEntity?> = database.pictureDao().observeByChild(childId)

    /**
     * The numbers of the children and expected babies without a name, by ID ([childNumbers]). Also of the babies of
     * closed pregnancies, whose clothes can still be copied or moved.
     */
    val numbers: Flow<Map<String, Int>> = combine(
        children,
        archivedChildren,
        database.childDao().observeUnbornBabies(),
        database.pregnancyDao().observeAll(),
    ) { children, archived, expected, pregnancies ->
        val all = children + archived + expected
        val babies = all.groupBy { it.pregnancyId }
        childNumbers(all, pregnancies.associate { it.id to countedBabies(babies[it.id].orEmpty(), it).size })
    }.distinctUntilChanged()

    /** The colour of each child and pregnancy, by ID ([profileColorNumbers]). */
    val colorNumbers: Flow<Map<String, Int>> =
        database.childDao().observeOrigins().map { profileColorNumbers(it) }.distinctUntilChanged()

    /** A photo chosen in the form but not saved yet. */
    fun photo(assetId: String): Flow<MediaAssetEntity?> = database.mediaAssetDao().observeById(assetId)

    /** Adds a child after the others and returns it. */
    suspend fun create(details: ChildDetails): ChildEntity {
        val last = children.first().maxOfOrNull { it.sortOrder } ?: -1
        return writer.add(
            tables.children,
            ChildEntity(
                id = uuidV7(),
                name = details.name,
                birthDate = details.birthDate,
                birthWeightG = details.birthWeightG,
                birthLengthCm = details.birthLengthCm,
                gender = details.gender,
                referenceSex = details.referenceSex,
                photoAssetId = details.photoAssetId,
                sizeSystem = details.sizeSystem,
                fourSeasons = details.fourSeasons,
                dueDate = details.dueDate,
                correctedAge = details.correctedAge,
                sortOrder = last + 1,
            ),
        )
    }

    /**
     * Saves what changed between [before], as the form was opened, and [after]. Everything else
     * stays as it is now, so a change that another phone made in the meantime is kept.
     */
    suspend fun update(id: String, before: ChildDetails, after: ChildDetails) {
        fun <T> merged(field: (ChildDetails) -> T, now: T): T =
            if (field(after) != field(before)) field(after) else now

        writer.update(tables.children, id) { child ->
            child.copy(
                name = merged({ it.name }, child.name),
                birthDate = merged({ it.birthDate }, child.birthDate),
                birthWeightG = merged({ it.birthWeightG }, child.birthWeightG),
                birthLengthCm = merged({ it.birthLengthCm }, child.birthLengthCm),
                gender = merged({ it.gender }, child.gender),
                referenceSex = merged({ it.referenceSex }, child.referenceSex),
                photoAssetId = merged({ it.photoAssetId }, child.photoAssetId),
                sizeSystem = merged({ it.sizeSystem }, child.sizeSystem),
                fourSeasons = merged({ it.fourSeasons }, child.fourSeasons),
                dueDate = merged({ it.dueDate }, child.dueDate),
                correctedAge = merged({ it.correctedAge }, child.correctedAge),
            )
        }
    }

    /** Hides the child from every list. All its records are kept, and [unarchive] brings it back. */
    suspend fun archive(id: String) {
        // Whole milliseconds, as they are stored.
        val now = Instant.ofEpochMilli(System.currentTimeMillis())
        writer.update(tables.children, id) { it.copy(archivedAt = it.archivedAt ?: now) }
    }

    suspend fun unarchive(id: String) {
        writer.update(tables.children, id) { it.copy(archivedAt = null) }
    }

    /** Puts the children in the order of [ids]. */
    suspend fun reorder(ids: List<String>) {
        writer.transaction {
            ids.forEachIndexed { index, id ->
                writer.update(tables.children, id) { it.copy(sortOrder = index) }
            }
        }
    }
}
