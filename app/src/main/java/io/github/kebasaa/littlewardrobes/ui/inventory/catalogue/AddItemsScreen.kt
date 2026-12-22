package io.github.kebasaa.littlewardrobes.ui.inventory.catalogue

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.InventoryPlace
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.ui.children.childLabel
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.ActionMenu
import io.github.kebasaa.littlewardrobes.ui.common.CategoryHeader
import io.github.kebasaa.littlewardrobes.ui.common.MenuAction
import io.github.kebasaa.littlewardrobes.ui.common.SearchField
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.common.TextTabs
import io.github.kebasaa.littlewardrobes.ui.inventory.components.ItemIllustration
import io.github.kebasaa.littlewardrobes.ui.inventory.components.SHOWN_KINDS
import io.github.kebasaa.littlewardrobes.ui.inventory.components.inventorySizeLabel
import io.github.kebasaa.littlewardrobes.ui.inventory.components.labelRes
import io.github.kebasaa.littlewardrobes.ui.inventory.components.rememberCatalogueNames
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.CustomiseHost
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.CustomiseViewModel
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.Subject
import kotlinx.coroutines.launch

/**
 * The catalogue to choose from (INV-03, INV-04): one tap adds an item or takes it away again, and the ticks show what
 * is there already. It starts with what is typical for the size or, for essentials, for the child's age. The parents
 * can choose another size, season or kind at the top.
 *
 * @param place where the items go at first.
 * @param onOwnItem opens the form for an own item, with the name that was searched for.
 * @param onEditItem opens the form to change the own item with this ID.
 */
