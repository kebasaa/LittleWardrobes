package io.github.kebasaa.littlewardrobes.ui.inventory

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import io.github.kebasaa.littlewardrobes.data.repo.InventoryRepository
import io.github.kebasaa.littlewardrobes.data.repo.ProfileRepository
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.inventory.components.InventoryFrame
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.CustomiseHost
import io.github.kebasaa.littlewardrobes.ui.inventory.essentials.EssentialsView
import io.github.kebasaa.littlewardrobes.ui.inventory.shoes.ShoesView
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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

/** What the views of a child's inventory have in common. */
class InventoryViewModel(
    childId: String,
    inventory: InventoryRepository,
    slots: Deferred<SizeSlots>,
    shoeSizes: Deferred<ShoeSizes>,
) : ViewModel() {
    /** How many pieces the "still needed" view lists: clothing and shoes in all sizes, and essentials. */
    val neededCount: StateFlow<Int> = combine(
        inventory.stillNeeded(childId, InventoryKind.CLOTHING),
        inventory.stillNeeded(childId, InventoryKind.ESSENTIAL),
        inventory.stillNeeded(childId, InventoryKind.SHOES),
    ) { clothing, essentials, shoes ->
        stillNeededCount(slots.await(), clothing, essentials, shoeSizes.await(), shoes)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = 0)

    companion object {
        fun factory(childId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                InventoryViewModel(childId, container.inventory, container.sizeSlots, container.shoeSizes)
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
 *
 * @param hasAddButton on a screen without the bottom bar and its "+", which add items elsewhere.
 */
@Composable
fun InventoryScreen(
    childId: String,
    links: InventoryLinks,
    modifier: Modifier = Modifier,
    hasAddButton: Boolean = false,
) {
    // Stays when the parents switch to another child, unlike everything below.
    var kind by rememberSaveable { mutableStateOf(InventoryKind.CLOTHING) }
    key(childId) {
        val viewModel: InventoryViewModel =
            viewModel(key = "inventory-$childId", factory = InventoryViewModel.factory(childId))
        val neededCount by viewModel.neededCount.collectAsStateWithLifecycle()
        val canChange = LocalCanChange.current
        val hasButton = hasAddButton && canChange && links.onAddItems != null
        CustomiseHost(
            childId = childId,
            modifier = modifier.fillMaxSize(),
            messagePadding = if (hasButton) ADD_BUTTON_SPACE else 0.dp,
        ) { customise ->
            val ownLinks = remember(links, customise, canChange) {
                if (canChange) links.customisedBy(customise) else links.viewingOnly()
            }
            val frame = InventoryFrame(
                kind = kind,
                onKindChange = { kind = it },
                neededCount = neededCount,
                onStillNeeded = { links.onStillNeeded(StillNeededRoute(childId)) },
                hasAddButton = hasButton,
            )
            when (kind) {
                InventoryKind.CLOTHING -> ClothingView(childId, ownLinks, frame)
                InventoryKind.ESSENTIAL -> EssentialsView(childId, ownLinks, frame)
                InventoryKind.SHOES -> ShoesView(childId, ownLinks, frame)
            }
        }
    }
}

/** The height of the floating "Add items" button with its margin. */
internal val ADD_BUTTON_SPACE = 80.dp
