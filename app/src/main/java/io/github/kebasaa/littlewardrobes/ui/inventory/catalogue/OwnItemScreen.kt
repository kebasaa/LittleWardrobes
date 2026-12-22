package io.github.kebasaa.littlewardrobes.ui.inventory.catalogue

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.InventoryPlace
import io.github.kebasaa.littlewardrobes.data.repo.ItemCategory
import io.github.kebasaa.littlewardrobes.reference.CatalogueNames
import io.github.kebasaa.littlewardrobes.reference.inventory.NEUTRAL_ILLUSTRATION
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.inventory.components.ItemIllustration
import io.github.kebasaa.littlewardrobes.ui.inventory.components.rememberCatalogueNames

/** In place of a category's ID: a new category. */
private const val NEW_CATEGORY = "new"

/**
 * The form for an item of the parents' own (INV-09): its name, a category, which can be a new one,
 * and a picture from the catalogue's. Adding it also puts it into [place].
 *
 * @param itemId the item to change; null for a new one, which starts with [initialName].
 */
@Composable
internal fun OwnItemScreen(
    childId: String,
    place: InventoryPlace,
    itemId: String?,
    initialName: String,
    onBack: () -> Unit,
    viewModel: AddItemsViewModel = viewModel(factory = AddItemsViewModel.factory(childId, place)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel.isSaved) {
        if (viewModel.isSaved) onBack()
    }

    val title = if (itemId == null) R.string.own_item_title else R.string.own_item_edit_title
    SecondaryScreenScaffold(title = stringResource(title), onBack = onBack) { padding ->
        val choices = state?.choices ?: return@SecondaryScreenScaffold
        // As it was when the form opened; what is saved or synced later does not change the fields.
        val oldCategory = remember { choices.firstOrNull { category -> category.items.any { it.id == itemId } } }
        val oldItem = remember { oldCategory?.items?.first { it.id == itemId } }
        var name by rememberSaveable { mutableStateOf(oldItem?.customName ?: initialName) }
        var categoryId by rememberSaveable { mutableStateOf(oldCategory?.id) }
        var newCategory by rememberSaveable { mutableStateOf("") }
        var illustration by rememberSaveable { mutableStateOf(oldItem?.illustration ?: NEUTRAL_ILLUSTRATION) }
        // From the first attempt to save it on, the form says what is missing.
        var showErrors by rememberSaveable { mutableStateOf(false) }
        val catalogueNames = rememberCatalogueNames()
        val names = remember(catalogueNames) { ChoiceNames(catalogueNames) }

        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            NameField(
                value = name,
                onChange = { name = it },
                label = R.string.own_item_name,
                error = R.string.own_item_name_missing.takeIf { showErrors && name.isBlank() },
            )
            CategoryField(
                categories = choices,
                names = names,
                selectedId = categoryId,
                onSelect = { categoryId = it },
                error = R.string.own_item_category_missing.takeIf { showErrors && categoryId == null },
            )
            if (categoryId == NEW_CATEGORY) {
                NameField(
                    value = newCategory,
                    onChange = { newCategory = it },
                    label = R.string.own_item_category_name,
                    error = R.string.own_item_name_missing.takeIf { showErrors && newCategory.isBlank() },
                )
            }
            PictureChoice(
                choices = choices,
                categoryId = categoryId,
                catalogueNames = catalogueNames,
                current = oldItem?.illustration,
                selected = illustration,
                onSelect = { illustration = it },
            )
            Button(
                onClick = {
                    val category = chosenCategory(choices, categoryId, newCategory, names)
                    if (name.isBlank() || category == null) {
                        showErrors = true
                    } else {
                        viewModel.saveOwnItem(itemId, name, category, illustration, place)
                    }
                },
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(if (itemId == null) R.string.own_item_add else R.string.customise_save))
            }
        }
    }
}

/** What the parents chose, null if something is missing. */
private fun chosenCategory(
    choices: List<CategoryChoices>,
    categoryId: String?,
    newCategory: String,
    names: ChoiceNames,
): ItemCategory? {
    val newName = newCategory.trim()
    val chosen = if (categoryId == NEW_CATEGORY) {
        if (newName.isEmpty()) return null
        // A "new" category that exists already is that one, rather than a second of the same name.
        choices.firstOrNull { names.nameOf(it).equals(newName, ignoreCase = true) }
            ?: return ItemCategory.New(newName)
    } else {
        choices.firstOrNull { it.id == categoryId } ?: return null
    }
    return if (chosen.builtIn == null) ItemCategory.Own(chosen.id) else ItemCategory.BuiltIn(chosen.builtIn)
}

