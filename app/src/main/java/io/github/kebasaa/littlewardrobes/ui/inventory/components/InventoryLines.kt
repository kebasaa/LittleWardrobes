package io.github.kebasaa.littlewardrobes.ui.inventory.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails

/**
 * What the rows of a list do. At most one line is open at a time.
 *
 * @param expandedId the line that is open, null if none is.
 * @param onToggle opens or closes a line.
 * @param onChangeHave adds to the number of a line, as `InventoryRepository.changeHave`.
 * @param onChangeWant adds to the wanted number of a line.
 * @param actions of an open line.
 */
class InventoryLineHandler(
    val expandedId: String?,
    val onToggle: (lineId: String) -> Unit,
    val onChangeHave: (lineId: String, by: Int) -> Unit,
    val onChangeWant: (lineId: String, by: Int) -> Unit,
    val actions: (InventoryLineDetails) -> List<InventoryAction> = { emptyList() },
)

/** The categories of [lines] with their lines, in the order of [lines]. */
fun LazyListScope.inventoryCategories(
    lines: List<InventoryLineDetails>,
    handler: InventoryLineHandler,
    categoryActions: (InventoryLineDetails) -> List<InventoryAction> = { emptyList() },
) {
    lines.groupBy { it.categoryId }.forEach { (categoryId, inCategory) ->
        val first = inCategory.first()
        item(key = "category-$categoryId", contentType = "category") {
            CategoryHeader(name = categoryName(first), note = first.categoryNote, actions = categoryActions(first))
        }
        inventoryLines(inCategory, handler)
    }
}

/** Only the lines, without their categories. */
fun LazyListScope.inventoryLines(lines: List<InventoryLineDetails>, handler: InventoryLineHandler) {
    items(lines, key = { it.line.id }, contentType = { "line" }) { line ->
        val id = line.line.id
        InventoryLineRow(
            line = line,
            expanded = id == handler.expandedId,
            onToggle = { handler.onToggle(id) },
            onChangeHave = { handler.onChangeHave(id, it) },
            onChangeWant = { handler.onChangeWant(id, it) },
            actions = handler.actions(line),
        )
    }
}

/** The name of a category with its note (INV-10) and a menu, if there are [actions]. */
@Composable
fun CategoryHeader(
    name: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    actions: List<InventoryAction> = emptyList(),
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 32.dp)) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            InventoryMenu(actions, stringResource(R.string.inventory_category_actions, name))
        }
        if (!note.isNullOrBlank()) NoteText(note, Modifier.padding(end = 16.dp, bottom = 4.dp))
    }
}
