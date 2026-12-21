package io.github.kebasaa.littlewardrobes.ui.inventory.customise

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.inventory.components.CountStepper

/**
 * Another name for an item or a category (INV-08). [onRename] gets null for the standard name, which
 * only built-in ones have: for those an empty field means it too, for own ones it cannot be saved.
 */
@Composable
internal fun RenameDialog(subject: Subject, onRename: (String?) -> Unit, onDismiss: () -> Unit) {
    val standardName = standardName(subject)
    TextDialog(
        title = stringResource(R.string.customise_rename_title),
        label = stringResource(R.string.customise_name),
        hint = stringResource(R.string.customise_rename_hint),
        initial = subject.customName ?: standardName.orEmpty(),
        isMultiLine = false,
        canSave = { subject.builtInKey != null || it.isNotBlank() },
        onSave = { name -> onRename(name.trim().takeIf { it.isNotEmpty() && it != standardName }) },
        onDismiss = onDismiss,
    ) {
        if (subject.builtInKey != null && subject.customName != null) {
            TextButton(onClick = { onRename(null) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(
                    if (standardName == null) {
                        stringResource(R.string.customise_reset_name)
                    } else {
                        stringResource(R.string.customise_reset_name_to, standardName)
                    },
                )
            }
        }
    }
}

/** A note on a line or a category (INV-10). Saving it empty removes it. */
@Composable
internal fun NoteDialog(about: CustomiseDialog.Note, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    TextDialog(
        title = subjectName(about.subject),
        label = stringResource(R.string.customise_note),
        hint = if (about.isForAllSizes) stringResource(R.string.customise_note_all_sizes) else null,
        initial = about.note.orEmpty(),
        isMultiLine = true,
        canSave = { true },
        onSave = onSave,
        onDismiss = onDismiss,
    )
}

/** A dialog with one text field, ready to type in. [extra] is below the field. */
@Composable
private fun TextDialog(
    title: String,
    label: String,
    hint: String?,
    initial: String,
    isMultiLine: Boolean,
    canSave: (String) -> Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial, selection = TextRange(initial.length)))
    }
    val save = { if (canSave(value.text)) onSave(value.text) }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        // A tap beside the dialog would lose what was typed. The width is the dialog's own: with the one of the
        // platform, a text field in a dialog never comes to rest in the tests (robolectric/robolectric#8460).
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 24.dp),
        title = { Text(title) },
        text = {
            // Scrolls if the keyboard and large text leave little room.
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text(label) },
                    supportingText = if (hint == null) null else ({ Text(hint) }),
                    singleLine = !isMultiLine,
                    minLines = if (isMultiLine) 3 else 1,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = if (isMultiLine) ImeAction.Default else ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus),
                )
                extra()
            }
            LaunchedEffect(focus) { focus.requestFocus() }
        },
        confirmButton = {
            TextButton(onClick = save, enabled = canSave(value.text)) {
                Text(stringResource(R.string.customise_save))
            }
        },
        dismissButton = { CancelButton(onDismiss) },
    )
}

/** How many pieces of a line are neutral (XFER-08). [onSave] gets 0 for none: they are of the child's gender again. */
@Composable
internal fun NeutralDialog(about: CustomiseDialog.Neutral, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    // All of them, until the parents say otherwise.
    var neutral by rememberSaveable { mutableIntStateOf(if (about.neutral > 0) about.neutral else about.have) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(subjectName(about.subject)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.suggestion_neutral_question, about.have))
                CountStepper(
                    count = neutral,
                    onChange = { neutral = (neutral + it).coerceIn(1, about.have) },
                    lessDescription = pluralStringResource(R.plurals.suggestion_neutral_less, neutral, neutral),
                    moreDescription = pluralStringResource(R.plurals.suggestion_neutral_more, neutral, neutral),
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(vertical = 8.dp),
                    range = 1..about.have,
                ) {
                    Text(neutral.toString(), style = MaterialTheme.typography.titleLarge)
                }
                if (about.neutral > 0) {
                    TextButton(onClick = { onSave(0) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(backToGenderText(about.gender)))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(neutral) }) { Text(stringResource(R.string.customise_save)) }
        },
        dismissButton = { CancelButton(onDismiss) },
    )
}

/** Asked only if an item or a category is in more than one size or season (INV-11). */
@Composable
internal fun RemoveDialog(
    subject: Subject,
    onRemoveHere: () -> Unit,
    onRemoveEverywhere: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.customise_remove_title, subjectName(subject))) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.customise_remove_text),
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                RemoveOption(R.string.customise_remove_here, onRemoveHere)
                RemoveOption(R.string.customise_remove_everywhere, onRemoveEverywhere)
            }
        },
        confirmButton = { CancelButton(onDismiss) },
    )
}

@Composable
private fun RemoveOption(@StringRes label: Int, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
    ) {
        // The whole width, so that both options start at the same edge.
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun CancelButton(onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(stringResource(R.string.customise_cancel)) }
}
