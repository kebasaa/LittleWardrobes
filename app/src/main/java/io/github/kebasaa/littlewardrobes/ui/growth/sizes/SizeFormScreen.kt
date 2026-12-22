package io.github.kebasaa.littlewardrobes.ui.growth.sizes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.DateField
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SizeOption
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SizeSelector
import io.github.kebasaa.littlewardrobes.ui.inventory.components.sizeLabel

/**
 * Records the size a child wears, or corrects a record (GRO-06). The sizes are those of the
 * wardrobe, in the child's size system with the other one below. [onRemoved] gets the ID of a record
 * that was removed here, for the next screen to offer to undo it.
 */
@Composable
fun SizeFormScreen(
    onBack: () -> Unit,
    onRemoved: (recordId: String) -> Unit,
    viewModel: SizeFormViewModel = viewModel(factory = SizeFormViewModel.Factory),
) {
    val result = viewModel.result
    LaunchedEffect(result) {
        when (result) {
            SizeFormViewModel.Result.Closed -> onBack()
            is SizeFormViewModel.Result.Removed -> onRemoved(result.recordId)
            null -> Unit
        }
    }

    SecondaryScreenScaffold(
        title = stringResource(if (viewModel.isNew) R.string.growth_size_form_new else R.string.growth_size_form_edit),
        onBack = onBack,
    ) { padding ->
        val state = viewModel.state ?: return@SecondaryScreenScaffold
        val options = remember(state.slots) { state.slots.map { SizeOption(it, missingCount = 0) } }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
        ) {
            Text(
                text = stringResource(R.string.growth_size_choose),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .semantics { heading() },
            )
            SizeSelector(
                sizes = options,
                selected = state.size,
                system = state.child.sizeSystem,
                onSelect = viewModel::changeSize,
                onPage = true,
            )
            DateField(
                label = stringResource(R.string.growth_size_date),
                date = state.date,
                birthDate = state.child.birthDate,
                today = rememberToday(),
                onChange = viewModel::changeDate,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp),
            )
            Text(
                text = stringResource(R.string.growth_size_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
            )
            state.endedSize?.let { ended ->
                Text(
                    text = stringResource(
                        R.string.prediction_set_ends,
                        sizeLabel(ended, state.child.sizeSystem).primary,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                )
            }
            Button(
                onClick = viewModel::save,
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.growth_save))
            }
            if (!viewModel.isNew) {
                TextButton(
                    onClick = viewModel::remove,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.growth_size_remove))
                }
            }
        }
    }
}
