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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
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

/**
 * Growth before the birth (PREG-10): what the parents entered at check-ups, over the weeks of the
 * pregnancy. Only their own values. The app assesses nothing and has no curves to compare with (PREG-12);
 * those of the WHO begin at the birth.
 *
 * @param removal of an entry that a form opened from here has removed.
 * @param onOpen shows the screen of a route.
 */
@Composable
internal fun PregnancyGrowthTab(
    pregnancyId: String,
    removal: Removal,
    onOpen: (route: Any) -> Unit,
    viewModel: PregnancyViewModel =
        viewModel(key = "pregnancy-growth:$pregnancyId", factory = PregnancyViewModel.factory(pregnancyId)),
) {
    val current by viewModel.state.collectAsStateWithLifecycle()
    val state = current ?: return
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
    babyNumber: Int,
    onChooseBaby: (babyNumber: Int) -> Unit,
    onAddEntry: () -> Unit,
    onOpenEntry: (entryId: String) -> Unit,
) {
    val dueDate = state.profile.pregnancy.dueDate
    var chosenValue by rememberSaveable { mutableStateOf<PregnancyValue?>(null) }
    val value = sizes.keys.firstOrNull { it == chosenValue } ?: sizes.keys.firstOrNull()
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
            item(key = "values") { ValueChoice(sizes.keys.toList(), value, onChoose = { chosenValue = it }) }
            item(key = "chart") { ChartOf(value, shown, dueDate) }
            // The latest on top, like the other histories of the app.
            items(shown.asReversed(), key = { it.entryId }) { size ->
                SizeRow(value, size, dueDate, onOpen = { onOpenEntry(size.entryId) })
            }
        }
        item(key = "note") { Note(stringResource(R.string.pregnancy_growth_curves_later)) }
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
private fun ChartOf(value: PregnancyValue, sizes: List<BabySize>, dueDate: LocalDate?) {
    val chart = remember(sizes, dueDate) { babyChart(sizes, dueDate) }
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
