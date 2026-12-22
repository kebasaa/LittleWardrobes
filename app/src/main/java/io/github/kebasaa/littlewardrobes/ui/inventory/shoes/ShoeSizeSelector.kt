package io.github.kebasaa.littlewardrobes.ui.inventory.shoes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.repo.ShoeSizeStatus
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSize
import io.github.kebasaa.littlewardrobes.ui.common.MenuAction
import io.github.kebasaa.littlewardrobes.ui.common.RailTag
import io.github.kebasaa.littlewardrobes.ui.common.SizeRail
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SelectedSize
import io.github.kebasaa.littlewardrobes.ui.inventory.components.missingDescription
import io.github.kebasaa.littlewardrobes.ui.inventory.components.shoeSizeLabel

/** A shoe size to choose, with how many pairs are still needed in it. */
data class ShoeSizeOption(val size: ShoeSize, val missingCount: Int)

/**
 * All shoe sizes as tags on the clothes rail, smallest first, with the EU size. It starts with the selected size in
 * view. A dot marks the sizes in which something is still needed, and "now" the size the child wears, in italics if
 * it is estimated from the foot length (GEN-02).
 *
 * @param current the size worn now; null if it is not known, and then no size gets a word on its tag.
 * @param onPage in a form: on the page's own background, with the UK and US sizes of the selected one below. The
 *   wardrobe says them itself.
 * @param actions what a long press on a size offers. Without any, a long press does nothing.
 */
@Composable
internal fun ShoeSizeSelector(
    sizes: List<ShoeSizeOption>,
    selected: ShoeSize,
    onSelect: (ShoeSize) -> Unit,
    modifier: Modifier = Modifier,
    current: ShoeSizeStatus? = null,
    onPage: Boolean = false,
    actions: (ShoeSize) -> List<MenuAction> = { emptyList() },
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SizeRail(
            tags = sizes.map { shoeSizeTag(it, current) },
            selectedKey = selected.key,
            onSelect = { key -> sizes.firstOrNull { it.size.key == key }?.let { onSelect(it.size) } },
            onPage = onPage,
            actions = { key -> sizes.firstOrNull { it.size.key == key }?.let { actions(it.size) }.orEmpty() },
        )
        // Shoes have one size system for all children.
        if (onPage) SelectedSize(selected, SizeSystem.EU)
    }
}

@Composable
private fun shoeSizeTag(option: ShoeSizeOption, current: ShoeSizeStatus?): RailTag {
    val label = shoeSizeLabel(option.size)
    val isCurrent = current?.size?.key == option.size.key
    val isEstimate = isCurrent && current?.isEstimate == true
    val mark = when {
        !isCurrent -> null
        isEstimate -> stringResource(R.string.prediction_mark_now_description)
        else -> stringResource(R.string.prediction_mark_now_set_description)
    }
    return RailTag(
        key = option.size.key,
        label = option.size.euSize.toString(),
        mark = if (isCurrent) stringResource(R.string.prediction_mark_now) else null,
        isEstimate = isEstimate,
        description = listOfNotNull(
            stringResource(R.string.shoes_size_description, label.primary, label.secondary),
            missingDescription(option.missingCount),
            mark,
        ).joinToString(", "),
        isIncomplete = option.missingCount > 0,
    )
}
