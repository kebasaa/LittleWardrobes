package io.github.kebasaa.littlewardrobes.ui.sync.pairing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.sync.pairing.Pairing
import io.github.kebasaa.littlewardrobes.data.sync.pairing.PairingCode
import io.github.kebasaa.littlewardrobes.data.sync.pairing.PairingProblem
import io.github.kebasaa.littlewardrobes.data.sync.pairing.PairingResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the screen "Join a household" shows. */
sealed interface JoinState {
    /** @property sawOtherCode the camera saw a QR code that is not one for pairing. */
    data class Scanning(val sawOtherCode: Boolean = false) : JoinState

    /** This phone has records of its own: join only if the user agrees. */
    data class Confirming(val code: PairingCode) : JoinState

    /** The code is for viewing only, and this phone has records of its own: it cannot join so (SYNC-15). */
    data object HasRecords : JoinState

    data object Joining : JoinState

    data class Paired(val name: String) : JoinState

    data class Failed(val problem: PairingProblem) : JoinState
}

/** Scans the code of another phone and joins its household (work_plan.md B8 "Pairing"). */
class JoinViewModel(private val pairing: Pairing) : ViewModel() {
    private val mutableState = MutableStateFlow<JoinState>(JoinState.Scanning())
    val state: StateFlow<JoinState> = mutableState.asStateFlow()

    private var job: Job? = null

    /** A QR code that the camera has read. The same one comes many times: only the first one counts. */
    fun onScanned(text: String) {
        if (mutableState.value !is JoinState.Scanning || job?.isActive == true) return
        val code = PairingCode.parse(text)
        when {
            code != null -> job = viewModelScope.launch {
                val refusal = pairing.refusalOf(code)
                when {
                    refusal == PairingProblem.VIEWER_HAS_RECORDS -> mutableState.value = JoinState.HasRecords
                    refusal != null -> mutableState.value = JoinState.Failed(refusal)
                    pairing.needsConfirmation(code) -> mutableState.value = JoinState.Confirming(code)
                    else -> join(code)
                }
            }
            PairingCode.isNewerVersion(text) -> mutableState.value = JoinState.Failed(PairingProblem.VERSION)
            else -> mutableState.value = JoinState.Scanning(sawOtherCode = true)
        }
    }

    /** Joins the household of the code that was [JoinState.Confirming]. */
    fun confirm() {
        val code = (mutableState.value as? JoinState.Confirming)?.code ?: return
        job = viewModelScope.launch { join(code) }
    }

    /** Back to the camera; a pairing that is going on is stopped. */
    fun scanAgain() {
        job?.cancel()
        job = null
        mutableState.value = JoinState.Scanning()
    }

    private suspend fun join(code: PairingCode) {
        mutableState.value = JoinState.Joining
        mutableState.value = when (val result = pairing.join(code)) {
            is PairingResult.Paired -> JoinState.Paired(result.device.name)
            is PairingResult.Failed -> JoinState.Failed(result.problem)
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LittleWardrobesApp
                JoinViewModel(app.container.pairing)
            }
        }
    }
}
