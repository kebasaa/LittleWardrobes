package io.github.kebasaa.littlewardrobes.ui.pregnancy.tabs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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
import io.github.kebasaa.littlewardrobes.domain.pregnancy.FetalGrowthReference
import io.github.kebasaa.littlewardrobes.ui.common.AddButton
import io.github.kebasaa.littlewardrobes.ui.common.Removal
import io.github.kebasaa.littlewardrobes.ui.common.UndoRemoval
import io.github.kebasaa.littlewardrobes.ui.common.estimateText
import io.github.kebasaa.littlewardrobes.ui.growth.EmptyHistory
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.growth.formatNumber
import io.github.kebasaa.littlewardrobes.ui.growth.measurements.HistoryRow
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyDisclaimer
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyEntryRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyPageState
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyViewModel
import io.github.kebasaa.littlewardrobes.ui.pregnancy.entry.PregnancyValue
import io.github.kebasaa.littlewardrobes.ui.pregnancy.gestationalAgeText
import java.time.LocalDate
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The WHO's curves, for [PregnancyGrowthTab]. */
internal class FetalGrowthViewModel(loading: Deferred<FetalGrowthReference>) : ViewModel() {
    /** Null until they have been read. */
    val reference: StateFlow<FetalGrowthReference?> = flow<FetalGrowthReference?> { emit(loading.await()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialValue = null)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                FetalGrowthViewModel((this[APPLICATION_KEY] as LittleWardrobesApp).container.fetalGrowthReference)
            }
        }
    }
}

/**
 * Growth before the birth (PREG-10): what the parents entered at check-ups, over the weeks of the
 * pregnancy, with one chart for each kind of value and a swipe to the side between them. The WHO's curves are
 * behind the values where there are any, as a reference only: the app assesses nothing (PREG-12).
 *
 * @param removal of an entry that a form opened from here has removed.
 * @param onOpen shows the screen of a route.
 */
@Composable
internal fun PregnancyGrowthTab(
    pregnancyId: String,
    removal: Removal,
    onOpen: (route: Any) -> Unit,
    curvesViewModel: FetalGrowthViewModel = viewModel(factory = FetalGrowthViewModel.Factory),
    viewModel: PregnancyViewModel =
        viewModel(key = "pregnancy-growth:$pregnancyId", factory = PregnancyViewModel.factory(pregnancyId)),
) {
    val current by viewModel.state.collectAsStateWithLifecycle()
    val state = current ?: return
    val reference by curvesViewModel.reference.collectAsStateWithLifecycle()
    var chosenBaby by rememberSaveable { mutableStateOf<Int?>(null) }
    val babyNumber = shownBaby(state.profile, chosenBaby)
    val sizes = remember(state.entries, babyNumber) { babySizes(state.entries, babyNumber) }
    val addEntry = { onOpen(PregnancyEntryRoute(pregnancyId)) }
    UndoRemoval(
        removal = removal,
        message = stringResource(R.string.pregnancy_entry_removed),
        onUndo = viewModel::undoRemoval,
    ) {
        BabySizes(
            state = state,
            sizes = sizes,
            reference = reference,
            babyNumber = babyNumber,
            onChooseBaby = { chosenBaby = it },
            onAddEntry = addEntry,
            onOpenEntry = { onOpen(PregnancyEntryRoute(pregnancyId, it)) },
        )
        if (sizes.isNotEmpty()) {
            AddButton(
                text = stringResource(R.string.pregnancy_entry_add),
                onClick = addEntry,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            )
        }
    }
}

