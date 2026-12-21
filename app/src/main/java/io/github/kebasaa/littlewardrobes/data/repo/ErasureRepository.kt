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
     * another child or to a baby that is still expected: then only what was entered for this one goes.
     */
    suspend fun eraseChild(childId: String) {
        writer.transaction {
            val child = children.findById(childId)
            if (child != null) {
                val assetIds = mutableSetOf<String>()
                val pregnancyId = child.pregnancyId
                val keepsPregnancy = pregnancyId != null &&
                    erasure.childrenOf(pregnancyId).any { it.id != childId && it.needsPregnancy() }
                if (pregnancyId == null || keepsPregnancy) eraseChild(child, assetIds)
                if (pregnancyId != null) {
                    if (keepsPregnancy) leavePregnancy(pregnancyId, child) else erasePregnancy(pregnancyId, assetIds)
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

    /** Not for a baby that was set aside: it is only kept to be brought back. */
    private fun ChildEntity.needsPregnancy(): Boolean =
        sync.deletedAt == null && (birthDate != null || archivedAt == null)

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

    /** The pregnancy stays for another child, without [child] and its values. */
    private suspend fun leavePregnancy(pregnancyId: String, child: ChildEntity) {
        val babyIndex = child.babyIndex
        if (babyIndex != null) {
            erasure.babyValuesOf(pregnancyId, babyIndex).forEach {
                erase(tables.pregnancyBabyValues, it, assetIds = mutableSetOf())
            }
        }
        // Else the app would count a baby that has no profile any more, see countedBabies. If the child was
        // deleted on another phone first, the number has already arrived from there.
        val bornCount = erasure.childrenOf(pregnancyId).count { it.birthDate != null && it.sync.deletedAt == null }
        writer.update(tables.pregnancies, pregnancyId) { pregnancy ->
            if (pregnancy.status == PregnancyStatus.BORN) {
                pregnancy.copy(babyCount = minOf(pregnancy.babyCount, maxOf(bornCount, 1)))
            } else {
                pregnancy
            }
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
