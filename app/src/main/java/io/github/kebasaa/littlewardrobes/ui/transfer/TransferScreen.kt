package io.github.kebasaa.littlewardrobes.ui.transfer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.TransferMode
import io.github.kebasaa.littlewardrobes.ui.children.childLabel
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.inventory.TransferRoute

/**
 * Copies or moves clothes and essentials to another child (XFER), in three steps: what to take, to whom
 * and whether to copy or move it, and a look at the result before anything changes. Afterwards it can be
 * undone from the same screen.
 *
 * @param route whose inventory it is, the selection to start with and, if known, the other child.
 */
@Composable
internal fun TransferScreen(
    route: TransferRoute,
    onAddChild: () -> Unit,
    onBack: () -> Unit,
    viewModel: TransferViewModel = viewModel(factory = TransferViewModel.factory(route)),
) {
    val current by viewModel.state.collectAsStateWithLifecycle()
    val finished = viewModel.finished
    // While it is being carried out the inventories change; the parents see what they confirmed.
    val state = viewModel.confirmed ?: current

    BackHandler(enabled = finished == null && state != null && state.step != TransferStep.SELECT) {
        viewModel.back()
    }
    SecondaryScreenScaffold(
        title = stringResource(R.string.transfer_title),
        onBack = { if (!viewModel.back()) onBack() },
    ) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        if (finished != null) {
            FinishedStep(finished, onUndo = viewModel::undo, onDone = onBack, modifier = modifier)
            return@SecondaryScreenScaffold
        }
        if (state == null) return@SecondaryScreenScaffold

        val child = childLabel(LocalResources.current, state.child, state.childNumber, rememberToday())
        // Here, so that the list is where it was when the parents come back from the next step.
        val rows = remember(state.tree, state.open) { state.tree.rows(state.open) }
        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = remember { startIndex(rows, state.selected) },
        )
        when {
            state.tree.lines.isEmpty() -> Message(
                title = stringResource(R.string.transfer_nothing, child),
                modifier = modifier,
            )
            state.receivers.isEmpty() -> Message(
                title = stringResource(R.string.transfer_no_receiver_title),
                text = stringResource(R.string.transfer_no_receiver_text),
                modifier = modifier,
            ) {
                Button(onClick = onAddChild, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.children_add))
                }
            }
            state.step == TransferStep.SELECT -> SelectStep(
                state = state,
                childLabel = child,
                rows = rows,
                listState = listState,
                onSelect = viewModel::select,
                onToggleOpen = viewModel::toggleOpen,
                onNext = viewModel::goToChoice,
                modifier = modifier,
            )
            state.step == TransferStep.CHOOSE -> ChooseStep(
                state = state,
                onReceiver = viewModel::chooseReceiver,
                onMode = viewModel::preview,
                modifier = modifier,
            )
            else -> PreviewStep(
                state = state,
                isWorking = viewModel.confirmed != null,
                onConfirm = viewModel::confirm,
                modifier = modifier,
            )
        }
    }
}

/** What the parents have just done, for as long as they stay here, with the button to undo it. */
@Composable
private fun FinishedStep(finished: Finished, onUndo: () -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val receiver = childLabel(finished.receiver)
    val count = finished.transfer.plan.lines.size
    val title = when {
        finished.isUndone -> stringResource(R.string.transfer_undone)
        finished.transfer.mode == TransferMode.COPY ->
            pluralStringResource(R.plurals.transfer_copied, count, count, receiver)
        else -> pluralStringResource(R.plurals.transfer_moved, count, count, receiver)
    }
    val text = when {
        !finished.isUndone -> null
        finished.leftAlone == 0 -> stringResource(R.string.transfer_undone_text)
        else -> pluralStringResource(
            R.plurals.transfer_undone_except,
            finished.leftAlone,
            finished.leftAlone,
            receiver,
        )
    }
    Message(title = title, text = text, modifier = modifier, showTick = !finished.isUndone) {
        val buttonModifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
        Button(onClick = onDone, modifier = buttonModifier) {
            Text(stringResource(R.string.transfer_done))
        }
        if (!finished.isUndone) {
            OutlinedButton(onClick = onUndo, modifier = buttonModifier) {
                Text(stringResource(R.string.transfer_undo))
            }
        }
    }
}

/** A short text in the middle of the screen, with [buttons] below it. */
@Composable
private fun Message(
    title: String,
    modifier: Modifier = Modifier,
    text: String? = null,
    showTick: Boolean = false,
    buttons: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
    ) {
        if (showTick) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.secondaryContainer) {
                Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
        }
        // TalkBack reads it out when it appears: the button that led here is gone.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            if (text != null) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        buttons()
    }
}
