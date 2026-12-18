package io.github.kebasaa.littlewardrobes.ui.growth.sizes

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.ClothingSizeRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.ClothingSizeSource
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.ClothingSizeRepository
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.growth.AddButton
import io.github.kebasaa.littlewardrobes.ui.growth.EmptyHistory
import io.github.kebasaa.littlewardrobes.ui.growth.Removal
import io.github.kebasaa.littlewardrobes.ui.growth.SizeFormRoute
import io.github.kebasaa.littlewardrobes.ui.growth.UndoRemoval
import io.github.kebasaa.littlewardrobes.ui.growth.dateAndAge
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.HistoryRow
import io.github.kebasaa.littlewardrobes.ui.inventory.components.sizeLabel
import io.github.kebasaa.littlewardrobes.ui.inventory.launchChange
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn

/**
 * A recorded size. [slot] is null if only a newer version of the app, on another phone, knows the
 * size.
 */
data class RecordedSize(val record: ClothingSizeRecordEntity, val slot: SizeSlot?)

/** [sizes]: newest first. */
data class ClothingSizesState(val child: ChildEntity, val sizes: List<RecordedSize>)

class ClothingSizesViewModel(
    childId: String,
    children: ChildRepository,
    private val sizes: ClothingSizeRepository,
    private val slots: Deferred<SizeSlots>,
) : ViewModel() {
    /** Null until everything has been read. */
    val state: StateFlow<ClothingSizesState?> = combine(
        children.child(childId).filterNotNull(),
        sizes.history(childId),
    ) { child, records ->
        val known = slots.await()
        ClothingSizesState(child, records.map { RecordedSize(it, known[it.sizeKey]) })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    fun undoRemoval(recordId: String) = launchChange { sizes.restore(recordId) }

    companion object {
        fun factory(childId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                ClothingSizesViewModel(childId, container.children, container.clothingSizes, container.sizeSlots)
            }
        }
    }
}

/** All sizes the parents recorded for a child, newest first (GRO-06). */
@Composable
fun ClothingSizesScreen(
    childId: String,
    onOpen: (route: Any) -> Unit,
    onBack: () -> Unit,
    removal: Removal,
    viewModel: ClothingSizesViewModel = viewModel(factory = ClothingSizesViewModel.factory(childId)),
) {
    val current by viewModel.state.collectAsStateWithLifecycle()
    SecondaryScreenScaffold(title = stringResource(R.string.growth_sizes_title), onBack = onBack) { padding ->
        val state = current ?: return@SecondaryScreenScaffold
        val onAdd = { onOpen(SizeFormRoute(childId)) }
        UndoRemoval(
            removal = removal,
            message = stringResource(R.string.growth_size_removed),
            onUndo = viewModel::undoRemoval,
            modifier = Modifier.padding(padding),
        ) {
            if (state.sizes.isEmpty()) {
                EmptyHistory(
                    title = stringResource(R.string.growth_sizes_empty_title),
                    text = stringResource(R.string.growth_size_hint),
                    button = stringResource(R.string.growth_size_new),
                    onClick = onAdd,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            } else {
                LazyColumn(
                    // Room for the button, so that it never covers the last row.
                    contentPadding = PaddingValues(bottom = 96.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.sizes, key = { it.record.id }) { size ->
                        SizeRow(size, state.child) { onOpen(SizeFormRoute(childId, size.record.id)) }
                    }
                }
                AddButton(
                    text = stringResource(R.string.growth_size_new),
                    onClick = onAdd,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun SizeRow(size: RecordedSize, child: ChildEntity, onOpen: () -> Unit) {
    HistoryRow(
        headline = sizeText(size, child.sizeSystem),
        detail = dateAndAge(size.record.date, child.birthDate),
        // GEN-02: told apart from the sizes the parents chose themselves.
        source = if (size.record.source == ClothingSizeSource.ACCEPTED_PREDICTION) {
            stringResource(R.string.growth_size_suggested)
        } else {
            null
        },
        onClickLabel = stringResource(R.string.growth_open),
        onClick = if (size.slot == null) null else onOpen,
    )
}

/** "Size 68 · 3–6 months" in the child's size system, with the other one beside it (SIZE-03). */
@Composable
internal fun sizeText(size: RecordedSize, system: SizeSystem): String {
    val slot = size.slot ?: return stringResource(R.string.growth_size_unknown)
    val label = sizeLabel(slot, system)
    return stringResource(R.string.inventory_size_heading, label.primary, label.secondary)
}
