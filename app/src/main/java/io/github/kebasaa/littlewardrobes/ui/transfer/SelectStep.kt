package io.github.kebasaa.littlewardrobes.ui.transfer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.repo.neutralMark
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.ui.inventory.components.ItemIllustration
import io.github.kebasaa.littlewardrobes.ui.inventory.components.categoryName
import io.github.kebasaa.littlewardrobes.ui.inventory.components.itemName
import io.github.kebasaa.littlewardrobes.ui.inventory.components.labelRes
import io.github.kebasaa.littlewardrobes.ui.inventory.components.neutralLabel
import io.github.kebasaa.littlewardrobes.ui.inventory.components.neutralOnlyText
import io.github.kebasaa.littlewardrobes.ui.inventory.components.sizeLabel

/** From the top, about as many as are in sight on a small phone. */
private const val ROWS_IN_SIGHT = 4

/**
 * The first step: the whole inventory with check boxes, at every level of XFER-01. Sizes and essentials
 * categories can be opened to select single items.
 *
 * @param rows of the list, see [SelectionTree.rows].
 * @param onSelect selects or clears the lines with these IDs.
 */
@Composable
internal fun SelectStep(
    state: TransferState,
    childLabel: String,
    rows: List<SelectionRow>,
    listState: LazyListState,
    onSelect: (lineIds: List<String>, isSelected: Boolean) -> Unit,
    onToggleOpen: (rowKey: String) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier.weight(1f),
        ) {
            item(key = "from") {
                Text(
                    text = stringResource(R.string.transfer_from, childLabel),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            items(rows, key = { it.key }, contentType = { it::class }) { row ->
                SelectionRowContent(row, state, onSelect, onToggleOpen)
            }
        }
        BottomBar {
            Text(
                text = pluralStringResource(R.plurals.transfer_selected, state.selected.size, state.selected.size),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Button(
                onClick = onNext,
                enabled = state.selected.isNotEmpty(),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.transfer_next))
            }
        }
    }
}

/**
 * Where the list starts: at the first size or category with something selected, unless that is in sight
 * anyway. One more than its place in [rows], because of the text above them.
 */
internal fun startIndex(rows: List<SelectionRow>, selected: Set<String>): Int {
    val index = rows.indexOfFirst { row ->
        val node = when (row) {
            is SelectionRow.Size -> row.node
            is SelectionRow.Category -> row.node
            else -> null
        }
        node != null && node.lineIds.any { it in selected }
    }
    return if (index < ROWS_IN_SIGHT) 0 else index + 1
}

