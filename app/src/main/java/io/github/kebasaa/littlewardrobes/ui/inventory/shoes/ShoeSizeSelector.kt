package io.github.kebasaa.littlewardrobes.ui.inventory.shoes

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.ShoeSizeStatus
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSize
import io.github.kebasaa.littlewardrobes.ui.common.ActionsDropdown
import io.github.kebasaa.littlewardrobes.ui.common.MenuAction
import io.github.kebasaa.littlewardrobes.ui.inventory.components.NeededDot
import io.github.kebasaa.littlewardrobes.ui.inventory.components.missingDescription
import io.github.kebasaa.littlewardrobes.ui.inventory.components.shoeSizeLabel

/** A shoe size to choose, with how many pairs are still needed in it. */
data class ShoeSizeOption(val size: ShoeSize, val missingCount: Int)

/**
 * All shoe sizes in a row, smallest first: the EU size on top, UK and US below. It starts with the selected size
 * at the edge. A dot marks the sizes in which something is still needed, and "Now" the size the child wears, in
 * italics if it is estimated from the foot length (GEN-02).
 *
 * @param current the size worn now; null if it is not known, and then no size gets a word below it.
 * @param actions what a long press on a size offers. Without any, a long press does nothing.
 */
@Composable
fun ShoeSizeSelector(
    sizes: List<ShoeSizeOption>,
    selected: ShoeSize,
    onSelect: (ShoeSize) -> Unit,
    modifier: Modifier = Modifier,
    current: ShoeSizeStatus? = null,
    actions: (ShoeSize) -> List<MenuAction> = { emptyList() },
) {
    val selectedIndex = sizes.indexOfFirst { it.size.key == selected.key }.coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex)
    // The size can also change by itself, e.g. when the parents have set a new one.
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
        items(sizes, key = { it.size.key }) { option ->
            val isCurrent = current?.size?.key == option.size.key
            val mark = when {
                !isCurrent -> null
                current?.isEstimate == true -> stringResource(R.string.prediction_mark_now_description)
                else -> stringResource(R.string.prediction_mark_now_set_description)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ShoeSizeTile(
                    option = option,
                    selected = option.size.key == selected.key,
                    markDescription = mark,
                    onClick = { onSelect(option.size) },
                    actions = actions(option.size),
                )
                // Below every size, so that the row keeps its height while it is scrolled.
                if (current != null) NowCaption(isCurrent, isEstimate = current.isEstimate)
            }
        }
    }
}

/** "Now", in italics if it is an estimate. TalkBack reads it with the size. */
@Composable
private fun NowCaption(isCurrent: Boolean, isEstimate: Boolean) {
    Text(
        text = if (isCurrent) stringResource(R.string.prediction_mark_now) else "",
        style = MaterialTheme.typography.labelSmall,
        fontStyle = if (isEstimate) FontStyle.Italic else null,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(top = 2.dp)
            .clearAndSetSemantics {},
    )
}

@Composable
private fun ShoeSizeTile(
    option: ShoeSizeOption,
    selected: Boolean,
    markDescription: String?,
    onClick: () -> Unit,
    actions: List<MenuAction>,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val label = shoeSizeLabel(option.size)
    val description = listOfNotNull(
        stringResource(R.string.shoes_size_description, label.primary, label.secondary),
        missingDescription(option.missingCount),
        markDescription,
    ).joinToString(", ")
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainerLow)
            .combinedClickable(
                role = Role.RadioButton,
                onLongClickLabel = stringResource(R.string.inventory_size_actions),
                onLongClick = if (actions.isEmpty()) null else ({ menuOpen = true }),
                onClick = onClick,
            )
            .semantics {
                this.selected = selected
                contentDescription = description
            },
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
        ActionsDropdown(actions, expanded = menuOpen, onDismiss = { menuOpen = false })
    }
}
