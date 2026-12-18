package io.github.kebasaa.littlewardrobes.ui.inventory.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot

/** A size to choose, with how many pieces are still needed in it. */
data class SizeOption(val slot: SizeSlot, val missingCount: Int)

/**
 * All sizes in a row, smallest first, each with the child's own size system on top and the other
 * one below (SIZE-03). It starts with the selected size at the edge, so that this one and the next
 * larger ones are in view (PRED-03). A dot marks the sizes in which something is still needed.
 */
@Composable
fun SizeSelector(
    sizes: List<SizeOption>,
    selected: SizeSlot,
    system: SizeSystem,
    onSelect: (SizeSlot) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedIndex = sizes.indexOfFirst { it.slot.key == selected.key }.coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex)
    // The size can also change by itself, e.g. when the parents have recorded a new one.
    LaunchedEffect(selectedIndex) {
        val visible = listState.layoutInfo.visibleItemsInfo
        if (visible.isNotEmpty() && visible.none { it.index == selectedIndex }) {
            listState.animateScrollToItem(selectedIndex)
        }
    }
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.selectableGroup(),
    ) {
        items(sizes, key = { it.slot.key }) { option ->
            SizeTile(
                option = option,
                selected = option.slot.key == selected.key,
                system = system,
                onClick = { onSelect(option.slot) },
            )
        }
    }
}

@Composable
private fun SizeTile(option: SizeOption, selected: Boolean, system: SizeSystem, onClick: () -> Unit) {
    val label = sizeLabel(option.slot, system)
    val description = listOfNotNull(
        stringResource(R.string.inventory_size_description, label.primary, label.secondary),
        missingDescription(option.missingCount),
    ).joinToString(", ")
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainerLow)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .heightIn(min = 56.dp)
                .widthIn(min = 72.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = label.primary,
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) colors.onPrimaryContainer else colors.onSurface,
            )
            Text(
                text = label.secondary,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
            )
        }
        if (option.missingCount > 0) {
            NeededDot(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
            )
        }
    }
}

/** Marks a size or season in which something is still needed. For TalkBack: [missingDescription]. */
@Composable
internal fun NeededDot(modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(6.dp)
            .background(MaterialTheme.colorScheme.tertiary, CircleShape),
    )
}

@Composable
internal fun missingDescription(missingCount: Int): String? =
    if (missingCount > 0) stringResource(R.string.inventory_still_needed, missingCount) else null
