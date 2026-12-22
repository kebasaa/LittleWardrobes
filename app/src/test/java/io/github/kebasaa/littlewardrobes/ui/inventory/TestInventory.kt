package io.github.kebasaa.littlewardrobes.ui.inventory

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ClothingSizeRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryCategoryEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryItemEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineEntity
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import java.time.LocalDate
import kotlinx.coroutines.runBlocking

/**
 * Adds a line of the built-in item [itemKey] to the app's database, with its category and item if
 * the child does not have them yet, as "Add items" (WP-2.4) does.
 */
fun LittleWardrobesApp.addClothes(
    childId: String,
    itemKey: String,
    have: Int,
    want: Int,
    sizeKey: String = "eu68",
    season: Season = Season.YEAR_ROUND,
    note: String? = null,
    customName: String? = null,
): InventoryLineEntity = runBlocking {
    val item = requireNotNull(container.inventoryCatalogue.await().item(itemKey)) { "No item $itemKey" }
    val category = container.writer.add(
        container.tables.inventoryCategories,
        InventoryCategoryEntity(
            id = FixedIds.inventoryCategory(childId, item.category.key),
            childId = childId,
            kind = item.kind,
            builtInKey = item.category.key,
            sortOrder = item.category.sortOrder,
        ),
    )
    val row = container.writer.add(
        container.tables.inventoryItems,
        InventoryItemEntity(
            id = FixedIds.inventoryItem(childId, itemKey),
            childId = childId,
            categoryId = category.id,
            builtInKey = itemKey,
            customName = customName,
            illustrationKey = item.illustration,
            sortOrder = item.sortOrder,
        ),
    )
    container.inventory.addLine(row, sizeKey, season, have, want, note)
}

/** Closes the sheet with the details of an item, or another one, with its cross. */
fun ComposeTestRule.closeSheet() {
    val app = ApplicationProvider.getApplicationContext<LittleWardrobesApp>()
    val cross = hasContentDescription(app.getString(R.string.media_close))
    waitFor(cross).performSemanticsAction(SemanticsActions.OnClick)
    waitUntil(timeoutMillis = 10_000) { onAllNodes(cross).fetchSemanticsNodes().isEmpty() }
}

/**
 * Records a clothing size from today on, so that the wardrobe opens on it whatever the child's age is. From an
 * earlier day on, the child would be expected to have grown out of it.
 */
fun LittleWardrobesApp.recordSize(childId: String, sizeKey: String) {
    runBlocking {
        container.writer.add(
            container.tables.clothingSizeRecords,
            ClothingSizeRecordEntity(uuidV7(), childId, LocalDate.now(), sizeKey),
        )
    }
}
