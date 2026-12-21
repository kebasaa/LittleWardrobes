package io.github.kebasaa.littlewardrobes.ui.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.DeviceRole
import io.github.kebasaa.littlewardrobes.data.sync.pairing.DeviceNames
import io.github.kebasaa.littlewardrobes.data.sync.peers.PairedDevice
import io.github.kebasaa.littlewardrobes.data.sync.peers.PeerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What the Household screen shows.
 *
 * @property thisPhone the name of this phone in the household's list.
 * @property others the other phones that are paired.
 * @property replaced the entry of the phone that this one was before a restore, while it is still paired.
 * @property thisRole what this phone may do (SYNC-15).
 */
data class HouseholdUi(
    val thisPhone: String,
    val others: List<PairedDevice>,
    val replaced: PairedDevice?,
    val thisRole: DeviceRole = DeviceRole.FULL,
)

/** The phones of the household (SYNC-04, SYNC-06). */
class HouseholdViewModel(
    private val peers: PeerRepository,
    replacedDeviceId: () -> String?,
    defaultName: () -> String,
) : ViewModel() {
    /** Null until it has been read. */
    val ui: StateFlow<HouseholdUi?> = combine(
        peers.thisDevice,
        peers.trusted,
        flow { emit(replacedDeviceId()) },
    ) { me, others, replacedId ->
        HouseholdUi(
            thisPhone = me?.name ?: defaultName(),
            others = others,
            replaced = others.firstOrNull { it.id == replacedId },
            thisRole = me?.role ?: DeviceRole.FULL,
        )
    }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MILLIS), initialValue = null)

    fun rename(id: String, name: String) {
        viewModelScope.launch { peers.rename(id, name) }
    }

    fun renameThisPhone(name: String) {
        viewModelScope.launch { peers.renameThisDevice(name) }
    }

    fun remove(id: String) {
        viewModelScope.launch { peers.revoke(id) }
    }

    /** Full access or viewing only for the phone [id] (SYNC-15). */
    fun setRole(id: String, role: DeviceRole) {
        viewModelScope.launch { peers.setRole(id, role) }
    }

    companion object {
        private const val STOP_MILLIS = 5_000L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LittleWardrobesApp
                HouseholdViewModel(
                    peers = app.container.peers,
                    replacedDeviceId = app.container.deviceIdentity::replacedDeviceId,
                    defaultName = { DeviceNames.of(app) },
                )
            }
        }
    }
}
