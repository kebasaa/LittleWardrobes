package io.github.kebasaa.littlewardrobes.ui.inventory.shoes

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

/**
 * Sets the shoe size a child wears, or corrects one (INV-14). [onRemoved] gets the ID of a record that was removed
 * here, for the next screen to offer to undo it.
 */
@Composable
fun ShoeSizeFormScreen(
    onBack: () -> Unit,
    onRemoved: (recordId: String) -> Unit,
    viewModel: ShoeSizeFormViewModel = viewModel(factory = ShoeSizeFormViewModel.Factory),
) {
    val result = viewModel.result
    LaunchedEffect(result) {
        when (result) {
            ShoeSizeFormViewModel.Result.Closed -> onBack()
            is ShoeSizeFormViewModel.Result.Removed -> onRemoved(result.recordId)
            null -> Unit
        }
    }

    SecondaryScreenScaffold(
        title = stringResource(if (viewModel.isNew) R.string.shoes_size_form_new else R.string.shoes_size_form_edit),
        onBack = onBack,
    ) { padding ->
        val state = viewModel.state ?: return@SecondaryScreenScaffold
        val options = remember(state.sizes) { state.sizes.map { ShoeSizeOption(it, missingCount = 0) } }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
        ) {
            Text(
                text = stringResource(R.string.shoes_size_choose),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .semantics { heading() },
            )
            ShoeSizeSelector(
                sizes = options,
                selected = state.size,
                onSelect = viewModel::changeSize,
                onPage = true,
            )
            DateField(
                label = stringResource(R.string.shoes_size_date),
                date = state.date,
                birthDate = state.child.birthDate,
                today = rememberToday(),
                onChange = viewModel::changeDate,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp),
            )
            Text(
                text = stringResource(R.string.shoes_size_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
            )
            Button(
                onClick = viewModel::save,
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.shoes_size_save))
            }
            if (!viewModel.isNew) {
                TextButton(
                    onClick = viewModel::remove,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.shoes_size_remove))
                }
            }
        }
    }
}
