package io.github.kebasaa.littlewardrobes.ui.prediction

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.repo.SizeStatus
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SizeOption
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SizeSelector

/**
 * Sets the size in use now in place of the estimate, or removes the one that is set (PRED-06).
 *
 * @param onUseEstimate only offered if the parents have set a size.
 */
@Composable
internal fun SetSizeDialog(
    status: SizeStatus,
    sizes: List<SizeSlot>,
    system: SizeSystem,
    onSet: (SizeSlot) -> Unit,
    onUseEstimate: () -> Unit,
    onDismiss: () -> Unit,
) {
    var chosenKey by rememberSaveable { mutableStateOf(status.current.key) }
    val chosen = sizes.firstOrNull { it.key == chosenKey } ?: status.current
    val options = remember(sizes) { sizes.map { SizeOption(it, missingCount = 0) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.prediction_set_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.prediction_set_text))
                SizeSelector(
                    sizes = options,
                    selected = chosen,
                    system = system,
                    onSelect = { chosenKey = it.key },
                    modifier = Modifier.padding(vertical = 16.dp),
                    onPage = true,
                )
                if (status.isSetByParents) {
                    TextButton(onClick = onUseEstimate, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.prediction_set_remove))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSet(chosen) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.prediction_set_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.prediction_set_cancel))
            }
        },
    )
}
