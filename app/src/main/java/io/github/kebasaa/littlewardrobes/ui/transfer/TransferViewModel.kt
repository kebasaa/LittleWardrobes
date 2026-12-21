package io.github.kebasaa.littlewardrobes.ui.transfer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.db.TransferMode
import io.github.kebasaa.littlewardrobes.data.repo.ChildProfile
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.CompletedTransfer
import io.github.kebasaa.littlewardrobes.data.repo.HandDownRepository
import io.github.kebasaa.littlewardrobes.data.repo.InventoryRepository
import io.github.kebasaa.littlewardrobes.data.repo.TransferRepository
import io.github.kebasaa.littlewardrobes.domain.transfer.LineFilter
import io.github.kebasaa.littlewardrobes.domain.transfer.TransferPlan
import io.github.kebasaa.littlewardrobes.domain.transfer.planTransfer
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.sizes.InventorySize
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import io.github.kebasaa.littlewardrobes.ui.inventory.TransferRoute
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

/** What to take, then to whom and whether to copy or move it, then a look at the result. */
internal enum class TransferStep { SELECT, CHOOSE, PREVIEW }

internal data class TransferState(
    /** Whose inventory it is taken from. */
    val child: ChildEntity,
    /** Tells children without a name apart, for the label; null if that is not needed. */
    val childNumber: Int?,
    val slots: SizeSlots,
    val tree: SelectionTree,
    /** The IDs of the selected lines, all of them in [tree]. */
    val selected: Set<String>,
    /** The open sizes and essentials categories of the selection, by the key of their row. */
    val open: Set<String>,
    val receivers: List<ChildProfile>,
    /** One of [receivers]. If there is only one, that one. */
    val receiver: ChildProfile?,
    val mode: TransferMode?,
    val step: TransferStep,
    /** Of lines with neutral and other pieces, only the neutral ones are taken (XFER-08). */
    val neutralOnly: Boolean,
    /** Set in [TransferStep.PREVIEW]. */
    val preview: TransferPreview? = null,
    val shoeSizes: ShoeSizes = ShoeSizes.NONE,
) {
    /** A clothing size or a shoe size; null for a key that only a newer version knows. */
    fun sizeOf(key: String): InventorySize? = slots[key] ?: shoeSizes[key]
}

/** @param source the lines of the selection by their ID, for their names and pictures. */
internal data class TransferPreview(
    val plan: TransferPlan,
    val source: Map<String, InventoryLineDetails>,
)

/** What was done, with the way back. */
internal data class Finished(
    val transfer: CompletedTransfer,
    val receiver: ChildProfile,
    val isUndone: Boolean = false,
    /** See `TransferRepository.undo`. */
    val leftAlone: Int = 0,
)

