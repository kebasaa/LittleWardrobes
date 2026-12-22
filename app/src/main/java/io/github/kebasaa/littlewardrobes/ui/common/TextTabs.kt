package io.github.kebasaa.littlewardrobes.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * The parts of a page as words, the shown one underlined: Clothes, Shoes and Essentials, the kinds of entries of the
 * timeline, the values of the growth charts, the areas of the milestones. They scroll to the side if there is no room
 * for all of them, and the shown one is always in view, also when it was changed by swiping the page.
 */
@Composable
internal fun <T> TextTabs(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (T) -> String,
) {
    val scroll = rememberScrollState()
    val margin = with(LocalDensity.current) { MARGIN.roundToPx() }
    // From where to where each tab reaches, with the margin.
    val places = remember { mutableStateMapOf<Int, IntRange>() }
    val place = places[options.indexOf(selected)]
    // Not with a BringIntoViewRequester: that would also scroll the page that these tabs are on.
    LaunchedEffect(place) {
        when {
            place == null -> Unit
            place.first < scroll.value -> scroll.animateScrollTo(place.first)
            place.last > scroll.value + scroll.viewportSize -> scroll.animateScrollTo(place.last - scroll.viewportSize)
        }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .horizontalScroll(scroll)
            // The words have 8 dp on each side, for a touch target that is wide enough.
            .padding(horizontal = MARGIN)
            .selectableGroup(),
    ) {
        options.forEachIndexed { index, option ->
            TextTab(
                label = label(option),
                selected = option == selected,
                onClick = { onSelect(option) },
                modifier = Modifier.onPlaced { tab ->
                    val start = tab.positionInParent().x.roundToInt()
                    places[index] = start..start + tab.size.width + 2 * margin
                },
            )
        }
    }
}

private val MARGIN = 8.dp

@Composable
private fun TextTab(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .width(IntrinsicSize.Max)
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) colors.onSurface else colors.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(vertical = 10.dp),
        )
        if (selected) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(colors.primary, MaterialTheme.shapes.extraSmall),
            )
        }
    }
}