/** Stays below the list; with large text its content takes two rows. */
@Composable
internal fun BottomBar(content: @Composable () -> Unit) {
    Column {
        HorizontalDivider()
        FlowRow(
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun SelectionRowContent(
    row: SelectionRow,
    state: TransferState,
    onSelect: (List<String>, Boolean) -> Unit,
    onToggleOpen: (String) -> Unit,
) {
    val selected = state.selected
    val typography = MaterialTheme.typography
    when (row) {
        is SelectionRow.Kind -> CheckRow(
            title = stringResource(
                when (row.kind) {
                    InventoryKind.CLOTHING -> R.string.inventory_clothing
                    InventoryKind.ESSENTIAL -> R.string.inventory_essentials
                },
            ),
            style = typography.titleLarge,
            lineIds = row.lineIds,
            selected = selected,
            onSelect = onSelect,
        )
        is SelectionRow.AllSizes -> SeasonsInAllSizes(row.seasons, selected, onSelect)
        is SelectionRow.Size -> {
            val label = sizeLabel(row.node.size, state.child.sizeSystem)
            CheckRow(
                title = stringResource(R.string.inventory_size_heading, label.primary, label.secondary),
                style = typography.titleMedium,
                lineIds = row.node.lineIds,
                selected = selected,
                onSelect = onSelect,
                isOpen = row.isOpen,
                onToggleOpen = { onToggleOpen(row.key) },
            )
        }
        is SelectionRow.InSeason -> CheckRow(
            title = stringResource(row.node.season.labelRes),
            style = typography.titleSmall,
            lineIds = row.node.lineIds,
            selected = selected,
            onSelect = onSelect,
            showCount = false,
        )
        is SelectionRow.Category -> CheckRow(
            title = categoryName(row.node.lines.first()),
            // A category of essentials is at the level of a size, one of clothing within a season.
            style = if (row.isOpen == null) typography.labelLarge else typography.titleMedium,
            lineIds = row.node.lineIds,
            selected = selected,
            onSelect = onSelect,
            showCount = row.isOpen != null,
            isOpen = row.isOpen,
            onToggleOpen = { onToggleOpen(row.key) },
        )
        is SelectionRow.Line -> LineRow(row.line, row.line.line.id in selected, state.neutralOnly, onSelect)
    }
}

@Composable
private fun SeasonsInAllSizes(
    seasons: Map<Season, List<String>>,
    selected: Set<String>,
    onSelect: (List<String>, Boolean) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text(
            text = stringResource(R.string.transfer_all_sizes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            seasons.forEach { (season, lineIds) ->
                val isSelected = selected.containsAll(lineIds)
                val label = stringResource(season.labelRes)
                val inAllSizes = stringResource(R.string.transfer_all_sizes_description, label)
                val count = countText(lineIds, selected)
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelect(lineIds, !isSelected) },
                    label = { Text(label) },
                    leadingIcon = if (isSelected) ({ ChipTick() }) else null,
                    modifier = Modifier.semantics { contentDescription = "$inAllSizes, $count" },
                )
            }
        }
    }
}

@Composable
private fun ChipTick() {
    Icon(
        painter = painterResource(R.drawable.ic_check),
        contentDescription = null,
        modifier = Modifier.size(18.dp),
    )
}

/**
 * A group of lines with a check box, which is half ticked if only some of them are selected. A tap
 * selects the rest, or clears them if all are selected.
 *
 * @param showCount how many lines there are, or how many of them are selected. TalkBack says it anyway.
 * @param isOpen null if the group cannot be opened.
 */
@Composable
private fun CheckRow(
    title: String,
    style: TextStyle,
    lineIds: List<String>,
    selected: Set<String>,
    onSelect: (List<String>, Boolean) -> Unit,
    showCount: Boolean = true,
    isOpen: Boolean? = null,
    onToggleOpen: () -> Unit = {},
) {
    val count = countText(lineIds, selected)
    val toggleState = toggleState(lineIds, selected)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .triStateToggleable(
                    state = toggleState,
                    role = Role.Checkbox,
                    onClick = { onSelect(lineIds, toggleState != ToggleableState.On) },
                )
                .semantics { contentDescription = "$title, $count" }
                .heightIn(min = if (showCount) 56.dp else 48.dp)
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            // The row handles the tap; the box only shows the state.
            TriStateCheckbox(state = toggleState, onClick = null)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = style)
                if (showCount) {
                    Text(
                        text = count,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (isOpen != null) OpenButton(title, isOpen, onToggleOpen)
    }
}

/** The arrow that shows or hides what is in a group. */
@Composable
internal fun OpenButton(groupTitle: String, isOpen: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            painter = painterResource(R.drawable.ic_keyboard_arrow_down),
            contentDescription = stringResource(
                if (isOpen) R.string.transfer_hide_items else R.string.transfer_show_items,
                groupTitle,
            ),
            modifier = Modifier.rotate(if (isOpen) 180f else 0f),
        )
    }
}

@Composable
private fun LineRow(
    line: InventoryLineDetails,
    isSelected: Boolean,
    neutralOnly: Boolean,
    onSelect: (List<String>, Boolean) -> Unit,
) {
    val have = line.line.haveCount
    val want = line.line.wantCount
    val name = itemName(line)
    val counts = stringResource(R.string.inventory_have_want_description, have, want)
    val mark = line.line.neutralMark
    val neutral = if (neutralOnly && mark.isMarked && !mark.coversAll(have)) {
        neutralOnlyText(mark.piecesOf(have), have)
    } else {
        neutralLabel(mark, have)
    }
    val description = listOfNotNull(name, counts, neutral).joinToString(", ")
    val toggleState = ToggleableState(isSelected)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .triStateToggleable(
                state = toggleState,
                role = Role.Checkbox,
                onClick = { onSelect(listOf(line.line.id), !isSelected) },
            )
            .semantics { contentDescription = description }
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        TriStateCheckbox(state = toggleState, onClick = null)
        Spacer(Modifier.width(16.dp))
        ItemIllustration(line.illustrationKey, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            if (neutral != null) {
                Text(
                    text = neutral,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.inventory_have_want, have, want),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun toggleState(lineIds: List<String>, selected: Set<String>): ToggleableState =
    when (lineIds.count { it in selected }) {
        0 -> ToggleableState.Off
        lineIds.size -> ToggleableState.On
        else -> ToggleableState.Indeterminate
    }

/** "5 items" while none is selected, then "2 of 5 selected". */
@Composable
private fun countText(lineIds: List<String>, selected: Set<String>): String {
    val count = lineIds.count { it in selected }
    return if (count == 0) {
        pluralStringResource(R.plurals.transfer_items, lineIds.size, lineIds.size)
    } else {
        pluralStringResource(R.plurals.transfer_selected_of, lineIds.size, count, lineIds.size)
    }
}
