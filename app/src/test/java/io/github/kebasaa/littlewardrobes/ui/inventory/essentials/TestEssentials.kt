package io.github.kebasaa.littlewardrobes.ui.inventory.essentials

import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.repo.InventoryPlace
import kotlinx.coroutines.runBlocking

/** Adds the built-in essential [itemKey] to the app's database, as "Add items" does. */
fun LittleWardrobesApp.addEssential(
    childId: String,
    itemKey: String,
    have: Int,
    want: Int,
    note: String? = null,
) {
    runBlocking {
        val item = requireNotNull(container.inventoryCatalogue.await().item(itemKey)) { "No item $itemKey" }
        val line = container.catalogue.addBuiltIn(childId, item, InventoryPlace(), want)
        container.inventory.changeHave(line.id, have)
        container.catalogue.setLineNote(line.id, note)
    }
}
