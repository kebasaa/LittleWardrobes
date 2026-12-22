package io.github.kebasaa.littlewardrobes.ui.inventory.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.repo.SizeStatus
import io.github.kebasaa.littlewardrobes.reference.sizes.InventorySize
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot
import io.github.kebasaa.littlewardrobes.ui.common.MenuAction
import io.github.kebasaa.littlewardrobes.ui.common.RailTag
import io.github.kebasaa.littlewardrobes.ui.common.SizeRail

/** A size to choose, with how many pieces are still needed in it. */
data class SizeOption(val slot: SizeSlot, val missingCount: Int)

/** The sizes that matter now, by their keys: the one in use and the next one to prepare (PRED-03). */
data class SizeMarks(val current: String, val next: String?, val isSetByParents: Boolean)

internal val SizeStatus.marks: SizeMarks get() = SizeMarks(current.key, next?.key, isSetByParents)

/**
 * All sizes as tags on the clothes rail, smallest first, in the child's own size system. It starts with the
 * selected size in view, and with the next larger ones behind it (PRED-03). A dot marks the sizes in which
 * something is still needed.
 *
 * @param marks the size in use now and the next one get a word on their tags.
 * @param onPage in a form: on the page's own background, with the selected size in both size systems below
 *   (SIZE-03). The wardrobe says it itself.
 * @param actions what a long press on a size offers. Without any, a long press does nothing.
 */
@Composable
internal fun SizeSelector(
    sizes: List<SizeOption>,
    selected: SizeSlot,
    system: SizeSystem,
    onSelect: (SizeSlot) -> Unit,
    modifier: Modifier = Modifier,
    marks: SizeMarks? = null,
    onPage: Boolean = false,
    actions: (SizeSlot) -> List<MenuAction> = { emptyList() },
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SizeRail(
            tags = sizes.map { sizeTag(it.slot, system, marks, it.missingCount) },
            selectedKey = selected.key,
            onSelect = { key -> sizes.firstOrNull { it.slot.key == key }?.let { onSelect(it.slot) } },
            onPage = onPage,
            actions = { key -> sizes.firstOrNull { it.slot.key == key }?.let { actions(it.slot) }.orEmpty() },
        )
        if (onPage) SelectedSize(selected, system)
    }
}

/** A clothing size on the rail or on the card of a child. */
@Composable
internal fun sizeTag(slot: SizeSlot, system: SizeSystem, marks: SizeMarks?, missingCount: Int = 0): RailTag {
    val label = sizeLabel(slot, system)
    val isNow = marks?.current == slot.key
    val isNext = marks?.next == slot.key
    val mark = when {
        isNow -> stringResource(R.string.prediction_mark_now)
        isNext -> stringResource(R.string.prediction_mark_next)
        else -> null
    }
    val markDescription = when {
        isNow && marks?.isSetByParents == true -> stringResource(R.string.prediction_mark_now_set_description)
        isNow -> stringResource(R.string.prediction_mark_now_description)
        isNext -> stringResource(R.string.prediction_mark_next_description)
        else -> null
    }
    return RailTag(
        key = slot.key,
        label = label.primary,
        mark = mark,
        isEstimate = isNext || (isNow && marks?.isSetByParents == false),
        description = listOfNotNull(
            stringResource(R.string.inventory_size_description, label.primary, label.secondary),
            missingDescription(missingCount),
            markDescription,
        ).joinToString(", "),
        isIncomplete = missingCount > 0,
    )
}

/** Below a rail in a form: the selected size in both size systems. */
@Composable
internal fun SelectedSize(size: InventorySize, system: SizeSystem) {
    Text(
        text = sizeHeading(size, system),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
internal fun missingDescription(missingCount: Int): String? =
    if (missingCount > 0) pluralStringResource(R.plurals.inventory_still_needed, missingCount, missingCount) else null
