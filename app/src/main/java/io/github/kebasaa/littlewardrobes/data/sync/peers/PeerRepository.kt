package io.github.kebasaa.littlewardrobes.data.sync.peers

import androidx.room.withTransaction
import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.DeviceEntity
import io.github.kebasaa.littlewardrobes.data.db.DeviceRole
import io.github.kebasaa.littlewardrobes.data.db.SyncPeerEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.merge.ChangeBatch
import io.github.kebasaa.littlewardrobes.data.merge.MergeRepository
import io.github.kebasaa.littlewardrobes.data.merge.SentRow
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncStore
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.data.sync.identity.Fingerprints
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** A phone of the household (a live `Device` row). Its [id] is the fingerprint of its certificate. */
data class PairedDevice(
    val id: String,
    val name: String,
    val fingerprint: String,
    val pairedAt: Instant,
    /** When the trust was withdrawn; null while it is paired. */
    val revokedAt: Instant? = null,
    /** Full access or viewing only (SYNC-15). */
    val role: DeviceRole = DeviceRole.FULL,
)

/**
 * The phones of the household (SYNC-04, SYNC-06; work_plan.md B8 "Pairing"): who is paired, renaming, and
 * removing one from the household.
 *
 * `Device` is synced, so its rows are the household's list: a phone paired with one of them is known to all after
 * the next sync, and so is a phone that was removed. Removing sets `revokedAt`; the row stays. `SyncPeer` holds
 * what only this phone knows of another one (its last address, the last sync); discovery (WP-9.3) changes only
 * its `lastSeenAddress`, so every save here keeps the other fields. Pairing leaves the address to discovery: the
 * ports of a pairing are not the ones that sync listens on.
 *
 * Pairing itself is in `data/sync/pairing`; it stores what the other phone sent through [joinHousehold] and
 * [acceptPeer], with the merge engine, so both phones end up with the same rows and no conflict.
 *
 * @param localDeviceId this phone's device ID (`DeviceIdentity.deviceId`).
 */