/** Copying or moving from one child to another, starting with the selection in [route]. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class TransferViewModel(
    private val route: TransferRoute,
    private val savedState: SavedStateHandle,
    private val transfers: TransferRepository,
    private val handDowns: HandDownRepository,
    inventory: InventoryRepository,
    children: ChildRepository,
    slots: Deferred<SizeSlots>,
    shoeSizes: Deferred<ShoeSizes>,
) : ViewModel() {

    /** What the button that opened the screen stands for. */
    private val filter =
        LineFilter(route.sizeKey, route.season?.let(Season::valueOf), route.categoryId, route.lineId)

    private data class Source(
        val child: ChildEntity,
        val childNumber: Int?,
        val slots: SizeSlots,
        val shoeSizes: ShoeSizes,
        val tree: SelectionTree,
        val receivers: List<ChildProfile>,
    )

    /** What the parents chose so far; null while they have not touched it. */
    private data class Choices(
        val selected: List<String>?,
        val open: List<String>?,
        val receiverId: String?,
        val mode: TransferMode?,
        val step: TransferStep,
    )

    private val source: Flow<Source> = combine(
        children.child(route.fromChildId).filterNotNull(),
        children.numbers,
        combine(
            inventory.lines(route.fromChildId, InventoryKind.CLOTHING),
            inventory.lines(route.fromChildId, InventoryKind.ESSENTIAL),
            inventory.lines(route.fromChildId, InventoryKind.SHOES),
        ) { clothing, essentials, shoes -> Triple(clothing, essentials, shoes) },
        transfers.receivers(route.fromChildId),
    ) { child, numbers, (clothing, essentials, shoes), receivers ->
        val allSlots = slots.await()
        val allShoeSizes = shoeSizes.await()
        Source(
            child = child,
            childNumber = numbers[child.id],
            slots = allSlots,
            shoeSizes = allShoeSizes,
            tree = selectionTree(allSlots, clothing, essentials, allShoeSizes, shoes),
            receivers = receivers,
        )
    }

    private val choices: Flow<Choices> = combine(
        savedState.getStateFlow<ArrayList<String>?>(SELECTED, null),
        savedState.getStateFlow<ArrayList<String>?>(OPEN, null),
        savedState.getStateFlow<String?>(RECEIVER, null),
        savedState.getStateFlow<TransferMode?>(MODE, null),
        savedState.getStateFlow(STEP, TransferStep.SELECT),
    ) { selected, open, receiverId, mode, step -> Choices(selected, open, receiverId, mode, step) }

    /** Null until everything has been read. Always up to date, the preview too. */
    val state: StateFlow<TransferState?> = combine(source, choices) { source, choices -> stateOf(source, choices) }
        .flatMapLatest { state -> withPreview(state) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    /** The state from the moment the parents confirm until it is done. The screen shows this one then. */
    var confirmed: TransferState? by mutableStateOf(null)
        private set

    var finished: Finished? by mutableStateOf(null)
        private set

    private var isUndoing = false

    private fun stateOf(source: Source, choices: Choices): TransferState {
        val lines = source.tree.lines
        val atStart = lines
            .filter { filter.matches(it.line.id, it.line.sizeKey, it.line.season, it.categoryId) }
            .map { it.line.id }
            .filter { route.lineIds.isEmpty() || it in route.lineIds }
            .toSet()
        val ids = lines.map { it.line.id }.toSet()
        val selected = choices.selected?.filter { it in ids }?.toSet() ?: atStart
        val receiver = source.receivers.firstOrNull { it.child.id == (choices.receiverId ?: route.toChildId) }
            ?: source.receivers.singleOrNull()
        return TransferState(
            child = source.child,
            childNumber = source.childNumber,
            slots = source.slots,
            shoeSizes = source.shoeSizes,
            tree = source.tree,
            selected = selected,
            open = choices.open?.toSet() ?: source.tree.openAtStart(filter, atStart, route.neutralOnly),
            receivers = source.receivers,
            receiver = receiver,
            mode = choices.mode,
            // Something can be gone meanwhile, by a change on the other parent's phone.
            step = when {
                selected.isEmpty() -> TransferStep.SELECT
                receiver == null || choices.mode == null -> minOf(choices.step, TransferStep.CHOOSE)
                else -> choices.step
            },
            neutralOnly = route.neutralOnly,
        )
    }

    private fun withPreview(state: TransferState): Flow<TransferState> {
        val receiver = state.receiver
        if (state.step != TransferStep.PREVIEW || receiver == null) return flowOf(state)
        val lines = state.tree.lines.associateBy { it.line.id }
        return combine(
            transfers.wardrobe(route.fromChildId),
            transfers.wardrobe(receiver.child.id),
        ) { source, target ->
            val plan = planTransfer(source, state.selected, target, route.neutralOnly)
            state.copy(preview = TransferPreview(plan, lines))
        }
    }

    /** Adds the lines with these IDs to the selection, or takes them away. */
    fun select(lineIds: List<String>, isSelected: Boolean) {
        // Not from the state, which is a moment behind after the first of two quick taps.
        val before = savedState.get<ArrayList<String>>(SELECTED)?.toSet() ?: state.value?.selected ?: return
        savedState[SELECTED] = ArrayList(if (isSelected) before + lineIds else before - lineIds.toSet())
    }

    /** Shows or hides what is in a size or an essentials category. */
    fun toggleOpen(rowKey: String) {
        val before = savedState.get<ArrayList<String>>(OPEN)?.toSet() ?: state.value?.open ?: return
        savedState[OPEN] = ArrayList(if (rowKey in before) before - rowKey else before + rowKey)
    }

    fun chooseReceiver(childId: String) {
        savedState[RECEIVER] = childId
    }

    fun goToChoice() {
        savedState[STEP] = TransferStep.CHOOSE
    }

    /** Shows what copying or moving would do. Nothing happens before [confirm]. */
    fun preview(mode: TransferMode) {
        savedState[MODE] = mode
        savedState[STEP] = TransferStep.PREVIEW
    }

    /** One step back. False on the first step and once it is done: then the screen is left. */
    fun back(): Boolean {
        val step = state.value?.step ?: TransferStep.SELECT
        if (finished != null || step == TransferStep.SELECT) return false
        // Nothing to go back to while the answer is being carried out.
        if (confirmed == null) savedState[STEP] = TransferStep.entries[step.ordinal - 1]
        return true
    }

    fun confirm() {
        val current = state.value ?: return
        val receiver = current.receiver ?: return
        val mode = current.mode ?: return
        // The second of two quick taps would copy everything once more.
        if (confirmed != null || finished != null || current.preview == null) return
        confirmed = current
        launchChange {
            val transfer = transfers.transfer(
                fromChildId = route.fromChildId,
                toChildId = receiver.child.id,
                lineIds = current.selected,
                mode = mode,
                neutralOnly = route.neutralOnly,
            )
            if (transfer != null) {
                // If the app is closed now and restored later, it must not offer the same copy again.
                savedState[SELECTED] = ArrayList<String>()
                savedState[STEP] = TransferStep.SELECT
                finished = Finished(transfer, receiver)
            }
            confirmed = null
        }
    }

    fun undo() {
        val done = finished ?: return
        if (done.isUndone || isUndoing) return
        isUndoing = true
        launchChange {
            val leftAlone = transfers.undo(done.transfer)
            // Before "Undone" is shown: back in the wardrobe, the clothes can be suggested again at once.
            handDowns.onUndone(done.transfer)
            finished = done.copy(isUndone = true, leftAlone = leftAlone)
        }
    }

    companion object {
        // With a prefix: the arguments of the route are in the same saved state.
        private const val SELECTED = "transfer_selected"
        private const val OPEN = "transfer_open"
        private const val RECEIVER = "transfer_receiver"
        private const val MODE = "transfer_mode"
        private const val STEP = "transfer_step"

        fun factory(route: TransferRoute): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                TransferViewModel(
                    route = route,
                    savedState = createSavedStateHandle(),
                    transfers = container.transfers,
                    handDowns = container.handDowns,
                    inventory = container.inventory,
                    children = container.children,
                    slots = container.sizeSlots,
                    shoeSizes = container.shoeSizes,
                )
            }
        }
    }
}