@Composable
private fun NameField(value: String, onChange: (String) -> Unit, @StringRes label: Int, @StringRes error: Int?) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        isError = error != null,
        supportingText = if (error == null) null else ({ Text(stringResource(error)) }),
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/** The category as one large button that opens the list of them. */
@Composable
private fun CategoryField(
    categories: List<CategoryChoices>,
    names: ChoiceNames,
    selectedId: String?,
    onSelect: (String) -> Unit,
    @StringRes error: Int?,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val selected = categories.firstOrNull { it.id == selectedId }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Box {
            Surface(
                onClick = { open = true },
                shape = MaterialTheme.shapes.extraSmall,
                color = Color.Transparent,
                border = BorderStroke(1.dp, if (error != null) colors.error else colors.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { role = Role.DropdownList },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.own_item_category),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (error != null) colors.error else colors.onSurfaceVariant,
                        )
                        Text(
                            text = when {
                                selected != null -> names.nameOf(selected)
                                selectedId == NEW_CATEGORY -> stringResource(R.string.own_item_category_new)
                                else -> stringResource(R.string.own_item_category_choose)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    Icon(
                        painter = painterResource(R.drawable.ic_keyboard_arrow_down),
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                    )
                }
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                val select = { id: String ->
                    open = false
                    onSelect(id)
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.own_item_category_new)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                    onClick = { select(NEW_CATEGORY) },
                )
                HorizontalDivider()
                categories.forEach { category ->
                    DropdownMenuItem(
                        text = { Text(names.nameOf(category)) },
                        onClick = { select(category.id) },
                    )
                }
            }
        }
        if (error != null) {
            Text(
                text = stringResource(error),
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }
}

private data class Picture(val illustration: String, val description: String)

/**
 * The neutral picture, then the [current] one of the item, so that it is in sight, then those of the
 * chosen category, then all others of the catalogue.
 */
private fun pictures(
    choices: List<CategoryChoices>,
    categoryId: String?,
    names: CatalogueNames,
    neutral: String,
    current: String?,
): List<Picture> {
    val (chosen, others) = choices.partition { it.id == categoryId }
    val fromCatalogue = (chosen + others).flatMap { it.items }.mapNotNull { it.builtIn }.map { item ->
        // Some essentials have no picture of their own but that of their category.
        val isCategoryPicture = item.illustration == item.category.illustration
        Picture(item.illustration, if (isCategoryPicture) names.category(item.category.key) else names.item(item.key))
    }
    return listOf(Picture(NEUTRAL_ILLUSTRATION, neutral)) +
        fromCatalogue.distinctBy { it.illustration }.sortedByDescending { it.illustration == current }
}

@Composable
private fun PictureChoice(
    choices: List<CategoryChoices>,
    categoryId: String?,
    catalogueNames: CatalogueNames,
    current: String?,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val neutral = stringResource(R.string.own_item_picture_neutral)
    val pictures = remember(choices, categoryId, catalogueNames, neutral, current) {
        pictures(choices, categoryId, catalogueNames, neutral, current)
    }
    val gridState = rememberLazyGridState()
    // Another category brings its own pictures to the front.
    LaunchedEffect(categoryId) { gridState.scrollToItem(0) }
    Text(
        text = stringResource(R.string.own_item_picture),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { heading() },
    )
    LazyHorizontalGrid(
        rows = GridCells.Fixed(2),
        state = gridState,
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
            .selectableGroup(),
    ) {
        items(pictures, key = { it.illustration }) { picture ->
            PictureTile(
                picture = picture,
                isSelected = picture.illustration == selected,
                onSelect = { onSelect(picture.illustration) },
            )
        }
    }
}

@Composable
private fun PictureTile(picture: Picture, isSelected: Boolean, onSelect: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(72.dp)
            .clip(shape)
            .border(2.dp, if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onSelect)
            .semantics { contentDescription = picture.description },
    ) {
        ItemIllustration(picture.illustration, size = 56.dp)
    }
}
