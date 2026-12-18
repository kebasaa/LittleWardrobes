package io.github.kebasaa.littlewardrobes.ui.inventory.essentials

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.inventory.AddItemsRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.InventoryLinks
import io.github.kebasaa.littlewardrobes.ui.inventory.categoryActions
import io.github.kebasaa.littlewardrobes.ui.inventory.components.InventoryLineHandler
import io.github.kebasaa.littlewardrobes.ui.inventory.components.ItemIllustration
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
                item(key = "empty") { NoEssentials(onAddItems) }
            } else {
                inventoryCategories(
                    lines = lines,
                    handler = handler,
                    categoryActions = { line -> links.categoryActions(line) },
                )
            }
        }
        if (onAddItems != null && lines.isNotEmpty()) {
            ExtendedFloatingActionButton(
                text = { Text(stringResource(R.string.inventory_add_items)) },
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                onClick = onAddItems,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            )
        }
    }
}

/** Says what belongs here and leads to the catalogue. */
@Composable
private fun NoEssentials(onAddItems: (() -> Unit)?) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
    ) {
        ItemIllustration("ill_category_bath", size = 72.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.inventory_empty_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.essentials_empty_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (onAddItems != null) {
            Spacer(Modifier.height(24.dp))
            Button(onClick = onAddItems, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.inventory_add_items))
            }
        }
    }
}
