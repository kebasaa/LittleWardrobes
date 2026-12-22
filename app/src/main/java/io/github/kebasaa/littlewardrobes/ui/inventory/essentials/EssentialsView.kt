package io.github.kebasaa.littlewardrobes.ui.inventory.essentials

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.common.AddPlace
import io.github.kebasaa.littlewardrobes.ui.common.AddsTo
import io.github.kebasaa.littlewardrobes.ui.inventory.AddItemsRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.InventoryLinks
import io.github.kebasaa.littlewardrobes.ui.inventory.categoryActions
import io.github.kebasaa.littlewardrobes.ui.inventory.components.EmptyInventory
import io.github.kebasaa.littlewardrobes.ui.inventory.components.InventoryFrame
import io.github.kebasaa.littlewardrobes.ui.inventory.components.InventoryLineHandler
import io.github.kebasaa.littlewardrobes.ui.inventory.components.InventoryPage
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SeasonLines
import io.github.kebasaa.littlewardrobes.ui.inventory.lineActions

/** The everyday essentials of a child by category (ESS-02): the same rows as the clothing, without sizes or seasons. */
@Composable
internal fun EssentialsView(
    childId: String,
    links: InventoryLinks,
    frame: InventoryFrame,
    modifier: Modifier = Modifier,
    viewModel: EssentialsViewModel = viewModel(
        key = "essentials-$childId",
        factory = EssentialsViewModel.factory(childId),
    ),
) {
    val state by viewModel.lines.collectAsStateWithLifecycle()
    val lines = state ?: return
    val sections = remember(lines) { listOf(SeasonLines(season = null, lines = lines)) }

    val addItems = AddItemsRoute(childId)
    AddsTo(
        AddPlace(
            route = addItems,
            clothes = AddPlace.ClothesLook(
                title = R.string.inventory_essentials,
                detail = stringResource(R.string.add_essentials_detail),
                illustration = "ill_category_bath",
            ),
        ),
    )
    val onAddItems = links.onAddItems?.let { open -> { open(addItems) } }

    InventoryPage(
        frame = frame,
        sections = sections,
        openedFor = "essentials",
        handler = InventoryLineHandler(
            onChangeHave = viewModel::changeHave,
            onChangeWant = viewModel::changeWant,
            actions = { line -> links.lineActions(line) },
        ),
        place = { null },
        onAddItems = onAddItems,
        modifier = modifier,
        categoryActions = { links.categoryActions(it) },
        empty = {
            EmptyInventory(
                illustration = "ill_category_bath",
                text = stringResource(R.string.essentials_empty_text),
                onAddItems = onAddItems,
            )
        },
    ) {
        item(key = "note") {
            Text(
                text = stringResource(R.string.add_essentials_detail),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 4.dp),
            )
        }
    }
}
