package io.github.kebasaa.littlewardrobes.ui.inventory.shoes

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.ui.common.AddPlace
import io.github.kebasaa.littlewardrobes.ui.common.AddsTo
import io.github.kebasaa.littlewardrobes.ui.common.ProfileColorBlock
import io.github.kebasaa.littlewardrobes.ui.inventory.AddItemsRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.InventoryLinks
import io.github.kebasaa.littlewardrobes.ui.inventory.categoryActions
import io.github.kebasaa.littlewardrobes.ui.inventory.components.EmptyInventory
import io.github.kebasaa.littlewardrobes.ui.inventory.components.InventoryFrame
import io.github.kebasaa.littlewardrobes.ui.inventory.components.InventoryLineHandler
import io.github.kebasaa.littlewardrobes.ui.inventory.components.InventoryPage
import io.github.kebasaa.littlewardrobes.ui.inventory.components.headingRes
import io.github.kebasaa.littlewardrobes.ui.inventory.components.shoeSizeLabel
import io.github.kebasaa.littlewardrobes.ui.inventory.lineActions
import io.github.kebasaa.littlewardrobes.ui.inventory.seasonActions
import io.github.kebasaa.littlewardrobes.ui.inventory.sizeActions

/**
 * The shoes of a child by shoe size, season and category (INV-12), as the clothing: counts change with one tap. Below
 * the sizes it says which shoe size the child wears now (INV-14), but not before the birth. There are no reminders and
 * no suggestions to hand down for shoes.
 */
@Composable
internal fun ShoesView(
    childId: String,
    links: InventoryLinks,
    frame: InventoryFrame,
    modifier: Modifier = Modifier,
    viewModel: ShoesViewModel = viewModel(
        key = "shoes-$childId",
        factory = ShoesViewModel.factory(childId),
    ),
) {
    LifecycleResumeEffect(viewModel) {
        viewModel.onOpened()
        onPauseOrDispose {}
    }
    val current by viewModel.state.collectAsStateWithLifecycle()
    val (overview, seasons, status, isBorn) = current ?: return
    val size = overview.size
    val label = shoeSizeLabel(size).primary

    val addItems = AddItemsRoute(childId, size.key, Season.YEAR_ROUND.name)
    AddsTo(
        AddPlace(
            route = addItems,
            clothes = AddPlace.ClothesLook(
                title = R.string.shoes_kind,
                detail = stringResource(R.string.add_clothes_size, label),
                illustration = "ill_category_shoes_everyday",
            ),
        ),
    )
    val onAddItems = links.onAddItems?.let { open -> { open(addItems) } }

    InventoryPage(
        frame = frame,
        sections = seasons,
        openedFor = size.key,
        handler = InventoryLineHandler(
            onChangeHave = viewModel::changeHave,
            onChangeWant = viewModel::changeWant,
            actions = { line -> links.lineActions(line) },
        ),
        place = { season ->
            season?.let { stringResource(R.string.inventory_place, label, stringResource(it.headingRes)) }
        },
        onAddItems = onAddItems,
        modifier = modifier,
        seasonActions = { links.seasonActions(childId, size.key, it) },
        categoryActions = { links.categoryActions(it) },
        empty = {
            EmptyInventory(
                illustration = "ill_category_shoes_everyday",
                text = stringResource(R.string.shoes_empty_text, label),
                onAddItems = onAddItems,
            )
        },
    ) {
        item(key = "sizes") {
            ProfileColorBlock {
                ShoeSizeSelector(
                    sizes = overview.sizes,
                    selected = size,
                    onSelect = viewModel::selectSize,
                    modifier = Modifier.padding(bottom = 12.dp),
                    current = status,
                    actions = { links.sizeActions(childId, it.key) },
                )
            }
        }
        item(key = "shoe-size") {
            ShoeSizeSection(
                size = size,
                status = status,
                isBorn = isBorn,
                onHistory = links.onShoeSizes?.let { open -> { open(ShoeSizesRoute(childId)) } },
                onNewSize = links.onShoeSizes?.let { open -> { open(ShoeSizeFormRoute(childId)) } },
            )
        }
    }
}
