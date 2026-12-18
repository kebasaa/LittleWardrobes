package io.github.kebasaa.littlewardrobes.ui.inventory.customise

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.reference.CatalogueNames
import io.github.kebasaa.littlewardrobes.ui.inventory.components.rememberCatalogueNames

/**
 * A screen of the inventory of [childId] with the dialogs to rename, note and remove, and the
 * message to undo a removal or a neutral mark at its bottom. [content] gets what its menus call.
 *
 * @param messagePadding keeps the message above a floating button.
 */
@Composable
internal fun CustomiseHost(
    childId: String,
    modifier: Modifier = Modifier,
    messagePadding: Dp = 0.dp,
    content: @Composable (CustomiseViewModel) -> Unit,
) {
    // One for each child, so that the message does not stay when the parents switch to another.
    val viewModel: CustomiseViewModel =
        viewModel(key = "customise-$childId", factory = CustomiseViewModel.Factory)
    val messages = remember { SnackbarHostState() }
    Box(modifier) {
        content(viewModel)
        SnackbarHost(
            hostState = messages,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = messagePadding),
        )
    }

    viewModel.removed?.let { removed ->
        UndoMessage(
            messages = messages,
            change = removed,
            text = stringResource(R.string.customise_removed, subjectName(removed.subject)),
            onUndo = { viewModel.undo(removed) },
            onGone = { viewModel.forget(removed) },
        )
    }
    viewModel.marked?.let { marked ->
        UndoMessage(
            messages = messages,
            change = marked,
            text = stringResource(
                if (marked.isNeutral) R.string.suggestion_neutral_marked else R.string.suggestion_neutral_removed,
            ),
            onUndo = { viewModel.undo(marked) },
            onGone = { viewModel.forget(marked) },
        )
    }

    when (val dialog = viewModel.dialog) {
        null -> Unit
        is CustomiseDialog.Rename -> RenameDialog(
            subject = dialog.subject,
            onRename = { viewModel.rename(dialog.subject, it) },
            onDismiss = viewModel::closeDialog,
        )
        is CustomiseDialog.Note -> NoteDialog(
            about = dialog,
            onSave = { viewModel.saveNote(dialog, it) },
            onDismiss = viewModel::closeDialog,
        )
        is CustomiseDialog.Neutral -> NeutralDialog(
            about = dialog,
            onSave = { viewModel.saveNeutral(dialog, it) },
            onDismiss = viewModel::closeDialog,
        )
        is CustomiseDialog.Remove -> RemoveDialog(
            subject = dialog.subject,
            onRemoveHere = { viewModel.removeFrom(dialog.subject, dialog.place) },
            onRemoveEverywhere = { viewModel.removeFrom(dialog.subject, place = null) },
            onDismiss = viewModel::closeDialog,
        )
    }
}

/** Says once for each [change] what was done, with "Undo". */
@Composable
private fun UndoMessage(
    messages: SnackbarHostState,
    change: Any,
    text: String,
    onUndo: () -> Unit,
    onGone: () -> Unit,
) {
    val undo = stringResource(R.string.customise_undo)
    LaunchedEffect(change) {
        when (messages.showSnackbar(text, actionLabel = undo, duration = SnackbarDuration.Long)) {
            SnackbarResult.ActionPerformed -> onUndo()
            SnackbarResult.Dismissed -> onGone()
        }
    }
}

/** The name the parents see: their own, else the one in the catalogue. */
@Composable
internal fun subjectName(subject: Subject): String =
    subject.customName?.takeIf { it.isNotBlank() }
        ?: standardName(subject)
        ?: stringResource(R.string.inventory_unknown_name)

/**
 * The name in the catalogue. Null for the parents' own ones, and for a key that only a newer version
 * of the app on another phone knows.
 */
@Composable
internal fun standardName(subject: Subject): String? {
    val names = rememberCatalogueNames()
    return remember(subject.level, subject.builtInKey, names) { names.standardName(subject) }
}

private fun CatalogueNames.standardName(subject: Subject): String? {
    val key = subject.builtInKey ?: return null
    return try {
        when (subject.level) {
            Subject.Level.ITEM -> item(key)
            Subject.Level.CATEGORY -> category(key)
        }
    } catch (_: IllegalArgumentException) {
        null
    }
}