class PeerRepository(
    private val database: AppDatabase,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
    private val syncStore: SyncStore,
    private val merge: MergeRepository,
    private val localDeviceId: () -> String,
    private val now: () -> Instant = Instant::now,
) {
    private val devices = database.deviceDao()
    private val syncPeers = database.syncPeerDao()
    private val paired = MutableSharedFlow<String>(extraBufferCapacity = PAIRED_BUFFER)

    /** The other phones that are paired and not removed: sync trusts them, pinned by [PairedDevice.fingerprint]. */
    val trusted: Flow<List<PairedDevice>> = devices.observeAll()
        .map { rows ->
            val self = localDeviceId()
            rows.filter { it.revokedAt == null && it.id != self }.map { it.toPaired() }
        }
        .flowOn(Dispatchers.IO)

    /** This phone's own row, null until it has been paired (or named). */
    val thisDevice: Flow<PairedDevice?> = devices.observeAll()
        .map { rows ->
            val self = localDeviceId()
            rows.firstOrNull { it.id == self }?.toPaired()
        }
        .flowOn(Dispatchers.IO)

    /**
     * The ID of each phone as soon as a pairing with it has finished, on either side. The first sync with it is
     * due then: its `SyncPeer` has never synced (`lastSyncAt` null), so everything is sent both ways (WP-9.4).
     */
    val newlyPaired: SharedFlow<String> = paired.asSharedFlow()

    private val pairedNow: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Whether the phone [id] was paired with this one since the app started, and not only heard of from another. */
    fun pairedHere(id: String): Boolean = id in pairedNow

    /** The row of [id] as the household has it, also a removed phone; null if there is none. */
    suspend fun find(id: String): PairedDevice? = devices.findById(id)?.takeIf { it.sync.deletedAt == null }?.toPaired()

    /**
     * Gives the phone [id] another name. Returns false if there is no such phone or the name is blank, and on a
     * phone with viewing only, which names only itself.
     */
    suspend fun rename(id: String, name: String): Boolean {
        val clean = cleanName(name) ?: return false
        if (id != localDeviceId() && isViewer()) return false
        return writer.update(tables.devices, id) { it.copy(name = clean) } != null
    }

    /**
     * Gives the phone [id] full access or viewing only (SYNC-15). Only a phone with full access can, and not for
     * itself: a household keeps at least the phone that decides. Returns false if it did not change.
     *
     * `roleSetAt` is what the phones go by (`MergeRepository`): it is made later than the one before, also if this
     * phone's clock is behind the one of the phone that set it.
     *
     * With full access, what the phone recorded before it had viewing only counts too: it was refused then, so its
     * changes are read again from the start (`MergeRepository` does the same on the other phones).
     */
    suspend fun setRole(id: String, role: DeviceRole): Boolean {
        if (id == localDeviceId()) return false
        return writer.transaction {
            val row = devices.findById(id)
            if (isViewer() || row == null || row.sync.deletedAt != null || row.revokedAt != null || row.role == role) {
                false
            } else {
                writer.update(tables.devices, id) { it.copy(role = role, roleSetAt = laterThan(it.roleSetAt)) }
                if (role == DeviceRole.FULL) syncPeers.readAgain(id)
                true
            }
        }
    }

    /** Whether this phone has viewing only. */
    suspend fun isViewer(): Boolean {
        val own = devices.findById(localDeviceId()) ?: return false
        return own.sync.deletedAt == null && own.role == DeviceRole.VIEWER
    }

    /**
     * Names this phone in the household's list, which makes its row if it has none yet. Returns false if the name
     * is blank.
     */
    suspend fun renameThisDevice(name: String): Boolean {
        val clean = cleanName(name) ?: return false
        writer.transaction {
            ensureOwnRow(clean)
            writer.update(tables.devices, localDeviceId()) { it.copy(name = clean) }
        }
        return true
    }

    /**
     * Removes the phone [id] from the household (SYNC-06): from now on no phone of the household syncs with it,
     * once they have heard of it. Its row stays, and so does everything it brought. Returns false for this phone
     * itself, if [id] is unknown or removed already, and on a phone with viewing only.
     */
    suspend fun revoke(id: String): Boolean {
        if (id == localDeviceId() || isViewer()) return false
        return writer.transaction {
            val row = devices.findById(id)
            if (row == null || row.sync.deletedAt != null || row.revokedAt != null) {
                false
            } else {
                writer.update(tables.devices, id) { it.copy(revokedAt = now()) } != null
            }
        }
    }

    // For data/sync/pairing.

    /** The ID of this phone's household, made now if this phone has none yet. */
    internal suspend fun householdId(): String = syncStore.householdId()

    /**
     * Whether this phone has records of its own: anything but its household and the phones. A phone with them
     * cannot join with viewing only (SYNC-15): they would stay on it and reach no one.
     */
    internal suspend fun hasOwnRecords(): Boolean = withContext(Dispatchers.IO) {
        tables.all.map { it.name }.filter { it != Tables.HOUSEHOLD && it != Tables.DEVICE }.any { table ->
            database.query("SELECT EXISTS(SELECT 1 FROM `$table` WHERE deletedAt IS NULL)", null).use { rows ->
                rows.moveToFirst() && rows.getInt(0) == 1
            }
        }
    }

    /** Whether this phone has a household of its own that is not [householdId]: then its records join another one. */
    internal suspend fun isInOtherHousehold(householdId: String): Boolean {
        val current = database.householdDao().findCurrent()
        return current != null && current.id != householdId
    }

    /**
     * The rows that an inviting phone hands over: its household and its own `Device` row, which is made here if
     * needed and is paired again if it was removed.
     */
    internal suspend fun inviterRows(name: String): List<SentRow> = database.withTransaction {
        val own = ensureOwnRow(name)
        val household = requireNotNull(database.householdDao().findCurrent()) { "No household" }
        listOf(
            SentRow(Tables.HOUSEHOLD, tables.households.versionOf(household), emptySet()),
            SentRow(Tables.DEVICE, tables.devices.versionOf(own), emptySet()),
        )
    }

    /** The row that a joining phone hands over once it is in the household: its own `Device` row. */
    internal suspend fun joinerRows(name: String): List<SentRow> = database.withTransaction {
        listOf(SentRow(Tables.DEVICE, tables.devices.versionOf(ensureOwnRow(name)), emptySet()))
    }

    /**
     * The joining phone takes the household and the device of the inviting one ([rows] from [inviterRows]). If it
     * had a household of its own, that one is removed: its records stay and are shared with the household in the
     * first sync. The phones it was paired with there are not phones of the new household: they are removed
     * ([leaveOldPhones]). Throws [IllegalArgumentException] if [rows] are not what was expected.
     */
    internal suspend fun joinHousehold(rows: List<SentRow>, householdId: String, deviceId: String): PairedDevice {
        val household = rows.singleOrNull { it.table == Tables.HOUSEHOLD }
        val device = rows.singleOrNull { it.table == Tables.DEVICE }
        require(household != null && device != null && rows.size == 2) { "Expected a household and a device" }
        require(household.row.id == householdId && household.row.deletedAt == null) { "Another household" }
        tables.households.rowOf(household.row)
        require(device.row.id == deviceId) { "Another device" }
        return database.withTransaction {
            val current = database.householdDao().findCurrent()
            if (current?.id != householdId) {
                merge.apply(batchOf(household))
                // It may have been removed here before, if this phone was in the household once.
                writer.restore(tables.households, householdId)
                if (current != null) {
                    writer.remove(tables.households, current.id)
                    leaveOldPhones(current.id, inviter = deviceId)
                    moveRows(from = current.id, to = householdId)
                }
            }
            acceptPeer(listOf(device), deviceId)
        }
    }

    /**
     * Stores the `Device` row of a phone that has just been paired ([rows] from [inviterRows] or [joinerRows], with
     * the ID [deviceId] that its certificate has), and trusts it, also if it was removed before. Throws
     * [IllegalArgumentException] if [rows] are not that.
     *
     * @param role on the inviting phone, what the invitation gave (SYNC-15). Whatever role the joining phone's row
     *   says is not taken: the role is written here, by this phone. Null on the joining phone, which takes the row
     *   of the inviting one as it is.
     */
    internal suspend fun acceptPeer(rows: List<SentRow>, deviceId: String, role: DeviceRole? = null): PairedDevice {
        val sent = rows.singleOrNull { it.table == Tables.DEVICE }
        require(sent != null && rows.size == 1 && sent.row.id == deviceId) { "Expected the device $deviceId" }
        val entity = tables.devices.rowOf(sent.row)
        require(entity.certificateFingerprint == deviceId && Fingerprints.isFingerprint(deviceId)) { "Not a device" }
        require(deviceId != localDeviceId()) { "This phone itself" }
        return database.withTransaction {
            if (role == null) {
                merge.apply(batchOf(sent))
            } else {
                val here = devices.findById(deviceId)
                val ownRole = entity.copy(role = here?.role ?: DeviceRole.FULL, roleSetAt = here?.roleSetAt)
                merge.apply(batchOf(sent.copy(row = sent.row.copy(fields = tables.devices.versionOf(ownRole).fields))))
                writer.update(tables.devices, deviceId) { it.copy(role = role, roleSetAt = laterThan(it.roleSetAt)) }
                if (role == DeviceRole.FULL && here?.role == DeviceRole.VIEWER) syncPeers.readAgain(deviceId)
            }
            trust(deviceId)
            savePeer(deviceId)
            devices.findById(deviceId)!!.toPaired()
        }
    }

    /** The row of the phone [deviceId] as this one has stored it, for that phone itself to take ([takeOwnRow]). */
    internal suspend fun rowsOf(deviceId: String): List<SentRow> = database.withTransaction {
        listOfNotNull(
            devices.findById(deviceId)?.let { SentRow(Tables.DEVICE, tables.devices.versionOf(it), emptySet()) },
        )
    }

    /**
     * The joining phone takes its own row as the inviting one stored it ([rowsOf]), which has the role that the
     * invitation gave. Rows of any other phone are left out.
     */
    internal suspend fun takeOwnRow(rows: List<SentRow>) {
        val own = rows.filter { it.table == Tables.DEVICE && it.row.id == localDeviceId() }
        if (own.size == 1) merge.apply(batchOf(own.single()))
    }

    /**
     * The other phones of the household [old] that this phone leaves: removed from the list and from the trust, so
     * that their rows, which go to the new household with all others, make no phone there trust them. Pairing one
     * of them again brings it back ([trust]). Called inside a transaction.
     */
    private suspend fun leaveOldPhones(old: String, inviter: String) {
        val ids = database.query("SELECT id FROM Device WHERE householdId = ? AND deletedAt IS NULL", arrayOf(old))
            .use { rows -> buildList { while (rows.moveToNext()) add(rows.getString(0)) } }
        for (id in ids.filter { it != localDeviceId() && it != inviter }) {
            writer.update(tables.devices, id) { it.copy(revokedAt = it.revokedAt ?: now()) }
            writer.remove(tables.devices, id)
        }
    }

    /**
     * Puts the records of this phone into the household it joins. `householdId` is no field that phones merge
     * (each one gives what it receives its own household, `MergeRepository.apply`), so this is no change to
     * sync and not in `ChangeLog`. Called inside a transaction.
     */
    private fun moveRows(from: String, to: String) {
        val sql = database.openHelper.writableDatabase
        for (table in tables.all.map { it.name }.filter { it != Tables.HOUSEHOLD }) {
            sql.execSQL("UPDATE `$table` SET householdId = ? WHERE householdId = ?", arrayOf<Any?>(to, from))
        }
    }

    /** Tells [newlyPaired] that pairing with [deviceId] has finished. */
    internal fun notifyPaired(deviceId: String) {
        pairedNow += deviceId
        paired.tryEmit(deviceId)
    }

    /**
     * This phone's row, made with [name] if it has none, paired again if it was removed. Its name and the time it
     * was first paired stay as they are.
     */
    private suspend fun ensureOwnRow(name: String): DeviceEntity {
        val id = localDeviceId()
        if (devices.findById(id) == null) {
            writer.add(tables.devices, DeviceEntity(id, name, certificateFingerprint = id, pairedAt = now()))
        }
        trust(id)
        return devices.findById(id)!!
    }

    /**
     * The row of [id] live and not revoked. A phone counts as paired if it was paired after it was removed
     * (`MergeRepository`), so the new date of pairing is later than the removal, also if this phone's clock is behind
     * the one of the phone that removed it.
     */
    private suspend fun trust(id: String) {
        val row = devices.findById(id) ?: return
        if (row.sync.deletedAt != null) writer.restore(tables.devices, id)
        val removed = row.revokedAt ?: return
        val paired = maxOf(now(), removed.plusMillis(1))
        writer.update(tables.devices, id) { it.copy(revokedAt = null, pairedAt = paired) }
    }

    /** Now, or just after [before] if this phone's clock is behind it. */
    private fun laterThan(before: Instant?): Instant = before?.let { maxOf(now(), it.plusMillis(1)) } ?: now()

    /** A `SyncPeer` for [deviceId]; one that is there already is kept as it is. */
    private suspend fun savePeer(deviceId: String) {
        if (syncPeers.findById(deviceId) == null) syncPeers.save(SyncPeerEntity(deviceId))
    }

    private fun batchOf(row: SentRow) = ChangeBatch(listOf(row), erased = emptyList(), lastSeq = 0, isLast = false)

    private fun DeviceEntity.toPaired() = PairedDevice(id, name, certificateFingerprint, pairedAt, revokedAt, role)

    companion object {
        /** Longer names are cut. */
        const val MAX_NAME_LENGTH = 60

        private const val PAIRED_BUFFER = 8

        /** [name] as stored: trimmed and at most [MAX_NAME_LENGTH] long; null if it is blank. */
        fun cleanName(name: String): String? = name.trim().take(MAX_NAME_LENGTH).trim().ifEmpty { null }
    }
}
