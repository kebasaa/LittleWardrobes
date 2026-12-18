package io.github.kebasaa.littlewardrobes.ui.prediction

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.repo.InventoryRepository
import io.github.kebasaa.littlewardrobes.data.repo.SizeRepository
import io.github.kebasaa.littlewardrobes.data.repo.SizeStatus
import io.github.kebasaa.littlewardrobes.data.repo.count
import io.github.kebasaa.littlewardrobes.domain.prediction.shortfallsIn
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.inventory.launchChange
import java.time.LocalDate
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the wardrobe says about the size of a child. */
data class SizeStatusState(
    /** The day for which [status] was calculated. */
    val today: LocalDate,
    /** Null if there is nothing to say: for an expected baby. */
    val status: SizeStatus?,
    /** How many pieces of clothing are still needed in the size in use now (PRED-04). */
    val neededNow: Int = 0,
    /** The same for the next size. */
    val neededNext: Int = 0,
    val question: OutgrownQuestion? = null,
)

/** Something that was just changed and can be undone. Not a data class: each change is announced on its own. */
class SizeChange(val message: Message, val undo: suspend () -> Unit) {
    sealed interface Message {
        data class SetByYou(val size: SizeSlot) : Message
        data object EstimateAgain : Message
        data class Moved(val to: SizeSlot) : Message
        data class Removed(val size: SizeSlot) : Message
    }
}

/**
 * The status card of the wardrobe, the size "set by you" and the question about an outgrown size (PRED-02 to
 * PRED-07).
 *
 * The question is chosen when the wardrobe is opened, so that it never appears under the finger of a parent who
 * is counting. After an answer there is no other one on the same day.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SizeStatusViewModel(
    private val childId: String,
    private val sizes: SizeRepository,
    private val inventory: InventoryRepository,
    private val slots: Deferred<SizeSlots>,
    private val today: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {
    /** The day on which the wardrobe was opened; null until then. */
    private val day = MutableStateFlow<LocalDate?>(null)

    /** The size to ask about. */
    private val asking = MutableStateFlow<String?>(null)

    private var answeredOn: LocalDate? = null
    private var opening: Job? = null

    /** Null until the wardrobe has been opened and everything has been read. */
    val state: StateFlow<SizeStatusState?> = combine(
        day.filterNotNull().flatMapLatest { day -> sizes.status(childId, day).map { day to it } },
        inventory.lines(childId, InventoryKind.CLOTHING),
        asking,
    ) { (day, status), lines, askAbout ->
        val counts = lines.map { it.count }
        fun needed(size: SizeSlot?): Int = size?.let { shortfallsIn(it.key, counts) }.orEmpty().sumOf { it.missing }
        SizeStatusState(
            today = day,
            status = status,
            neededNow = needed(status?.current),
            neededNext = needed(status?.next),
            question = if (status == null || askAbout == null) {
                null
            } else {
                slots.await()[askAbout]?.let { questionAbout(it, status, counts) }
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    /** What can still be undone; null after that or after a while. */
    var change: SizeChange? by mutableStateOf(null)
        private set

    /** The wardrobe is shown, for the first time or again. */
    fun onOpened() {
        val now = today()
        opening?.cancel()
        opening = viewModelScope.launch {
            asking.value = if (answeredOn == now) null else sizeToAskAbout(now)
            day.value = now
        }
    }

    private suspend fun sizeToAskAbout(now: LocalDate): String? {
        val status = sizes.status(childId, now).first() ?: return null
        val counts = inventory.lines(childId, InventoryKind.CLOTHING).first().map { it.count }
        return outgrownQuestion(slots.await(), status, counts, sizes.answered(childId).first())?.size?.key
    }

    /**
     * The parents set the size in use now (PRED-06).
     *
     * @param onChanged the current size has changed, also by undoing this.
     */
    fun setSize(size: SizeSlot, onChanged: () -> Unit) = launchChange {
        val done = sizes.setOverride(childId, size.key, today())
        if (done != null) {
            announce(SizeChange.Message.SetByYou(size)) {
                sizes.undo(done)
                onChanged()
            }
        }
        onChanged()
    }

    /** The estimate counts again. For [onChanged] see [setSize]. */
    fun useEstimate(onChanged: () -> Unit) = launchChange {
        val done = sizes.removeOverride(childId)
        if (done != null) {
            announce(SizeChange.Message.EstimateAgain) {
                sizes.undo(done)
                onChanged()
            }
        }
        onChanged()
    }

    /** The only way in which a question changes the wardrobe. */
    fun answerYes(question: OutgrownQuestion) {
        if (!stopAsking(question)) return
        val from = question.size
        launchChange {
            val done = if (question.isAboutMoving) {
                sizes.moveStillNeeded(childId, from.key, question.current.key)
            } else {
                sizes.removeSize(childId, from.key)
            }
            sizes.setAnswered(childId, from.key, true)
            val message = if (question.isAboutMoving) {
                SizeChange.Message.Moved(question.current)
            } else {
                SizeChange.Message.Removed(from)
            }
            announce(message) {
                sizes.undo(done)
                sizes.setAnswered(childId, from.key, false)
                answeredOn = null
                asking.value = from.key
            }
        }
    }

    /** Changes nothing, and does not ask about this size again on this phone. */
    fun answerNo(question: OutgrownQuestion) {
        if (!stopAsking(question)) return
        launchChange { sizes.setAnswered(childId, question.size.key, true) }
    }

    /** False for the second of two quick taps. */
    private fun stopAsking(question: OutgrownQuestion): Boolean {
        if (asking.value != question.size.key) return false
        opening?.cancel()
        asking.value = null
        answeredOn = today()
        return true
    }

    private fun announce(message: SizeChange.Message, undo: suspend () -> Unit) {
        change = SizeChange(message, undo)
    }

    fun undo(what: SizeChange) {
        forget(what)
        launchChange { what.undo() }
    }

    fun forget(what: SizeChange) {
        if (change === what) change = null
    }

    companion object {
        fun factory(childId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                SizeStatusViewModel(childId, container.sizeStatus, container.inventory, container.sizeSlots)
            }
        }
    }
}
