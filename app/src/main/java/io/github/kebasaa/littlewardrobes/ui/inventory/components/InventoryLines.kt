package io.github.kebasaa.littlewardrobes.ui.inventory.components

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.ui.common.CategoryHeader
import io.github.kebasaa.littlewardrobes.ui.common.MenuAction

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
    val actions: (InventoryLineDetails) -> List<MenuAction> = { emptyList() },
)

/** The categories of [lines] with their lines, in the order of [lines]. */
fun LazyListScope.inventoryCategories(
    lines: List<InventoryLineDetails>,
    handler: InventoryLineHandler,
    categoryActions: (InventoryLineDetails) -> List<MenuAction> = { emptyList() },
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
