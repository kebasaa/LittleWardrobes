package io.github.kebasaa.littlewardrobes.ui.transfer.suggestions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.HandDownOffer
import io.github.kebasaa.littlewardrobes.data.repo.HandDownRepository
import io.github.kebasaa.littlewardrobes.domain.transfer.suggestions.HandDown
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal data class HandDownState(
    /** The one suggestion to show; null if there is none. */
    val offer: HandDownOffer?,
    /** Tell children without a name apart, for the labels. */
    val numbers: Map<String, Int>,
    /** The colours of the children (`Profile.colorNumber`). */
    val colorNumbers: Map<String, Int> = emptyMap(),
    /** Of the older child in [offer]. */
    val picture: MediaAssetEntity? = null,
)

/**
 * The suggestion in the wardrobe of a younger child (XFER-08), one at a time. Like the question about an
 * outgrown size (`SizeStatusViewModel`), it is chosen when the wardrobe is opened, so that it never appears
 * under the finger of a parent who is counting, and after an answer there is no other one on the same day.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class HandDownViewModel(
    private val childId: String,
    private val handDowns: HandDownRepository,
    children: ChildRepository,
    private val today: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {
    /** The day on which the wardrobe was opened; null until then. */
    private val day = MutableStateFlow<LocalDate?>(null)

    private val shown = MutableStateFlow<HandDown?>(null)

    private var answeredOn: LocalDate? = null
    private var accepted: HandDown? = null
    private var opening: Job? = null

    /** Null until the wardrobe has been opened and everything has been read. */
    val state: StateFlow<HandDownState?> = combine(
        day.filterNotNull().flatMapLatest { handDowns.offers(childId, it) },
        children.numbers,
        children.colorNumbers,
        shown,
    ) { offers, numbers, colorNumbers, shown ->
        // Gone as well if the clothes are, for example after a move on the other parent's phone.
        HandDownState(offers.firstOrNull { it.handDown == shown }, numbers, colorNumbers)
    }.flatMapLatest { state ->
        val offer = state.offer ?: return@flatMapLatest flowOf(state)
        children.picture(offer.from.id).map { state.copy(picture = it) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    /** The wardrobe is shown, for the first time or again. */
    fun onOpened() {
        val now = today()
        opening?.cancel()
        opening = viewModelScope.launch {
            shown.value = choose(now)
            day.value = now
        }
    }

    private suspend fun choose(now: LocalDate): HandDown? {
        if (answeredOn == now) return null
        val offers = handDowns.offers(childId, now).first().map { it.handDown }
        val before = accepted
        accepted = null
        if (before != null && before !in offers) {
            // The parents are back and have copied or moved the clothes: that was the answer.
            answeredOn = now
            return null
        }
        return offers.firstOrNull()
    }

    /** Another question is shown in the wardrobe. The suggestion waits until the wardrobe is opened again. */
    fun giveWay() {
        shown.value = null
    }

    /** The parents look at the clothes. Nothing has changed yet, so the suggestion stays until they have. */
    fun accept(offer: HandDownOffer) {
        accepted = offer.handDown
    }

    fun postpone(offer: HandDownOffer) = answer(offer) { handDowns.postpone(it, today()) }

    /** Not again for these two children and this size, on this phone. */
    fun dismiss(offer: HandDownOffer) = answer(offer) { handDowns.dismiss(it) }

    private fun answer(offer: HandDownOffer, save: suspend (HandDown) -> Unit) {
        // The second of two quick taps.
        if (shown.value != offer.handDown) return
        opening?.cancel()
        shown.value = null
        answeredOn = today()
        launchChange { save(offer.handDown) }
    }

    companion object {
        fun factory(childId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                HandDownViewModel(childId, container.handDowns, container.children)
            }
        }
    }
}
