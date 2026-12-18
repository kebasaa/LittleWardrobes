package io.github.kebasaa.littlewardrobes.ui.inventory.essentials

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.inventory.AddItemsRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.InventoryLinks
import io.github.kebasaa.littlewardrobes.ui.inventory.categoryActions
import io.github.kebasaa.littlewardrobes.ui.inventory.components.AddItemsButton
import io.github.kebasaa.littlewardrobes.ui.inventory.components.EmptyInventory
import io.github.kebasaa.littlewardrobes.ui.inventory.components.InventoryLineHandler
import io.github.kebasaa.littlewardrobes.ui.inventory.components.inventoryCategories
import io.github.kebasaa.littlewardrobes.ui.inventory.lineActions

/**
 * The everyday essentials of a child by category (ESS-02): the same rows as the clothing, without a
 * size or a season.
 *
 * @param header above the categories.
 */
@Composable
internal fun EssentialsView(
    childId: String,
    links: InventoryLinks,
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EssentialsViewModel = viewModel(
        key = "essentials-$childId",
        factory = EssentialsViewModel.factory(childId),
    ),
) {
    val state by viewModel.lines.collectAsStateWithLifecycle()
    val lines = state ?: return
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }

    val onAddItems = links.onAddItems?.let { open -> { open(AddItemsRoute(childId)) } }
    val handler = InventoryLineHandler(
        expandedId = expandedId,
        onToggle = { id -> expandedId = if (expandedId == id) null else id },
        onChangeHave = viewModel::changeHave,
        onChangeWant = viewModel::changeWant,
        actions = { line -> links.lineActions(line) },
    )

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            // Room for the button, so that it never covers a stepper at the end of the list.
            contentPadding = PaddingValues(bottom = if (onAddItems == null) 24.dp else 96.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header") { header() }
            if (lines.isEmpty()) {
                item(key = "empty") {
                    EmptyInventory(
                        illustration = "ill_category_bath",
                        text = stringResource(R.string.essentials_empty_text),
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
