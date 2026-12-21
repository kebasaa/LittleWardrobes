package io.github.kebasaa.littlewardrobes.ui.sync.pairing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.sync.pairing.NoLocalNetworkException
import io.github.kebasaa.littlewardrobes.data.sync.pairing.Pairing
import io.github.kebasaa.littlewardrobes.data.sync.pairing.PairingProblem
import io.github.kebasaa.littlewardrobes.data.sync.pairing.PairingResult
import io.github.kebasaa.littlewardrobes.data.sync.pairing.QrCodes
import io.github.kebasaa.littlewardrobes.data.sync.pairing.QrMatrix
import java.io.IOException
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the screen "Add a phone" shows. */
sealed interface InviteState {
    data object Starting : InviteState

    /** Not in a Wi-Fi network. */
    data object NoNetwork : InviteState

    data object CannotStart : InviteState

    /** The code, until another phone has used it or [secondsLeft] are over. */
    data class Showing(val qr: QrMatrix, val expiresAt: Instant, val secondsLeft: Long) : InviteState

    data class Paired(val name: String) : InviteState

    data class Ended(val problem: PairingProblem) : InviteState
}

/** Shows a pairing code and waits for the other phone (work_plan.md B8 "Pairing"). */
class InviteViewModel(
    private val pairing: Pairing,
    private val clock: () -> Instant = Instant::now,
) : ViewModel() {
    private val mutableState = MutableStateFlow<InviteState>(InviteState.Starting)
    val state: StateFlow<InviteState> = mutableState.asStateFlow()

    private var invitation: Pairing.Invitation? = null
    private var job: Job? = null

    init {
        start()
    }

    /** Opens a new window with a new code; the one before is closed. */
    fun start() {
        invitation?.cancel()
        job?.cancel()
        job = viewModelScope.launch {
            mutableState.value = InviteState.Starting
            val opened = try {
                pairing.invite()
            } catch (e: NoLocalNetworkException) {
                mutableState.value = InviteState.NoNetwork
                return@launch
            } catch (e: IOException) {
                mutableState.value = InviteState.CannotStart
                return@launch
            }
            invitation = opened
            val qr = withContext(Dispatchers.Default) { QrCodes.encode(opened.code.text()) }
            mutableState.value = InviteState.Showing(qr, opened.expiresAt, secondsUntil(opened.expiresAt))
            val countdown = launch {
                while (true) {
                    delay(TICK_MILLIS)
                    mutableState.update { shown ->
                        if (shown is InviteState.Showing) shown.copy(secondsLeft = secondsUntil(shown.expiresAt)) else shown
                    }
                }
            }
            val result = opened.awaitJoiner()
            countdown.cancel()
            invitation = null
            mutableState.value = when (result) {
                is PairingResult.Paired -> InviteState.Paired(result.device.name)
                is PairingResult.Failed -> InviteState.Ended(result.problem)
            }
        }
    }

    /** Closes the window: the code no longer works. */
    fun cancel() {
        invitation?.cancel()
    }

    override fun onCleared() {
        invitation?.cancel()
    }

    private fun secondsUntil(time: Instant): Long = Duration.between(clock(), time).seconds.coerceAtLeast(0)

    companion object {
        private const val TICK_MILLIS = 1_000L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LittleWardrobesApp
                InviteViewModel(app.container.pairing)
            }
        }
    }
}
