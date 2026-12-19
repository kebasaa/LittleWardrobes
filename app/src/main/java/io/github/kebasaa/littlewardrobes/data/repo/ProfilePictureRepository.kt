package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaLinkEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.media.isVideo
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import kotlinx.coroutines.flow.first

/** A child or an expected baby that a photo belongs to, with the profile picture it has now. */
data class PictureOwner(val child: ChildEntity, val picture: MediaAssetEntity?)

/**
 * Makes a photo of a record the profile picture of the child or baby it belongs to (CHD-08, PREG-14). The
 * picture stays until it is changed or removed, also if its record is removed.
 */
class ProfilePictureRepository(
    private val database: AppDatabase,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
) {
    /**
     * Whose picture the photo can be: the child of the record, or all counted babies of the pregnancy, in
     * order. Nobody's if it is a video or a report, or if it has been removed.
     *
     * @param linkId where the photo is attached to its record.
     */
    suspend fun owners(linkId: String): List<PictureOwner> {
        val link = photoLink(linkId) ?: return emptyList()
        val owners = when (link.ownerTable) {
            Tables.MEASUREMENT -> childOf(database.measurementDao().findById(link.ownerId)?.childId)
            Tables.MILESTONE_RECORD -> childOf(database.milestoneRecordDao().findById(link.ownerId)?.childId)
            Tables.TIMELINE_EVENT -> childOf(database.timelineEventDao().findById(link.ownerId)?.childId)
            Tables.PREGNANCY_ENTRY -> babiesOf(database.pregnancyEntryDao().findById(link.ownerId)?.pregnancyId)
            else -> emptyList()
        }
        return owners.map { PictureOwner(it, database.pictureDao().observeByChild(it.id).first()) }
    }

    /** False, and nothing is changed, if the photo or the child is no longer there. */
    suspend fun choose(childId: String, linkId: String): Boolean {
        val link = photoLink(linkId) ?: return false
        return writer.update(tables.children, childId) { it.copy(photoAssetId = link.assetId) } != null
    }

    private suspend fun photoLink(id: String): MediaLinkEntity? {
        val link = database.mediaLinkDao().findById(id) ?: return null
        val asset = database.mediaAssetDao().findById(link.assetId) ?: return null
        val isPhoto = link.role == MediaRole.PICTURE && !asset.isVideo
        return link.takeIf { isPhoto && it.sync.deletedAt == null && asset.sync.deletedAt == null }
    }

    private suspend fun childOf(id: String?): List<ChildEntity> =
        listOfNotNull(id?.let { database.childDao().findById(it) }).filter { it.sync.deletedAt == null }

    private suspend fun babiesOf(pregnancyId: String?): List<ChildEntity> {
        val pregnancy = pregnancyId?.let { database.pregnancyDao().findById(it) } ?: return emptyList()
        val rows = database.childDao().observeByPregnancy(pregnancy.id).first()
        val babies = countedBabies(rows, pregnancy.babyCount).mapNotNull { number ->
            val ofNumber = rows.filter { it.babyIndex == number }
            // As in PregnancyProfile: a child linked afterwards stands for the baby.
            ofNumber.firstOrNull { it.birthDate != null } ?: ofNumber.firstOrNull()
        }
        // After the birth, a baby that was not entered has no profile to show a picture on.
        return if (pregnancy.status == PregnancyStatus.BORN) babies.filter { it.birthDate != null } else babies
    }
}
