package io.github.kebasaa.littlewardrobes.ui.inventory.components

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.ui.common.CategoryHeader
import io.github.kebasaa.littlewardrobes.ui.common.MenuAction

/**
 * What the rows of a list and the sheet of an item do.
 *
 * @param onChangeHave adds to the number of a line, as `InventoryRepository.changeHave`.
 * @param onChangeWant adds to the wanted number of a line.
 * @param actions in the sheet of a line.
 */
@Stable
internal class InventoryLineHandler(
    val onChangeHave: (lineId: String, by: Int) -> Unit,
    val onChangeWant: (lineId: String, by: Int) -> Unit,
    val actions: (InventoryLineDetails) -> LineActions = { LineActions() },
)

/**
 * The rows of a list with the sheet of the one that was tapped.
 *
 * @param lines all that are in the list.
 * @param place where a line is, for the sheet: see [ItemSheet].
 * @param list gets the function that opens the line with an ID.
 */
@Composable
internal fun WithItemSheet(
    lines: List<InventoryLineDetails>,
    handler: InventoryLineHandler,
    place: @Composable (InventoryLineDetails) -> String?,
    list: @Composable (onOpen: (lineId: String) -> Unit) -> Unit,
) {
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    list { openId = it }
    // Null as well once it has been removed, also on the other parent's phone.
    val open = lines.firstOrNull { it.line.id == openId } ?: return
    ItemSheet(
        line = open,
        place = place(open),
        actions = handler.actions(open),
        onChangeHave = { handler.onChangeHave(open.line.id, it) },
        onChangeWant = { handler.onChangeWant(open.line.id, it) },
        onClose = { openId = null },
    )
}

/**
 * The categories of [lines] with their lines, in the order of [lines].
 *
 * @param keyPrefix tells the categories of a season from those of another one in the same list.
 */
internal fun LazyListScope.inventoryCategories(
    lines: List<InventoryLineDetails>,
    handler: InventoryLineHandler,
    onOpen: (lineId: String) -> Unit,
    keyPrefix: String = "",
    categoryActions: (inCategory: List<InventoryLineDetails>) -> List<MenuAction> = { emptyList() },
) {
    lines.groupBy { it.categoryId }.forEach { (categoryId, inCategory) ->
        val first = inCategory.first()
        item(key = "category-$keyPrefix-$categoryId", contentType = "category") {
            CategoryHeader(name = categoryName(first), note = first.categoryNote, actions = categoryActions(inCategory))
        }
        inventoryLines(inCategory, handler, onOpen)
    }
}

/** Only the lines, without their categories. */
internal fun LazyListScope.inventoryLines(
    lines: List<InventoryLineDetails>,
    handler: InventoryLineHandler,
    onOpen: (lineId: String) -> Unit,
) {
    items(lines, key = { it.line.id }, contentType = { "line" }) { line ->
        val id = line.line.id
        InventoryLineRow(
            line = line,
            onOpen = { onOpen(id) },
            onChangeHave = { handler.onChangeHave(id, it) },
        )
    }
}
