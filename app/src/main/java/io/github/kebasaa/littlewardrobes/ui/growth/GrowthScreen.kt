package io.github.kebasaa.littlewardrobes.ui.growth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.ClothingSizeRepository
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementEntry
import io.github.kebasaa.littlewardrobes.data.repo.MeasurementRepository
import io.github.kebasaa.littlewardrobes.data.repo.ProfileRepository
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.children.ChildFormRoute
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.Removal
import io.github.kebasaa.littlewardrobes.ui.common.UndoRemoval
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.BirthRow
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.MeasurementRow
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.Quantity
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.birthDetails
import io.github.kebasaa.littlewardrobes.ui.growth.report.GrowthReportButton
import io.github.kebasaa.littlewardrobes.ui.growth.report.hasValues
import io.github.kebasaa.littlewardrobes.ui.growth.sizes.ClothingSizeCard
import io.github.kebasaa.littlewardrobes.ui.growth.sizes.RecordedSize
import io.github.kebasaa.littlewardrobes.ui.inventory.shoes.CurrentShoeSize
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

/** What the Growth tab shows of the current child. */
data class GrowthState(
    val child: ChildEntity,
    /** Newest first. The weight and length at birth are not among them: `child.birthDetails`. */
    val measurements: List<MeasurementEntry>,
    /** The latest size the parents recorded, null if they recorded none. */
    val currentSize: RecordedSize?,
    /** From when the age counts on the charts: the due date of a child born early (GRO-07). */
    val ageBasis: AgeBasis? = child.birthDate?.let { AgeBasis(it) },
)

/** The growth of the current child; follows the child switcher. */
@OptIn(ExperimentalCoroutinesApi::class)
class GrowthViewModel(
    profiles: ProfileRepository,
    children: ChildRepository,
    private val measurements: MeasurementRepository,
    sizes: ClothingSizeRepository,
    slots: Deferred<SizeSlots>,
) : ViewModel() {
    /** Null until everything has been read, and while no child is current. */
    val state: StateFlow<GrowthState?> = profiles.currentChild
        .flatMapLatest { child ->
            if (child == null) {
                flowOf<GrowthState?>(null)
            } else {
                combine(
                    measurements.history(child.id),
                    sizes.history(child.id),
                    children.ageBasis(child.id),
                ) { history, records, basis ->
                    GrowthState(
                        child = child,
                        measurements = history,
                        currentSize = records.firstOrNull()?.let { RecordedSize(it, slots.await()[it.sizeKey]) },
                        ageBasis = basis,
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    fun undoRemoval(measurementId: String) = launchChange { measurements.restore(measurementId) }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                GrowthViewModel(
                    profiles = container.profiles,
                    children = container.children,
                    measurements = container.measurements,
                    sizes = container.clothingSizes,
                    slots = container.sizeSlots,
                )
            }
        }
    }
}

/**
 * The Growth tab: the growth curves, the clothing and shoe sizes the child wears now, the report and all
 * measurements, down to the birth. The "+" of the bottom bar adds to it.
 *
 * @param onOpen shows the screen of a route.
 * @param charts the growth curves, at the top. They scroll away with the rest, and take no room
 *   while there is nothing to show.
 */
@Composable
fun GrowthScreen(
    onOpen: (route: Any) -> Unit,
    removal: Removal,
    charts: @Composable (GrowthState) -> Unit = {},
    viewModel: GrowthViewModel = viewModel(factory = GrowthViewModel.Factory),
) {
    val current by viewModel.state.collectAsStateWithLifecycle()
    val state = current ?: return
    UndoRemoval(
        removal = removal,
        message = stringResource(R.string.growth_measurement_removed),
        onUndo = viewModel::undoRemoval,
    ) {
        // Another child starts at the top again.
        key(state.child.id) { GrowthHistory(state, onOpen, charts) }
    }
}

/** The values that the PDF report has a page for. */
private val REPORTED = listOf(Quantity.HEIGHT, Quantity.WEIGHT, Quantity.HEAD)

private val GrowthState.isEmpty: Boolean
    get() = measurements.isEmpty() && child.birthDetails == null

@Composable
private fun GrowthHistory(
    state: GrowthState,
    onOpen: (route: Any) -> Unit,
    charts: @Composable (GrowthState) -> Unit,
) {
    val child = state.child
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
        item(key = "charts") {
            // Never without any height: the list would then start at the next item and stay there,
            // and the chart of the first measurement would appear above what is shown.
            Box(Modifier.heightIn(min = 1.dp)) { charts(state) }
        }
        item(key = "sizes") { CurrentSizes(state, onOpen) }
        if (REPORTED.any { hasValues(state, it) }) {
            item(key = "report") {
                GrowthReportButton(state, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
        if (state.isEmpty) {
            item(key = "empty") {
                EmptyHistory(
                    title = stringResource(R.string.growth_empty_title),
                    text = stringResource(R.string.growth_empty_text),
                    button = stringResource(R.string.growth_add_measurement),
                    onClick = { onOpen(MeasurementFormRoute(child.id)) },
                )
            }
        } else {
            item(key = "title") {
                Text(
                    text = stringResource(R.string.growth_measurements),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
                        .semantics { heading() },
                )
            }
            items(state.measurements, key = { it.measurement.id }) { entry ->
                MeasurementRow(entry, child.birthDate) {
                    onOpen(MeasurementFormRoute(child.id, entry.measurement.id))
                }
            }
            val birth = child.birthDetails
            if (birth != null) {
                item(key = "birth") {
                    BirthRow(birth) { onOpen(ChildFormRoute(child.id)) }
                }
            }
        }
    }
}

/**
 * The clothing and the shoe size worn now, side by side, or with large text one below the other. The cards are as high
 * as the higher one.
 */
@Composable
private fun CurrentSizes(state: GrowthState, onOpen: (route: Any) -> Unit) {
    val child = state.child
    val clothes: @Composable (Modifier) -> Unit = { modifier ->
        ClothingSizeCard(
            size = state.currentSize,
            system = child.sizeSystem,
            onOpenHistory = { onOpen(ClothingSizesRoute(child.id)) },
            onNewSize = { onOpen(SizeFormRoute(child.id)) },
            modifier = modifier,
        )
    }
    val spacing = Arrangement.spacedBy(10.dp)
    val place = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp)
    if (LocalDensity.current.fontScale > LARGE_TEXT) {
        Column(verticalArrangement = spacing, modifier = place) {
            clothes(Modifier.fillMaxWidth())
            CurrentShoeSize(child.id, onOpen, Modifier.fillMaxWidth())
        }
    } else {
        Row(horizontalArrangement = spacing, modifier = place.height(IntrinsicSize.Min)) {
            val half = Modifier
                .weight(1f)
                .fillMaxHeight()
            clothes(half)
            CurrentShoeSize(child.id, onOpen, half)
        }
    }
}

private const val LARGE_TEXT = 1.3f

/** In place of a history without entries: says what belongs here and leads to the form, if this phone may change. */
@Composable
internal fun EmptyHistory(
    title: String,
    text: String,
    button: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_nav_growth),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(text = title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        // A phone with viewing only adds nothing.
        if (LocalCanChange.current) {
            Spacer(Modifier.height(24.dp))
            Button(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) { Text(button) }
        }
    }
}
