package io.github.kebasaa.littlewardrobes.data.sync.protocol

import androidx.room.withTransaction
import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.DeviceRole
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncPeerEntity
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.media.MediaFiles
import io.github.kebasaa.littlewardrobes.data.merge.ChangeBatch
import io.github.kebasaa.littlewardrobes.data.merge.ChangeSource
import io.github.kebasaa.littlewardrobes.data.merge.DeletionQuestionRepository
import io.github.kebasaa.littlewardrobes.data.merge.MergeRepository
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext

/**
 * Photos and videos that a sync has just brought, by their SHA-256: a thumbnail that was shown without its file
 * loads again (`ui/common/media`).
 */
class MediaArrivals {
    private val arrived = MutableSharedFlow<String>(extraBufferCapacity = BUFFER)

    val sha256s: SharedFlow<String> = arrived.asSharedFlow()

    internal fun arrived(sha256: String) {
        arrived.tryEmit(sha256)
    }

    private companion object {
        const val BUFFER = 64
    }
}

/**
 * What a sync reads and writes on this phone (work_plan.md B8 "Protocol"): the changes for another phone
 * ([ChangeSource]), merging those of the other one ([MergeRepository]), how far its log has been read
 * (`SyncPeer.lastSeq`) and the media files.
 *
 * A `SyncPeer` row is only ever saved as a copy of the one that is there: discovery writes its address.
 *
 * @param deviceId this phone's device ID.
 */
class SyncData(
    private val database: AppDatabase,
    private val changes: ChangeSource,
    private val merge: MergeRepository,
    private val deletions: DeletionQuestionRepository,
    private val media: MediaFiles,
    private val arrivals: MediaArrivals,
    val deviceId: () -> String,
    private val now: () -> Instant = { Instant.ofEpochMilli(System.currentTimeMillis()) },
) {
    /** The version of the database: rows of another one cannot be merged. */
    suspend fun schemaVersion(): Int = withContext(Dispatchers.IO) { database.openHelper.readableDatabase.version }

    /** Null on a phone that has no household yet. */
    suspend fun householdId(): String? = database.householdDao().findCurrent()?.id

    /** Whether [peerId] is a phone of the household that is not removed, and not this one. */
    suspend fun isPaired(peerId: String): Boolean {
        if (peerId == deviceId()) return false
        val row = database.deviceDao().findById(peerId) ?: return false
        return row.sync.deletedAt == null && row.revokedAt == null && row.certificateFingerprint == peerId
    }

    /** Whether a sync with [peerId] has ended well before. */
    suspend fun hasSynced(peerId: String): Boolean = database.syncPeerDao().findById(peerId)?.lastSyncAt != null

    /** How far this phone has read the log of [peerId]. */
    suspend fun readUpTo(peerId: String): Long = database.syncPeerDao().findById(peerId)?.lastSeq ?: 0

    /**
     * The changes for [peerId] after [after]: its own are left out. A phone with viewing only sends nothing but its
     * own `Device` row, for its name (SYNC-15); the other phones would not take anything else from it anyway.
     */
    suspend fun changesFor(peerId: String, after: Long, limit: Int): ChangeBatch {
        val batch = changes.read(after, peerId, limit)
        if (!isViewer()) return batch
        val own = batch.rows.filter { it.table == Tables.DEVICE && it.row.id == deviceId() }
        return batch.copy(rows = own, erased = emptyList())
    }

    /** Whether this phone has viewing only. */
    private suspend fun isViewer(): Boolean {
        val own = database.deviceDao().findById(deviceId()) ?: return false
        return own.sync.deletedAt == null && own.role == DeviceRole.VIEWER
    }

    /** How many entries this phone's log has after [seq]: what a sync that has read up to there still gets. */
    suspend fun entriesAfter(seq: Long): Int = withContext(Dispatchers.IO) {
        database.query("SELECT COUNT(*) FROM ChangeLog WHERE seq > ?", arrayOf<Any?>(seq)).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    /** Merges a part of the changes of [peerId] and notes how far its log has been read, both or neither. */
    suspend fun take(peerId: String, batch: ChangeBatch) {
        database.withTransaction {
            merge.apply(batch, from = peerId)
            updatePeer(peerId) { it.copy(lastSeq = batch.lastSeq) }
        }
    }

    /**
     * Once all changes of another phone have arrived ([MergeRepository.finish]). A phone with viewing only then follows
     * the deletions, which the others ask about.
     */
    suspend fun finish() {
        merge.finish()
        if (isViewer()) deletions.followAll()
    }

    /** A sync with [peerId] ended well. */
    suspend fun synced(peerId: String) = updatePeer(peerId) { it.copy(lastSyncAt = now()) }

    /** The photos and videos this phone has a live row for but not the file. */
    suspend fun missingMedia(): List<MediaAssetEntity> {
        val assets = database.mediaAssetDao().findAll()
        return withContext(Dispatchers.IO) { assets.filter { media.find(it.sha256) == null } }
    }

    /** The file with [sha256], if a live asset here has it; nothing else is given out, and a viewer gives none. */
    suspend fun fileToSend(sha256: String): File? {
        if (isViewer()) return null
        val asset = database.mediaAssetDao().findById(FixedIds.mediaAsset(sha256)) ?: return null
        if (asset.sync.deletedAt != null || asset.sha256 != sha256) return null
        return withContext(Dispatchers.IO) { media.find(sha256) }
    }

    /** An empty file to receive into, beside the originals. */
    fun newTemporary(): File = media.newTemporary()

    /** Makes the [complete] file, whose hash the caller has verified, the original of [asset]. */
    fun store(complete: File, asset: MediaAssetEntity) {
        media.store(complete, asset.sha256, asset.mimeType)
        arrivals.arrived(asset.sha256)
    }

    private suspend fun updatePeer(peerId: String, change: (SyncPeerEntity) -> SyncPeerEntity) {
        database.withTransaction {
            val dao = database.syncPeerDao()
            dao.save(change(dao.findById(peerId) ?: SyncPeerEntity(peerId)))
        }
    }
}
