package io.github.kebasaa.littlewardrobes.ui.inventory.shoes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.common.ActionMenu
import io.github.kebasaa.littlewardrobes.ui.inventory.AddItemsRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.InventoryLinks
import io.github.kebasaa.littlewardrobes.ui.inventory.categoryActions
import io.github.kebasaa.littlewardrobes.ui.inventory.components.AddItemsButton
import io.github.kebasaa.littlewardrobes.ui.inventory.components.EmptyInventory
import io.github.kebasaa.littlewardrobes.ui.inventory.components.InventoryLineHandler
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SeasonTabs
import io.github.kebasaa.littlewardrobes.ui.inventory.components.inventoryCategories
import io.github.kebasaa.littlewardrobes.ui.inventory.components.labelRes
import io.github.kebasaa.littlewardrobes.ui.inventory.components.shoeSizeLabel
import io.github.kebasaa.littlewardrobes.ui.inventory.lineActions
import io.github.kebasaa.littlewardrobes.ui.inventory.seasonActions
import io.github.kebasaa.littlewardrobes.ui.inventory.sizeActions
import kotlinx.coroutines.launch

/** The position of the season tabs in the list, after the header, the shoe size (empty before the birth), the sizes. */
private const val SEASONS_INDEX = 3

/**
 * The shoes of a child by shoe size, season and category (INV-12), as the clothing: counts change with one tap.
 * Above the sizes it says which shoe size the child wears now (INV-14), but not before the birth. The season tabs
 * stay in view while the lines scroll. There are no reminders and no suggestions to hand down for shoes.
 *
 * @param header at the top.
 */
@Composable
internal fun ShoesView(
    childId: String,
    links: InventoryLinks,
    header: @Composable () -> Unit,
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
    val (overview, lines, status, isBorn) = current ?: return
    val size = overview.size
    val season = overview.season
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val onAddItems = links.onAddItems?.let { open -> { open(AddItemsRoute(childId, size.key, season.name)) } }
    val handler = InventoryLineHandler(
        expandedId = expandedId,
        onToggle = { id -> expandedId = if (expandedId == id) null else id },
        onChangeHave = viewModel::changeHave,
        onChangeWant = viewModel::changeWant,
        actions = { line -> links.lineActions(line) },
    )

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            // Room for the button, so that it never covers a stepper at the end of the list.
            contentPadding = PaddingValues(bottom = if (onAddItems == null) 24.dp else 96.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header") { header() }
            item(key = "shoe-size") {
                if (isBorn) {
                    ShoeSizeCard(
                        status = status,
                        onOpenHistory = { links.onShoeSizes?.invoke(ShoeSizesRoute(childId)) },
                        onNewSize = { links.onShoeSizes?.invoke(ShoeSizeFormRoute(childId)) },
                    )
                }
            }
            item(key = "sizes") {
                ShoeSizeSelector(
                    sizes = overview.sizes,
                    selected = size,
                    onSelect = viewModel::selectSize,
                    modifier = Modifier.padding(vertical = 4.dp),
                    current = status,
                    actions = { links.sizeActions(childId, it.key) },
                )
            }
            stickyHeader(key = "seasons") { _ ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface),
                ) {
                    SeasonTabs(
                        seasons = overview.seasons,
                        selected = season,
                        onSelect = {
                            viewModel.selectSeason(it)
                            // From further down the list, go to the start of the new season.
                            if (listState.firstVisibleItemIndex > SEASONS_INDEX) {
                                scope.launch { listState.scrollToItem(SEASONS_INDEX) }
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    ActionMenu(
                        actions = links.seasonActions(childId, size.key, season),
                        contentDescription = stringResource(R.string.inventory_season_actions),
                    )
                }
            }
            if (lines.isEmpty()) {
                item(key = "empty") {
                    EmptyInventory(
                        illustration = "ill_category_shoes_everyday",
                        text = stringResource(
                            R.string.shoes_empty_text,
                            shoeSizeLabel(size).primary,
                            stringResource(season.labelRes),
                        ),
                        onAddItems = onAddItems,
                    )
                }
            } else {
                inventoryCategories(
                    lines = lines,
                    handler = handler,
                    categoryActions = { line -> links.categoryActions(line) },
                )
            }
        }
        if (onAddItems != null && lines.isNotEmpty()) {
            AddItemsButton(
                onClick = onAddItems,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            )
        }
    }
}
