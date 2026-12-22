package io.github.kebasaa.littlewardrobes.ui.inventory

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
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
import io.github.kebasaa.littlewardrobes.ui.inventory.components.EmptyInventory
import io.github.kebasaa.littlewardrobes.ui.inventory.components.InventoryFrame
import io.github.kebasaa.littlewardrobes.ui.inventory.components.InventoryLineHandler
import io.github.kebasaa.littlewardrobes.ui.inventory.components.InventoryPage
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SizeSelector
import io.github.kebasaa.littlewardrobes.ui.inventory.components.headingRes
import io.github.kebasaa.littlewardrobes.ui.inventory.components.marks
import io.github.kebasaa.littlewardrobes.ui.inventory.components.sizeLabel
import io.github.kebasaa.littlewardrobes.ui.prediction.SizeMessages
import io.github.kebasaa.littlewardrobes.ui.prediction.SizeStatusSection
import io.github.kebasaa.littlewardrobes.ui.prediction.SizeStatusViewModel
import io.github.kebasaa.littlewardrobes.ui.prediction.clothingNeededText
import io.github.kebasaa.littlewardrobes.ui.transfer.suggestions.HandDownSection
import io.github.kebasaa.littlewardrobes.ui.transfer.suggestions.HandDownViewModel

/**
 * The clothing of a child by size, season and category (NAV-05): all on one page, counts change with one tap. The
 * sizes hang on a rail at the top, with the one the child wears now and the next one marked. Below, the page says
 * more about the size and asks at most one question: about an outgrown size, else whether to hand something down from
 * an older sibling.
 */
@Composable
internal fun ClothingView(
    childId: String,
    links: InventoryLinks,
    frame: InventoryFrame,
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
    val (overview, seasons) = state ?: return
    val shownStatus = sizeStatus ?: return
    val shownHandDown = handDown ?: return
    val size = overview.size
    val system = overview.sizeSystem
    val label = sizeLabel(size, system).primary

    // The parents choose the season there; most clothes are for all year.
    val addItems = AddItemsRoute(childId, size.key, Season.YEAR_ROUND.name)
    AddsTo(
        AddPlace(
            route = addItems,
            clothes = AddPlace.ClothesLook(
                title = R.string.inventory_clothing,
                detail = stringResource(R.string.add_clothes_size, label),
                illustration = "ill_category_tops",
            ),
        ),
    )
    val onAddItems = links.onAddItems?.let { open -> { open(addItems) } }

    Box(modifier.fillMaxSize()) {
        InventoryPage(
            frame = frame,
            sections = seasons,
            openedFor = size.key,
            handler = InventoryLineHandler(
                onChangeHave = viewModel::changeHave,
                onChangeWant = viewModel::changeWant,
                actions = { line -> links.lineActions(line, overview.gender) },
            ),
            place = { season ->
                season?.let {
                    stringResource(R.string.inventory_place, label, stringResource(it.headingRes))
                }
            },
            onAddItems = onAddItems,
            neededDetail = clothingNeededText(shownStatus, system),
            seasonActions = { links.seasonActions(childId, size.key, it) },
            categoryActions = { links.categoryActions(it, overview.gender) },
            empty = {
                EmptyInventory(
                    illustration = "ill_category_one_pieces",
                    text = stringResource(R.string.inventory_empty_text, label),
                    onAddItems = onAddItems,
                )
            },
        ) {
            item(key = "sizes") {
                ProfileColorBlock {
                    SizeSelector(
                        sizes = overview.sizes,
                        selected = size,
                        system = system,
                        onSelect = viewModel::selectSize,
                        modifier = Modifier.padding(bottom = 12.dp),
                        marks = shownStatus.status?.marks,
                        actions = { links.sizeActions(childId, it.key) },
                    )
                }
            }
            item(key = "status") {
                Column {
                    SizeStatusSection(
                        state = shownStatus,
                        size = size,
                        sizes = overview.sizes.map { it.slot },
                        system = system,
                        viewModel = statusViewModel,
                        onSizeChanged = viewModel::onOpened,
                    )
                    HandDownSection(
                        state = shownHandDown,
                        hasOtherQuestion = shownStatus.question != null,
                        system = system,
                        viewModel = handDownViewModel,
                        onTransfer = links.onTransfer,
                    )
                }
            }
        }
        SizeMessages(
            viewModel = statusViewModel,
            system = system,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (frame.hasAddButton) ADD_BUTTON_SPACE else 0.dp),
        )
    }
}
