package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.db.SyncedRow
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.media.MediaStore
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedTable
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter

/**
 * Deletes a child or a pregnancy for good, with everything that was recorded for it (CHD-10, work_plan.md B3
 * "Deleting for good"). The rows and the photos are gone from this phone at once, also those that had been
 * removed before. This is the exception to the rule that nothing is deleted from the database, and the only
 * one: it is for parents who no longer want a profile on their phone at all.
 *
 * What other children have stays: their clothes that came from this child, photos that are also in one of
 * their records, and the parents' own milestones, which are for all children.
 *
 * All or nothing: if it fails, everything is still there.
 */
class ErasureRepository(
    database: AppDatabase,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
    private val mediaStore: MediaStore,
) {
    private val erasure = database.erasureDao()
    private val children = database.childDao()

    /**
     * Deletes a child, also an archived one. The record of its pregnancy goes too, unless it also belongs to
     * another child, to a baby that is still expected or to one whose birth has not been entered yet: then only
     * what was entered for this one goes.
     */
    suspend fun eraseChild(childId: String) {
        writer.transaction {
            val child = children.findById(childId)
            if (child != null) {
                val assetIds = mutableSetOf<String>()
                val pregnancyId = child.pregnancyId
                val others = if (pregnancyId == null) emptyList() else othersOf(pregnancyId, child)
                if (pregnancyId == null || others.isNotEmpty()) eraseChild(child, assetIds)
                if (pregnancyId != null) {
                    if (others.isEmpty()) {
                        erasePregnancy(pregnancyId, assetIds)
                    } else {
                        leavePregnancy(pregnancyId, child, others)
                    }
                }
                mediaStore.eraseUnused(assetIds)
            }
        }
    }

    /** Deletes a pregnancy with its babies, their wardrobes, the entries and the pictures. */
    suspend fun erasePregnancy(pregnancyId: String) {
        writer.transaction {
            val assetIds = mutableSetOf<String>()
            erasePregnancy(pregnancyId, assetIds)
            mediaStore.eraseUnused(assetIds)
        }
    }

    /**
     * The other children and babies that need the pregnancy of [child]. Also a baby that is set aside: one that was
     * left out when the birth was entered, since its birth can still be entered, and one that the parents had set
     * aside before if anything was recorded for it, since the app says then that nothing is deleted. Not a profile
     * that [child] took the place of when it was linked.
     */
    private suspend fun othersOf(pregnancyId: String, child: ChildEntity): List<ChildEntity> {
        val pregnancy = tables.pregnancies.dao.findById(pregnancyId)
        return erasure.childrenOf(pregnancyId).filter { other ->
            other.id != child.id && other.sync.deletedAt == null &&
                (
                    other.birthDate != null || other.archivedAt == null ||
                        (
                            other.babyIndex != child.babyIndex &&
                                (pregnancy?.let { other.wasLeftOutBy(it) } == true || hasRecords(pregnancyId, other))
                        )
                )
        }
    }

    /** Whether the parents have recorded anything for a baby that is not born. */
    private suspend fun hasRecords(pregnancyId: String, baby: ChildEntity): Boolean =
        !baby.name.isNullOrBlank() || baby.photoAssetId != null ||
            erasure.hasRecordsBeforeBirth(baby.id, pregnancyId, baby.babyIndex)

    /** @param assetIds gets those that were used by what is deleted. */
    private suspend fun eraseChild(child: ChildEntity, assetIds: MutableSet<String>) {
        val id = child.id
        erasure.inventoryLines(id).forEach { erase(tables.inventoryLines, it, assetIds) }
        erasure.inventoryItems(id).forEach { erase(tables.inventoryItems, it, assetIds) }
        erasure.inventoryCategories(id).forEach { erase(tables.inventoryCategories, it, assetIds) }
        erasure.inventoryTransfers(id).forEach { erase(tables.inventoryTransfers, it, assetIds) }
        erasure.measurements(id).forEach { erase(tables.measurements, it, assetIds) }
        erasure.clothingSizeRecords(id).forEach { erase(tables.clothingSizeRecords, it, assetIds) }
        erasure.sizeOverrides(id).forEach { erase(tables.sizeOverrides, it, assetIds) }
        erasure.shoeSizeRecords(id).forEach { erase(tables.shoeSizeRecords, it, assetIds) }
        erasure.milestoneRecords(id).forEach { erase(tables.milestoneRecords, it, assetIds) }
        erasure.timelineEvents(id).forEach { erase(tables.timelineEvents, it, assetIds) }
        erasure.deletePhotoReminder(id)
        child.photoAssetId?.let { assetIds += it }
        erase(tables.children, id, assetIds)
    }

    private suspend fun erasePregnancy(pregnancyId: String, assetIds: MutableSet<String>) {
        erasure.childrenOf(pregnancyId).forEach { eraseChild(it, assetIds) }
        erasure.pregnancyEntries(pregnancyId).forEach { entryId ->
            erasure.babyValues(entryId).forEach { erase(tables.pregnancyBabyValues, it, assetIds) }
            erase(tables.pregnancyEntries, entryId, assetIds)
        }
        erase(tables.pregnancies, pregnancyId, assetIds)
    }

    /**
     * The pregnancy stays for the [others], without [child] and its values. If none of them is born, it becomes a
     * closed record, as when a child is unlinked: it is in the list of pregnancies and can be reopened, but it does
     * not appear among the profiles by itself.
     */
    private suspend fun leavePregnancy(pregnancyId: String, child: ChildEntity, others: List<ChildEntity>) {
        val babyIndex = child.babyIndex
        if (babyIndex != null) {
            erasure.babyValuesOf(pregnancyId, babyIndex).forEach {
                erase(tables.pregnancyBabyValues, it, assetIds = mutableSetOf())
            }
        }
        // Else the app would count a baby that has no profile any more, see countedBabies. If the child was
        // deleted on another phone first, the number has already arrived from there.
        val bornCount = others.count { it.birthDate != null }
        writer.update(tables.pregnancies, pregnancyId) { pregnancy ->
            when {
                pregnancy.status != PregnancyStatus.BORN -> pregnancy
                bornCount > 0 -> pregnancy.copy(babyCount = minOf(pregnancy.babyCount, bornCount))
                else -> pregnancy.copy(
                    status = PregnancyStatus.CLOSED,
                    endDate = null,
                    babyCount = others.mapNotNull { it.babyIndex }.distinct().size.coerceAtLeast(1),
                )
            }
        }
        if (bornCount == 0) {
            others.forEach { baby -> writer.update(tables.children, baby.id) { it.copy(archivedAt = null) } }
        }
    }

    /** Deletes a row with the links of its photos. */
    private suspend fun <T : SyncedRow<T>> erase(
        table: SyncedTable<T>,
        id: String,
        assetIds: MutableSet<String>,
    ) {
        erasure.mediaLinks(table.name, id).forEach { link ->
            assetIds += link.assetId
            writer.erase(tables.mediaLinks, link.id)
        }
        erasure.deleteConflicts(table.name, id)
        writer.erase(table, id)
    }
}
