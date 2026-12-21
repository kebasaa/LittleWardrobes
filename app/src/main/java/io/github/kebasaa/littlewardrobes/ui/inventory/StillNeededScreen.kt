package io.github.kebasaa.littlewardrobes.ui.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.repo.ChildRepository
import io.github.kebasaa.littlewardrobes.data.repo.InventoryRepository
import io.github.kebasaa.littlewardrobes.data.repo.missingCount
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.children.childLabel
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.LocalCanChange
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.common.launchChange
import io.github.kebasaa.littlewardrobes.ui.inventory.components.InventoryLineHandler
import io.github.kebasaa.littlewardrobes.ui.inventory.components.inventoryLines
import io.github.kebasaa.littlewardrobes.ui.inventory.components.labelRes
import io.github.kebasaa.littlewardrobes.ui.inventory.components.sizeLabel
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.CustomiseHost
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn

/** The clothing still needed in one size and season. */
data class StillNeededGroup(val size: SizeSlot, val season: Season, val lines: List<InventoryLineDetails>) {
    val missingCount: Int get() = lines.sumOf { it.line.missingCount }
}

data class StillNeededState(
    val child: ChildEntity,
    /** Tells children without a name apart, for the label; null if that is not needed. */
    val childNumber: Int?,
    val clothing: List<StillNeededGroup>,
    val essentials: List<InventoryLineDetails>,
) {
    val isEmpty: Boolean get() = clothing.isEmpty() && essentials.isEmpty()
}

/** The lines with one of [ids], by size and season, smallest size first. */
internal fun stillNeededGroups(
    slots: SizeSlots,
    lines: List<InventoryLineDetails>,
    ids: Set<String>,
): List<StillNeededGroup> = lines
    .filter { it.line.id in ids }
    .groupBy { it.line.sizeKey to it.line.season }
    .mapNotNull { (section, inSection) ->
        val (sizeKey, season) = section
        // A size from a newer version of the app on another phone may be unknown here.
        val size = sizeKey?.let { slots[it] }
        if (size == null || season == null) null else StillNeededGroup(size, season, inSection)
    }
    .sortedWith(compareBy<StillNeededGroup>({ slots.indexOf(it.size.key) }, { it.season }))

/**
 * How many pieces this screen lists when it opens, for the button that leads to it. [clothing] and
 * [essentials] are the lines with fewer than wanted.
 */
internal fun stillNeededCount(
    slots: SizeSlots,
    clothing: List<InventoryLineDetails>,
    essentials: List<InventoryLineDetails>,
): Int = stillNeededGroups(slots, clothing, ids = clothing.map { it.line.id }.toSet()).sumOf { it.missingCount } +
    essentials.sumOf { it.line.missingCount }

class StillNeededViewModel(
    childId: String,
    private val inventory: InventoryRepository,
    children: ChildRepository,
    slots: Deferred<SizeSlots>,
) : ViewModel() {

    /**
     * Null until everything has been read. A line that is completed here stays in the list, with
     * its tick, until the screen is left: if it went away under the finger, the next of several
     * quick taps would count for the line below.
     */
    val state: StateFlow<StillNeededState?> = combine(
        children.child(childId).filterNotNull(),
        children.numbers,
        inventory.lines(childId, InventoryKind.CLOTHING),
        inventory.lines(childId, InventoryKind.ESSENTIAL),
        combine(
            inventory.stillNeeded(childId, InventoryKind.CLOTHING),
            inventory.stillNeeded(childId, InventoryKind.ESSENTIAL),
        ) { clothing, essentials -> clothing + essentials }
            .runningFold(emptySet<String>()) { shown, needed -> shown + needed.map { it.line.id } }
            .drop(1), // The empty start, before the database has answered.
    ) { child, numbers, clothing, essentials, shown ->
        StillNeededState(
            child = child,
            childNumber = numbers[child.id],
            clothing = stillNeededGroups(slots.await(), clothing, shown),
            essentials = essentials.filter { it.line.id in shown },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = null)

    fun changeHave(lineId: String, by: Int) = launchChange { inventory.changeHave(lineId, by) }

    fun changeWant(lineId: String, by: Int) = launchChange { inventory.changeWant(lineId, by) }

    companion object {
        fun factory(childId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as LittleWardrobesApp).container
                StillNeededViewModel(childId, container.inventory, container.children, container.sizeSlots)
            }
        }
    }
}

/**
 * Everything the parents still have to get for a child (INV-06): the clothing by size and season,
 * then the essentials.
 */
@Composable
fun StillNeededScreen(
    childId: String,
    links: InventoryLinks,
    onBack: () -> Unit,
    viewModel: StillNeededViewModel = viewModel(factory = StillNeededViewModel.factory(childId)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    SecondaryScreenScaffold(title = stringResource(R.string.inventory_needed_title), onBack = onBack) { padding ->
        val current = state ?: return@SecondaryScreenScaffold
        // Also around an empty list: removing its last line can still be undone.
        CustomiseHost(
            childId = childId,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) { customise ->
            if (current.isEmpty) {
                NothingNeeded()
                return@CustomiseHost
            }
            val canChange = LocalCanChange.current
            val ownLinks = remember(links, customise, canChange) {
                if (canChange) links.customisedBy(customise) else links.viewingOnly()
            }
            val handler = InventoryLineHandler(
                expandedId = expandedId,
                onToggle = { id -> expandedId = if (expandedId == id) null else id },
                onChangeHave = viewModel::changeHave,
                onChangeWant = viewModel::changeWant,
                actions = { line -> ownLinks.lineActions(line, current.child.gender) },
            )
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
                item(key = "child") {
                    // The top bar of this screen does not show whose wardrobe it is.
                    Text(
                        text = childLabel(LocalResources.current, current.child, current.childNumber, rememberToday()),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                current.clothing.forEach { group ->
                    item(key = "${group.size.key}-${group.season}", contentType = "group") {
                        val label = sizeLabel(group.size, current.child.sizeSystem)
                        GroupHeader(
                            title = stringResource(R.string.inventory_size_heading, label.primary, label.secondary),
                            detail = stringResource(group.season.labelRes),
                        )
                    }
                    inventoryLines(group.lines, handler)
                }
                if (current.essentials.isNotEmpty()) {
                    item(key = "essentials", contentType = "group") {
                        GroupHeader(title = stringResource(R.string.inventory_essentials))
                    }
                    inventoryLines(current.essentials, handler)
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(title: String, detail: String? = null) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp)
            .semantics(mergeDescendants = true) { heading() },
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (detail != null) {
            Text(
                text = detail,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun NothingNeeded() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
    ) {
        Text(
            text = stringResource(R.string.inventory_needed_none_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.essentials_needed_none_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
