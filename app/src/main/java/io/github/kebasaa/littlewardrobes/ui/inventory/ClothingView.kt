package io.github.kebasaa.littlewardrobes.ui.inventory

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import io.github.kebasaa.littlewardrobes.ui.inventory.components.AddItemsButton
import io.github.kebasaa.littlewardrobes.ui.inventory.components.EmptyInventory
import io.github.kebasaa.littlewardrobes.ui.inventory.components.InventoryLineHandler
import io.github.kebasaa.littlewardrobes.ui.inventory.components.InventoryMenu
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SeasonTabs
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SizeMarks
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SizeSelector
import io.github.kebasaa.littlewardrobes.ui.inventory.components.inventoryCategories
import io.github.kebasaa.littlewardrobes.ui.inventory.components.labelRes
import io.github.kebasaa.littlewardrobes.ui.inventory.components.sizeLabel
import io.github.kebasaa.littlewardrobes.ui.prediction.SizeMessages
import io.github.kebasaa.littlewardrobes.ui.prediction.SizeStatusSection
import io.github.kebasaa.littlewardrobes.ui.prediction.SizeStatusViewModel
import io.github.kebasaa.littlewardrobes.ui.transfer.suggestions.HandDownSection
import io.github.kebasaa.littlewardrobes.ui.transfer.suggestions.HandDownViewModel
import kotlinx.coroutines.launch

/** The position of the season tabs in the list, after the header, the size status and the sizes. */
private const val SEASONS_INDEX = 3

/**
 * The clothing of a child by size, season and category (NAV-05): all on one screen, counts change
 * with one tap. Above the sizes it says which one the child wears now and which comes next, and asks at most
 * one question: about an outgrown size, else whether to hand something down from an older sibling. The season
 * tabs stay in view while the lines scroll.
 *
 * @param header at the top.
 */
@Composable
internal fun ClothingView(
    childId: String,
    links: InventoryLinks,
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ClothingViewModel = viewModel(
        key = "clothing-$childId",
        factory = ClothingViewModel.factory(childId),
    ),
    statusViewModel: SizeStatusViewModel = viewModel(
        key = "size-status-$childId",
        factory = SizeStatusViewModel.factory(childId),
    ),
    handDownViewModel: HandDownViewModel = viewModel(
        key = "hand-down-$childId",
        factory = HandDownViewModel.factory(childId),
    ),
) {
    LifecycleResumeEffect(viewModel, statusViewModel, handDownViewModel) {
        viewModel.onOpened()
        statusViewModel.onOpened()
        handDownViewModel.onOpened()
        onPauseOrDispose {}
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sizeStatus by statusViewModel.state.collectAsStateWithLifecycle()
    val handDown by handDownViewModel.state.collectAsStateWithLifecycle()
    // All together: a card that came later would move the clothes away from under the finger.
    val (overview, lines) = state ?: return
    val shownStatus = sizeStatus ?: return
    val shownHandDown = handDown ?: return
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
        actions = { line -> links.lineActions(line, overview.canBeNeutral) },
    )

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            // Room for the button, so that it never covers a stepper at the end of the list.
            contentPadding = PaddingValues(bottom = if (onAddItems == null) 24.dp else 96.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header") { header() }
            item(key = "status") {
                Column {
                    SizeStatusSection(
                        state = shownStatus,
                        sizes = overview.sizes.map { it.slot },
                        system = overview.sizeSystem,
                        viewModel = statusViewModel,
                        onStillNeeded = { links.onStillNeeded(StillNeededRoute(childId)) },
                        onSizeChanged = viewModel::onOpened,
                    )
                    HandDownSection(
                        state = shownHandDown,
                        hasOtherQuestion = shownStatus.question != null,
                        system = overview.sizeSystem,
                        viewModel = handDownViewModel,
                        onTransfer = links.onTransfer,
                    )
                }
            }
            item(key = "sizes") {
                SizeSelector(
                    sizes = overview.sizes,
                    selected = size,
                    system = overview.sizeSystem,
                    onSelect = viewModel::selectSize,
                    modifier = Modifier.padding(vertical = 4.dp),
                    marks = shownStatus.status?.let { SizeMarks(it.current.key, it.next?.key, it.isSetByParents) },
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
                    InventoryMenu(
                        actions = links.seasonActions(childId, size.key, season),
                        contentDescription = stringResource(R.string.inventory_season_actions),
                    )
                }
            }
            if (lines.isEmpty()) {
                item(key = "empty") {
                    EmptyInventory(
                        illustration = "ill_category_one_pieces",
                        text = stringResource(
                            R.string.inventory_empty_text,
                            sizeLabel(size, overview.sizeSystem).primary,
                            stringResource(season.labelRes),
                        ),
                        onAddItems = onAddItems,
                    )
                }
            } else {
                inventoryCategories(
                    lines = lines,
                    handler = handler,
                    categoryActions = { line ->
                        val inCategory = lines.filter { it.categoryId == line.categoryId }
                        links.categoryActions(line, if (overview.canBeNeutral) inCategory else emptyList())
                    },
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
        SizeMessages(
            viewModel = statusViewModel,
            system = overview.sizeSystem,
            // Above the button.
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (onAddItems == null) 0.dp else 80.dp),
        )
    }
}
