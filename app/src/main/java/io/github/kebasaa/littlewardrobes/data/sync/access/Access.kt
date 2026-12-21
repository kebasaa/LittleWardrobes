package io.github.kebasaa.littlewardrobes.data.sync.access

import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.DeviceEntity
import io.github.kebasaa.littlewardrobes.data.db.DeviceRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * What this phone may do in the household (SYNC-15, work_plan.md B8 "Trust"): everything, or viewing only. This is
 * the one place the app asks. The screens read it through `LocalCanChange` (`ui/common/Access.kt`), and the sync
 * through [isViewer]. The role is in this phone's own `Device` row, as a phone with full access set it; a phone
 * that was never paired has full access.
 *
 * Viewing only is not only a matter of the screens: a viewer sends nothing but its own name
 * (`SyncData.changesFor`), and the other phones take nothing else from it (`MergeRepository`).
 *
 * @param deviceId this phone's device ID.
 */
class Access(private val database: AppDatabase, private val deviceId: () -> String) {
    /** This phone's role, as it changes. */
    val role: Flow<DeviceRole> = database.deviceDao().observeAll()
        .map { rows -> roleOf(rows.firstOrNull { it.id == deviceId() }) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)

    /** Whether the parents can add, change or delete anything on this phone. */
    val canChange: Flow<Boolean> = role.map { it == DeviceRole.FULL }.distinctUntilChanged()

    suspend fun role(): DeviceRole = roleOf(database.deviceDao().findById(deviceId()))

    suspend fun isViewer(): Boolean = role() == DeviceRole.VIEWER

    private fun roleOf(row: DeviceEntity?): DeviceRole =
        row?.takeIf { it.sync.deletedAt == null }?.role ?: DeviceRole.FULL
}
