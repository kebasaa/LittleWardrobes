package io.github.kebasaa.littlewardrobes.ui.prediction

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.repo.SizeStatus
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot
import io.github.kebasaa.littlewardrobes.ui.common.AppSheet
import io.github.kebasaa.littlewardrobes.ui.common.EstimateText
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SizeNote
import io.github.kebasaa.littlewardrobes.ui.inventory.components.sizeHeading
import io.github.kebasaa.littlewardrobes.ui.inventory.components.sizeLabel

/**
 * What the wardrobe says about the size of the child, below the sizes: the size that is shown, which one is in use
 * now and when the next one is needed. A tap shows what that comes from, and the way to set the size. Then the
 * question about an outgrown size, if there is one. A phone with viewing only cannot set the size and is not asked.
 *
 * @param size the one that is shown.
 * @param sizes all sizes, to choose from.
 * @param onSizeChanged the parents set another size, or removed the one they had set.
 */
@Composable
internal fun SizeStatusSection(
    state: SizeStatusState,
    size: SizeSlot,
    sizes: List<SizeSlot>,
    system: SizeSystem,
    viewModel: SizeStatusViewModel,
    onSizeChanged: () -> Unit,
) {
    val status = state.status
    if (status == null) {
        // An expected baby: nothing is known about its size yet.
        SizeNote(sizeHeading(size, system))
        return
    }
    var explaining by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val canChange = LocalCanChange.current
    Column {
        SizeNote(
            heading = sizeHeading(size, system),
            onOpen = { explaining = true },
            openLabel = stringResource(R.string.prediction_explain),
        ) {
            SizeLines(state, status, system)
        }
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
    if (explaining) {
        SizeStatusSheet(
            state = state,
            status = status,
            system = system,
            onSet = { choosing = true }.takeIf { canChange },
            onClose = { explaining = false },
        )
    }
    if (choosing && canChange) {
        SetSizeDialog(
            status = status,
            sizes = sizes,
            system = system,
            onSet = { chosen ->
                choosing = false
                viewModel.setSize(chosen, onSizeChanged)
            },
            onUseEstimate = {
                choosing = false
                viewModel.useEstimate(onSizeChanged)
            },
            onDismiss = { choosing = false },
        )
    }
}

/** "Estimate: size 86 now · 92 likely needed from about March", what that comes from, and the way to set the size. */
@Composable
private fun SizeStatusSheet(
    state: SizeStatusState,
    status: SizeStatus,
    system: SizeSystem,
    onSet: (() -> Unit)?,
    onClose: () -> Unit,
) {
    AppSheet(title = stringResource(R.string.prediction_set_title), onClose = onClose) { closeAnd ->
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.semantics(mergeDescendants = true) {},
        ) {
            val soft = MaterialTheme.colorScheme.onSurfaceVariant
            SizeLines(state, status, system)
            basisText(LocalResources.current, status.prediction)?.let { basis ->
                Text(text = basis, style = MaterialTheme.typography.bodyMedium, color = soft)
            }
            if (status.byCorrectedAge) {
                Text(
                    text = stringResource(R.string.corrected_age_sizes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = soft,
                )
            }
        }
        if (onSet != null) {
            Button(
                onClick = { closeAnd(onSet) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.prediction_set))
            }
        }
    }
}

@Composable
private fun SizeLines(state: SizeStatusState, status: SizeStatus, system: SizeSystem) {
    val current = sizeLabel(status.current, system).primary
    if (status.isSetByParents) {
        Text(
            text = stringResource(R.string.prediction_now_set_by_you, current),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Only this is an estimate.
        val next = nextText(state, status, system, standsAlone = true)
        if (next != null) EstimateText(next)
    } else {
        val now = stringResource(R.string.prediction_now, current)
        val next = nextText(state, status, system, standsAlone = false)
        EstimateText(if (next == null) now else stringResource(R.string.prediction_now_and_next, now, next))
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

/**
 * The clothing still needed in the two sizes that matter now (PRED-04), beside the way to everything that is still
 * needed. Null if there is none, and before the birth. Essentials are not counted.
 */
@Composable
internal fun clothingNeededText(state: SizeStatusState, system: SizeSystem): String? {
    val status = state.status ?: return null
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
