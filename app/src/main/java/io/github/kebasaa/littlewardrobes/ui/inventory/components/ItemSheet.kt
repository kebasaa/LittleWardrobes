package io.github.kebasaa.littlewardrobes.ui.inventory.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.repo.neutralMark
import io.github.kebasaa.littlewardrobes.ui.common.AppSheet
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.MenuAction
import io.github.kebasaa.littlewardrobes.ui.common.NoteText
import io.github.kebasaa.littlewardrobes.ui.common.SheetTitle

/**
 * What can be done with an item, in its [ItemSheet]. Null for what is not possible here.
 *
 * @property edit renames it, or changes an own item.
 */
internal class LineActions(
    val edit: MenuAction? = null,
    val note: MenuAction? = null,
    val transfer: MenuAction? = null,
    val remove: MenuAction? = null,
    val neutral: NeutralMarking? = null,
)

/**
 * The neutral mark of clothes (XFER-08), which can then be handed down to a sibling of any gender.
 *
 * @property onMark for all pieces, or for none.
 * @property onPieces for so many of the pieces; null if there is only the choice between all and none.
 */
internal class NeutralMarking(val onMark: (Boolean) -> Unit, val onPieces: ((Int) -> Unit)? = null)

/**
 * An item from the wardrobe, opened with a tap on its row: how many the parents have and want, which of them are
 * neutral, the note, and what else can be done with it. A phone with viewing only shows it without the buttons.
 *
 * @param place where it is, e.g. "Size 80 · All year round"; null for an essential.
 */
@Composable
internal fun ItemSheet(
    line: InventoryLineDetails,
    place: String?,
    actions: LineActions,
    onChangeHave: (Int) -> Unit,
    onChangeWant: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val name = itemName(line)
    val have = line.line.haveCount
    val want = line.line.wantCount
    val note = line.line.note?.takeIf { it.isNotBlank() }
    AppSheet(
        title = name,
        onClose = onClose,
        header = { title ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                ItemIllustration(line.illustrationKey, size = 88.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    SheetTitle(title)
                    if (place != null) {
                        Text(
                            text = place,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
    ) { closeAnd ->
        Column {
            SheetRow(stringResource(R.string.inventory_have)) {
                SheetStepper(
                    count = have,
                    onChange = onChangeHave,
                    lessDescription = stringResource(R.string.inventory_have_less, name, have),
                    moreDescription = stringResource(R.string.inventory_have_more, name, have),
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SheetRow(stringResource(R.string.inventory_want)) {
                SheetStepper(
                    count = want,
                    onChange = onChangeWant,
                    lessDescription = stringResource(R.string.inventory_want_less, name, want),
                    moreDescription = stringResource(R.string.inventory_want_more, name, want),
                )
            }
            NeutralRow(line, actions.neutral)
        }
        if (note != null) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                NoteText(note, Modifier.padding(14.dp))
            }
        }
        if (LocalCanChange.current) SheetButtons(actions, closeAnd)
    }
}

/** With several pieces how many of them are neutral, else a switch. Also shows a mark that cannot be changed here. */
@Composable
private fun NeutralRow(line: InventoryLineDetails, marking: NeutralMarking?) {
    val mark = line.line.neutralMark
    val canChange = LocalCanChange.current && marking != null
    if (!canChange && !mark.isMarked) return
    val have = line.line.haveCount
    val label = stringResource(R.string.suggestion_neutral_for_siblings)
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    val onPieces = marking?.onPieces
    when {
        marking == null || !canChange -> SheetRow(label) {
            Text(neutralLabel(mark, have).orEmpty(), style = MaterialTheme.typography.titleMedium)
        }
        onPieces != null && have > 0 -> SheetRow(label) {
            val neutral = mark.piecesOf(have)
            SheetStepper(
                count = neutral,
                onChange = { onPieces(neutral + it) },
                lessDescription = pluralStringResource(R.plurals.suggestion_neutral_less, neutral, neutral),
                moreDescription = pluralStringResource(R.plurals.suggestion_neutral_more, neutral, neutral),
                range = 0..have,
            )
        }
        else -> SheetRow(
            label = label,
            modifier = Modifier.toggleable(
                value = mark.isMarked,
                role = Role.Switch,
                onValueChange = marking.onMark,
            ),
        ) {
            // The row handles the tap.
            Switch(checked = mark.isMarked, onCheckedChange = null)
        }
    }
}

@Composable
private fun SheetRow(label: String, modifier: Modifier = Modifier, value: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        value()
    }
}

@Composable
private fun SheetStepper(
    count: Int,
    onChange: (Int) -> Unit,
    lessDescription: String,
    moreDescription: String,
    range: IntRange = 0..Int.MAX_VALUE,
) {
    CountStepper(
        count = count,
        onChange = onChange,
        lessDescription = lessDescription,
        moreDescription = moreDescription,
        range = range,
        circle = 40.dp,
    ) {
        Text(count.toString(), style = MaterialTheme.typography.headlineMedium.copy(lineHeight = 32.sp))
    }
}

@Composable
private fun SheetButtons(actions: LineActions, closeAnd: (() -> Unit) -> Unit) {
    // With large text they go below each other.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        val size = Modifier.heightIn(min = 48.dp)
        actions.transfer?.let { action ->
            Button(onClick = { closeAnd(action.onClick) }, modifier = size) { Text(stringResource(action.label)) }
        }
        listOfNotNull(actions.edit, actions.note, actions.remove).forEach { action ->
            OutlinedButton(onClick = { closeAnd(action.onClick) }, modifier = size) {
                Text(stringResource(action.label))
            }
        }
    }
}