@Composable
fun AddItemsScreen(
    childId: String,
    place: InventoryPlace,
    onOwnItem: (name: String, place: InventoryPlace) -> Unit,
    onEditItem: (itemId: String, place: InventoryPlace) -> Unit,
    onBack: () -> Unit,
    viewModel: AddItemsViewModel = viewModel(factory = AddItemsViewModel.factory(childId, place)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    SecondaryScreenScaffold(title = stringResource(R.string.inventory_add_items), onBack = onBack) { padding ->
        val current = state ?: return@SecondaryScreenScaffold
        val shownPlace = current.place
        val catalogueNames = rememberCatalogueNames()
        val names = remember(catalogueNames) { ChoiceNames(catalogueNames) }
        val isSearching = query.isNotBlank()
        val shown = remember(current, names, query, showAll) {
            if (isSearching) {
                names.search(current.choices, query)
            } else {
                current.choices.suggested(showAll, always = current.shownIds)
            }
        }
        CustomiseHost(
            childId = childId,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
        ) { customise ->
            Column {
                TextTabs(
                    options = SHOWN_KINDS,
                    selected = shownPlace.kind,
                    onSelect = { kind -> if (kind != shownPlace.kind) viewModel.showKind(kind) },
                ) { stringResource(it.labelRes) }
                SearchField(
                    query = query,
                    onChange = {
                        query = it
                        // The best start for the new results, however far down the list was before.
                        scope.launch { listState.scrollToItem(0) }
                    },
                    placeholder = stringResource(R.string.add_items_search),
                )
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    item(key = "top") {
                        ListTop(
                            state = current,
                            onPlace = viewModel::show,
                            showAll = showAll,
                            onShowAllChange = { showAll = it },
                            onOwnItem = { onOwnItem("", shownPlace) },
                            isSearching = isSearching,
                        )
                    }
                    if (isSearching && shown.isEmpty()) {
                        item(key = "nothing") {
                            NothingFound(query.trim(), onOwnItem = { onOwnItem(query.trim(), shownPlace) })
                        }
                    }
                    shown.forEach { category ->
                        item(key = "category-${category.id}", contentType = "category") {
                            val name = names.nameOf(category)
                            CategoryHeader(
                                name = name,
                                actions = if (category.builtIn == null) {
                                    ownActions(
                                        edit = MenuAction(R.string.customise_rename) {
                                            customise.askName(category.subject)
                                        },
                                        subject = category.subject,
                                        kind = shownPlace.kind,
                                        customise = customise,
                                    )
                                } else {
                                    emptyList()
                                },
                            )
                        }
                        items(category.items, key = { it.id }, contentType = { "item" }) { item ->
                            ItemChoiceRow(
                                item = item,
                                name = names.nameOf(item),
                                detail = detailOf(item, names, query),
                                onSelect = { isSelected ->
                                    if (isSelected) {
                                        viewModel.add(item, shownPlace)
                                    } else {
                                        customise.removeFrom(item.subject, shownPlace)
                                    }
                                },
                                actions = if (item.builtIn == null) {
                                    ownActions(
                                        edit = MenuAction(R.string.customise_edit) { onEditItem(item.id, shownPlace) },
                                        subject = item.subject,
                                        kind = shownPlace.kind,
                                        customise = customise,
                                    )
                                } else {
                                    emptyList()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}


/**
 * Whose wardrobe it is, since the top bar of this screen does not say it, the size and season where the items go, and
 * what else there is. A search covers everything, without "Show all".
 */
@Composable
private fun ListTop(
    state: AddItemsState,
    onPlace: (InventoryPlace) -> Unit,
    showAll: Boolean,
    onShowAllChange: (Boolean) -> Unit,
    onOwnItem: () -> Unit,
    isSearching: Boolean,
) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text(
            text = childLabel(LocalResources.current, state.child, state.childNumber, rememberToday()),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val place = state.place
            val system = state.child.sizeSystem
            if (state.sizes.isNotEmpty()) {
                ChoiceChip(
                    options = state.sizes,
                    selected = state.size,
                    onSelect = { onPlace(place.copy(sizeKey = it.key)) },
                ) { stringResource(R.string.add_items_size, inventorySizeLabel(it, system).primary) }
                ChoiceChip(
                    options = state.seasons,
                    selected = place.season,
                    onSelect = { onPlace(place.copy(season = it)) },
                ) { stringResource(it.labelRes) }
            }
            if (!isSearching) {
                FilterChip(
                    selected = showAll,
                    onClick = { onShowAllChange(!showAll) },
                    label = { Text(stringResource(R.string.add_items_show_all)) },
                    leadingIcon = if (showAll) ({ ChipIcon(R.drawable.ic_check) }) else null,
                )
            }
            AssistChip(
                onClick = onOwnItem,
                label = { Text(stringResource(R.string.add_items_own)) },
                leadingIcon = { ChipIcon(R.drawable.ic_add) },
            )
        }
    }
}

/** A chip with the chosen one of [options]; a tap shows them all. */
@Composable
private fun <T : Any> ChoiceChip(
    options: List<T>,
    selected: T?,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        AssistChip(
            onClick = { open = true },
            label = { Text(selected?.let { label(it) }.orEmpty()) },
            trailingIcon = { ChipIcon(R.drawable.ic_keyboard_arrow_down) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    trailingIcon = if (option == selected) ({ ChipIcon(R.drawable.ic_check) }) else null,
                    onClick = {
                        open = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun ChipIcon(@DrawableRes icon: Int) {
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
}

/** The standard name of a renamed item, or the other name by which the search found it. */
@Composable
private fun detailOf(item: ItemChoice, names: ChoiceNames, query: String): String? {
    val standardName = names.standardNameOf(item)
    val otherName = names.matchedOtherName(item, query)
    return when {
        standardName != null -> stringResource(R.string.add_items_standard_name, standardName)
        otherName != null -> stringResource(R.string.add_items_other_name, otherName)
        else -> null
    }
}

private val ItemChoice.subject: Subject
    get() = Subject(Subject.Level.ITEM, id, customName, builtIn?.key)

private val CategoryChoices.subject: Subject
    get() = Subject(Subject.Level.CATEGORY, id, customName, builtIn?.key)

/** Own items and categories are changed and removed here too: without a line they are only here. */
private fun ownActions(
    edit: MenuAction,
    subject: Subject,
    kind: InventoryKind,
    customise: CustomiseViewModel,
): List<MenuAction> = listOf(
    edit,
    MenuAction(
        if (kind == InventoryKind.ESSENTIAL) R.string.customise_remove else R.string.customise_remove_all_sizes,
    ) { customise.removeFrom(subject, place = null) },
)

/** One item; the whole row is the check box, which TalkBack reads out as ticked or not. */
@Composable
private fun ItemChoiceRow(
    item: ItemChoice,
    name: String,
    detail: String?,
    onSelect: (Boolean) -> Unit,
    actions: List<MenuAction>,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = item.isSelected, role = Role.Checkbox, onValueChange = onSelect)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        ItemIllustration(item.illustration)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        ActionMenu(actions, stringResource(R.string.add_items_actions, name))
        Spacer(Modifier.width(12.dp))
        // The row handles the tap; the box only shows the state.
        Checkbox(checked = item.isSelected, onCheckedChange = null)
    }
}

@Composable
private fun NothingFound(query: String, onOwnItem: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
    ) {
        Text(
            text = stringResource(R.string.add_items_nothing_found, query),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onOwnItem, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.add_items_own_from_search), textAlign = TextAlign.Center)
        }
    }
}
