package io.github.kebasaa.littlewardrobes.ui.inventory

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.ProfileRepository
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.ui.common.PlaceholderScreen
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.CustomiseHost
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** The Wardrobe tab: the inventory of the current child. */
class WardrobeViewModel(profiles: ProfileRepository) : ViewModel() {
    /** Null until the profiles have been read, and while no child is current. */
    val childId: StateFlow<String?> = profiles.currentChild
        .map { it?.id }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LittleWardrobesApp
                WardrobeViewModel(app.container.profiles)
            }
        }
    }
}

@Composable
fun WardrobeScreen(
    links: InventoryLinks,
    viewModel: WardrobeViewModel = viewModel(factory = WardrobeViewModel.Factory),
) {
    val childId by viewModel.childId.collectAsStateWithLifecycle()
    childId?.let { InventoryScreen(childId = it, links = links) }
}

/**
 * The inventory of a child (work_plan.md B2 "Main navigation"), without bars of its own: the
 * Wardrobe tab shows it for the current child, and WP-5.5 for an expected baby, which is why it
 * takes the ID and needs no date of birth. `inventoryLinks(navController)` gives the [links].
 */
@Composable
fun InventoryScreen(childId: String, links: InventoryLinks, modifier: Modifier = Modifier) {
    // Stays when the parents switch to another child, unlike everything below.
    var kind by rememberSaveable { mutableStateOf(InventoryKind.CLOTHING) }
    key(childId) {
        CustomiseHost(
            childId = childId,
            modifier = modifier.fillMaxSize(),
            messagePadding = if (links.onAddItems == null) 0.dp else ADD_BUTTON_SPACE,
        ) { customise ->
            val ownLinks = remember(links, customise) { links.customisedBy(customise) }
            when (kind) {
                InventoryKind.CLOTHING -> ClothingView(
                    childId = childId,
                    links = ownLinks,
                    header = { missingCount ->
                        InventoryHeader(
                            kind = InventoryKind.CLOTHING,
                            onKindChange = { kind = it },
                            missingCount = missingCount,
                            onStillNeeded = { links.onStillNeeded(StillNeededRoute(childId)) },
                        )
                    },
                )
                // WP-2.5: the essentials view in place of the placeholder, with the same header.
                InventoryKind.ESSENTIAL -> Column(Modifier.fillMaxSize()) {
                    InventoryHeader(
                        kind = InventoryKind.ESSENTIAL,
                        onKindChange = { kind = it },
                        missingCount = 0,
                        onStillNeeded = {},
                    )
                    PlaceholderScreen(title = stringResource(R.string.inventory_essentials))
                }
            }
        }
    }
}

/** The height of the floating "Add items" button with its margin. */
private val ADD_BUTTON_SPACE = 80.dp

/**
 * The Clothing | Essentials switch, and the way to the "still needed" view with the number of
 * pieces. If nothing is missing, there is only the switch. It is the first item of each view's
 * list, so that it scrolls away with it.
 */
@Composable
internal fun InventoryHeader(
    kind: InventoryKind,
    onKindChange: (InventoryKind) -> Unit,
    missingCount: Int,
    onStillNeeded: () -> Unit,
) {
    // With large text the button goes to a second row.
    FlowRow(
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        SingleChoiceSegmentedButtonRow {
            InventoryKind.entries.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = option == kind,
                    onClick = { onKindChange(option) },
                    shape = SegmentedButtonDefaults.itemShape(index, InventoryKind.entries.size),
                ) {
                    Text(stringResource(option.labelRes))
                }
            }
        }
        if (missingCount > 0) {
            SuggestionChip(
                onClick = onStillNeeded,
                label = { Text(stringResource(R.string.inventory_needed_button, missingCount)) },
            )
        }
    }
}

@get:StringRes
private val InventoryKind.labelRes: Int
    get() = when (this) {
        InventoryKind.CLOTHING -> R.string.inventory_clothing
        InventoryKind.ESSENTIAL -> R.string.inventory_essentials
    }
