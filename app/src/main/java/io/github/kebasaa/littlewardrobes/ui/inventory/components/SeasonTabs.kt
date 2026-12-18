package io.github.kebasaa.littlewardrobes.ui.inventory.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.reference.inventory.Season

/** A season to choose, with how many pieces are still needed in it. */
data class SeasonOption(val season: Season, val missingCount: Int)

/** The seasons within a size (SEA-01, SEA-02). A dot marks those with something still needed. */
@Composable
fun SeasonTabs(
    seasons: List<SeasonOption>,
    selected: Season,
    onSelect: (Season) -> Unit,
    modifier: Modifier = Modifier,
) {
    SecondaryScrollableTabRow(
        selectedTabIndex = seasons.indexOfFirst { it.season == selected }.coerceAtLeast(0),
        edgePadding = 8.dp,
        divider = {},
        modifier = modifier,
    ) {
        seasons.forEach { option ->
            val label = stringResource(option.season.labelRes)
            val description = listOfNotNull(label, missingDescription(option.missingCount)).joinToString(", ")
            Tab(
                selected = option.season == selected,
                onClick = { onSelect(option.season) },
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { contentDescription = description },
                text = {
                    Row {
                        Text(label)
                        if (option.missingCount > 0) NeededDot(Modifier.padding(start = 4.dp, top = 2.dp))
                    }
                },
            )
        }
    }
}