@Composable
private fun BabySizes(
    state: PregnancyPageState,
    sizes: Map<PregnancyValue, List<BabySize>>,
    reference: FetalGrowthReference?,
    babyNumber: Int,
    onChooseBaby: (babyNumber: Int) -> Unit,
    onAddEntry: () -> Unit,
    onOpenEntry: (entryId: String) -> Unit,
) {
    val dueDate = state.profile.pregnancy.dueDate
    val values = sizes.keys.toList()
    val pager = rememberPagerState { values.size }
    val scope = rememberCoroutineScope()
    // The pager notices only with its next layout that there is a chart less.
    val value = values.getOrNull(pager.targetPage) ?: values.lastOrNull()
    val shown = value?.let { sizes[it] }.orEmpty()
    LazyColumn(
        // Room for the button, so that it never covers the last row.
        contentPadding = PaddingValues(bottom = 96.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "babies") { BabyChoice(state.profile, babyNumber, onChooseBaby) }
        if (value == null) {
            item(key = "empty") {
                EmptyHistory(
                    title = stringResource(R.string.pregnancy_growth_empty_title),
                    text = stringResource(R.string.pregnancy_growth_empty_text),
                    button = stringResource(R.string.pregnancy_entry_add),
                    onClick = onAddEntry,
                )
            }
        } else {
            // In one item, so that the charts are there whenever another one can be chosen.
            item(key = "charts") {
                Column {
                    ValueChoice(
                        values = values,
                        shown = value,
                        onChoose = { scope.launch { pager.animateScrollToPage(values.indexOf(it)) } },
                    )
                    HorizontalPager(
                        state = pager,
                        // Asked for a chart that has just gone, too: the pager learns of it only afterwards.
                        key = { page -> values.getOrNull(page)?.name ?: page },
                        verticalAlignment = Alignment.Top,
                    ) { page ->
                        val onPage = values.getOrNull(page)
                        if (onPage != null) ChartOf(onPage, sizes.getValue(onPage), dueDate, reference)
                    }
                    if (dueDate != null && reference != null) CurvesNote(value, state.profile.babies.size)
                }
            }
            // The latest on top, like the other histories of the app.
            items(shown.asReversed(), key = { it.entryId }) { size ->
                SizeRow(value, size, dueDate, onOpen = { onOpenEntry(size.entryId) })
            }
        }
        item(key = "disclaimer") { PregnancyDisclaimer(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
    }
}

/** Which value is shown; nothing if there is only one. */
@Composable
private fun ValueChoice(values: List<PregnancyValue>, shown: PregnancyValue, onChoose: (PregnancyValue) -> Unit) {
    if (values.size < 2) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        values.forEach { value ->
            FilterChip(
                selected = value == shown,
                onClick = { onChoose(value) },
                label = { Text(stringResource(value.label)) },
            )
        }
    }
}

@Composable
private fun ChartOf(
    value: PregnancyValue,
    sizes: List<BabySize>,
    dueDate: LocalDate?,
    reference: FetalGrowthReference?,
) {
    val chart = remember(value, sizes, dueDate, reference) {
        babyChart(sizes, dueDate, curves = reference?.curvesOf(value).orEmpty())
    }
    if (chart == null) {
        if (dueDate == null) Note(stringResource(R.string.pregnancy_growth_no_due_date))
        return
    }
    val name = stringResource(value.label)
    val description = stringResource(R.string.pregnancy_growth_chart, name)
    val chartHeight = (180 + 30 * LocalDensity.current.fontScale.coerceIn(1f, 2f)).dp
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Text(
            text = stringResource(R.string.growth_chart_title, name, stringResource(value.unit)),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(chartHeight)
                .clearAndSetSemantics { contentDescription = description },
        ) {
            BabyGrowthPlot(chart)
        }
    }
}

/** What the lines behind the values are, and that they are no judgement. */
@Composable
private fun CurvesNote(value: PregnancyValue, babyCount: Int) {
    if (value.fetalMeasure == null) {
        Note(stringResource(R.string.pregnancy_growth_no_curves))
        return
    }
    val lines = listOfNotNull(
        stringResource(R.string.pregnancy_growth_lines),
        if (value == PregnancyValue.BIPARIETAL) stringResource(R.string.pregnancy_growth_lines_biparietal) else null,
        if (babyCount > 1) stringResource(R.string.pregnancy_growth_lines_one_baby) else null,
        stringResource(R.string.pregnancy_growth_lines_information),
    )
    Text(
        text = lines.joinToString(" "),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

/** One value as it was entered, with the week as the app's estimate. */
@Composable
private fun SizeRow(value: PregnancyValue, size: BabySize, dueDate: LocalDate?, onOpen: () -> Unit) {
    val date = formatDate(size.date)
    val age = gestationalAgeText(dueDate, size.date)?.let { estimateText(it) }
    HistoryRow(
        headline = stringResource(
            R.string.pregnancy_value,
            stringResource(value.label),
            formatNumber(size.value),
            stringResource(value.unit),
        ),
        detail = if (age == null) date else stringResource(R.string.pregnancy_with_date, date, age),
        onClickLabel = stringResource(R.string.pregnancy_open),
        onClick = onOpen,
    )
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
