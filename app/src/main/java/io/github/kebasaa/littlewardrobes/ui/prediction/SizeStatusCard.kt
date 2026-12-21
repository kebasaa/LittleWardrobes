package io.github.kebasaa.littlewardrobes.ui.prediction

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.repo.SizeStatus
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot
import io.github.kebasaa.littlewardrobes.ui.common.EstimateText
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.inventory.components.sizeLabel

/**
 * What the wardrobe says about the size of the child, above the sizes: the card, the question about an
 * outgrown size if there is one, and the dialog to set the size. Takes no room if there is nothing to say.
 * A phone with viewing only shows only the card, without the way to set the size.
 *
 * @param sizes all sizes, to choose from.
 * @param onStillNeeded shows everything that is still needed.
 * @param onSizeChanged the parents set another size, or removed the one they had set.
 */
@Composable
internal fun SizeStatusSection(
    state: SizeStatusState,
    sizes: List<SizeSlot>,
    system: SizeSystem,
    viewModel: SizeStatusViewModel,
    onStillNeeded: () -> Unit,
    onSizeChanged: () -> Unit,
) {
    val status = state.status ?: return
    var choosing by rememberSaveable { mutableStateOf(false) }
    val canChange = LocalCanChange.current
    Column {
        SizeStatusCard(
            state = state,
            status = status,
            system = system,
            onSet = { choosing = true }.takeIf { canChange },
            onStillNeeded = onStillNeeded,
        )
        state.question?.takeIf { canChange }?.let { question ->
            OutgrownCard(
                question = question,
                isSetByParents = status.isSetByParents,
                system = system,
                onYes = { viewModel.answerYes(question) },
                onNo = { viewModel.answerNo(question) },
            )
        }
    }
    if (choosing && canChange) {
        SetSizeDialog(
            status = status,
            sizes = sizes,
            system = system,
            onSet = { size ->
                choosing = false
                viewModel.setSize(size, onSizeChanged)
            },
            onUseEstimate = {
                choosing = false
                viewModel.useEstimate(onSizeChanged)
            },
            onDismiss = { choosing = false },
        )
    }
}

/** "Estimate: size 86 now · 92 likely needed from about March", and below what that comes from. */
@Composable
private fun SizeStatusCard(
    state: SizeStatusState,
    status: SizeStatus,
    system: SizeSystem,
    onSet: (() -> Unit)?,
    onStillNeeded: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier
                        .weight(1f)
                        .padding(start = 16.dp, top = 8.dp, bottom = 8.dp)
                        .semantics(mergeDescendants = true) {},
                ) {
                    SizeLines(state, status, system)
                    val basis = basisText(LocalResources.current, status.prediction)
                    if (basis != null) {
                        Text(
                            text = basis,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    if (status.byCorrectedAge) {
                        Text(
                            text = stringResource(R.string.corrected_age_sizes),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
                if (onSet != null) {
                    IconButton(onClick = onSet, modifier = Modifier.padding(horizontal = 4.dp)) {
                        Icon(
                            painter = painterResource(R.drawable.ic_edit),
                            contentDescription = stringResource(R.string.prediction_set),
                            tint = colors.onSurfaceVariant,
                        )
                    }
                }
            }
            val needed = neededText(state, status, system)
            if (needed != null) NeededRow(needed, onClick = onStillNeeded)
        }
    }
}

@Composable
private fun SizeLines(state: SizeStatusState, status: SizeStatus, system: SizeSystem) {
    val current = sizeLabel(status.current, system).primary
    if (status.isSetByParents) {
        Text(
            text = stringResource(R.string.prediction_now_set_by_you, current),
            style = MaterialTheme.typography.bodyLarge,
        )
        // Only this is an estimate.
        val next = nextText(state, status, system, standsAlone = true)
        if (next != null) EstimateText(next)
    } else {
        val now = stringResource(R.string.prediction_now, current)
        val next = nextText(state, status, system, standsAlone = false)
        EstimateText(
            estimate = if (next == null) now else stringResource(R.string.prediction_now_and_next, now, next),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/** @param standsAlone not after the current size: the next one is then called "size 92" rather than "92". */
@Composable
private fun nextText(
    state: SizeStatusState,
    status: SizeStatus,
    system: SizeSystem,
    standsAlone: Boolean,
): String? {
    val next = status.next ?: return null
    val prediction = status.prediction ?: return null
    val upcoming = prediction.next ?: return null
    val label = sizeLabel(next, system).primary
    val size = if (standsAlone) stringResource(R.string.prediction_size, label) else label
    return nextSizeText(LocalResources.current, size, upcoming, prediction.soonUntil, state.today)
}

/** The clothing still needed in the two sizes that matter now (PRED-04). Essentials are not counted. */
@Composable
private fun neededText(state: SizeStatusState, status: SizeStatus, system: SizeSystem): String? {
    val now = sizeLabel(status.current, system).primary
    val next = status.next?.let { sizeLabel(it, system).primary }
    return when {
        state.neededNow > 0 && state.neededNext > 0 && next != null ->
            stringResource(R.string.prediction_needed_two_sizes, state.neededNow, now, state.neededNext, next)
        state.neededNow > 0 -> stringResource(R.string.prediction_needed_one_size, state.neededNow, now)
        state.neededNext > 0 && next != null ->
            stringResource(R.string.prediction_needed_one_size, state.neededNext, next)
        else -> null
    }
}

@Composable
private fun NeededRow(text: String, onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.primary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = color,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = color)
    }
}

/** The messages after a change, with "Undo". */
@Composable
internal fun SizeMessages(viewModel: SizeStatusViewModel, system: SizeSystem, modifier: Modifier = Modifier) {
    val messages = remember { SnackbarHostState() }
    SnackbarHost(hostState = messages, modifier = modifier)
    viewModel.change?.let { change ->
        val text = messageText(change.message, system)
        val undo = stringResource(R.string.prediction_undo)
        LaunchedEffect(change) {
            val result = messages.showSnackbar(text, actionLabel = undo, duration = SnackbarDuration.Long)
            when (result) {
                SnackbarResult.ActionPerformed -> viewModel.undo(change)
                SnackbarResult.Dismissed -> viewModel.forget(change)
            }
        }
    }
}

@Composable
private fun messageText(message: SizeChange.Message, system: SizeSystem): String = when (message) {
    is SizeChange.Message.SetByYou ->
        stringResource(R.string.prediction_done_set, sizeLabel(message.size, system).primary)
    SizeChange.Message.EstimateAgain -> stringResource(R.string.prediction_done_estimate)
    is SizeChange.Message.Moved ->
        stringResource(R.string.prediction_done_moved, sizeLabel(message.to, system).primary)
    is SizeChange.Message.Removed ->
        stringResource(R.string.prediction_done_removed, sizeLabel(message.size, system).primary)
}
