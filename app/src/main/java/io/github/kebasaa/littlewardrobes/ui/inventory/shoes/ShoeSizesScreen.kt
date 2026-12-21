package io.github.kebasaa.littlewardrobes.ui.inventory.shoes

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import io.github.kebasaa.littlewardrobes.data.db.ShoeSizeRecordEntity
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.ShoeSizeRepository
import io.github.kebasaa.littlewardrobes.data.repo.ShoeSizeStatus
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSize
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.ui.common.AddButton
import io.github.kebasaa.littlewardrobes.ui.common.Removal
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.common.UndoRemoval
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import io.github.kebasaa.littlewardrobes.ui.growth.dateAndAge
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.HistoryRow
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn

/** A shoe size the parents set. [size] is null if only a newer version of the app, on another phone, knows it. */
data class SetShoeSize(val record: ShoeSizeRecordEntity, val size: ShoeSize?)

/** [sizes]: newest first. [status]: the size worn now, null if it is not known. */
data class ShoeSizesState(val child: ChildEntity, val status: ShoeSizeStatus?, val sizes: List<SetShoeSize>)

class ShoeSizesViewModel(
    childId: String,
    children: ChildRepository,
    private val shoeSizes: ShoeSizeRepository,
    private val sizes: Deferred<ShoeSizes>,
) : ViewModel() {
    /** Null until everything has been read. */
    val state: StateFlow<ShoeSizesState?> = combine(
        children.child(childId).filterNotNull(),
        shoeSizes.status(childId),
        shoeSizes.history(childId),
    ) { child, status, records ->
        val known = sizes.await()
        ShoeSizesState(child, status, records.map { SetShoeSize(it, known[it.sizeKey]) })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    fun undoRemoval(recordId: String) = launchChange { shoeSizes.restore(recordId) }

    companion object {
        fun factory(childId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                ShoeSizesViewModel(childId, container.children, container.shoeSizeStatus, container.shoeSizes)
            }
        }
    }
}

/**
 * The shoe size a child wears now, then all shoe sizes the parents set, newest first (INV-14). A phone with
 * viewing only sees them too, without the button.
 */
@Composable
fun ShoeSizesScreen(
    childId: String,
    onOpen: (route: Any) -> Unit,
    onBack: () -> Unit,
    removal: Removal,
    viewModel: ShoeSizesViewModel = viewModel(factory = ShoeSizesViewModel.factory(childId)),
) {
    val current by viewModel.state.collectAsStateWithLifecycle()
    SecondaryScreenScaffold(title = stringResource(R.string.shoes_sizes_title), onBack = onBack) { padding ->
        val state = current ?: return@SecondaryScreenScaffold
        val onAdd = { onOpen(ShoeSizeFormRoute(childId)) }
        UndoRemoval(
            removal = removal,
            message = stringResource(R.string.shoes_size_removed),
            onUndo = viewModel::undoRemoval,
            modifier = Modifier.padding(padding),
        ) {
            LazyColumn(
                // Room for the button, so that it never covers the last row.
                contentPadding = PaddingValues(bottom = 96.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "now") {
                    ShoeSizeCard(status = state.status, onOpenHistory = null, onNewSize = onAdd)
                }
                item(key = "hint") {
                    Text(
                        text = stringResource(R.string.shoes_size_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                if (state.sizes.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = stringResource(R.string.shoes_sizes_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                        )
                    }
                }
                items(state.sizes, key = { it.record.id }) { size ->
                    ShoeSizeRow(size, state.child) { onOpen(ShoeSizeFormRoute(childId, size.record.id)) }
                }
            }
            AddButton(
                text = stringResource(R.string.shoes_size_new),
                onClick = onAdd,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            )
        }
    }
}

@Composable
private fun ShoeSizeRow(size: SetShoeSize, child: ChildEntity, onOpen: () -> Unit) {
    val shown = size.size
    HistoryRow(
        headline = if (shown == null) {
            stringResource(R.string.shoes_size_unknown)
        } else {
            stringResource(R.string.shoes_size_label, shown.euSize, shown.uk, shown.us)
        },
        detail = dateAndAge(size.record.date, child.birthDate),
        note = size.record.note,
        onClickLabel = stringResource(R.string.shoes_open),
        onClick = if (shown == null) null else onOpen,
    )
}
