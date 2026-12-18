package io.github.kebasaa.littlewardrobes.ui.inventory

import androidx.annotation.StringRes
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.repo.place
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.ui.inventory.catalogue.OwnItemRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.components.InventoryAction
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.category
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.item

// What the menus of the inventory offer. While a list is empty, its menu is not shown at all.

/** A long press on a size. */
internal fun InventoryLinks.sizeActions(childId: String, sizeKey: String): List<InventoryAction> =
    listOfNotNull(
        onTransfer?.let { open ->
            InventoryAction(R.string.inventory_transfer_size) { open(TransferRoute(childId, sizeKey)) }
        },
    )

/** The menu beside the season tabs. */
internal fun InventoryLinks.seasonActions(childId: String, sizeKey: String, season: Season): List<InventoryAction> =
    listOfNotNull(
        onTransfer?.let { open ->
            InventoryAction(R.string.inventory_transfer_season) {
                open(TransferRoute(childId, sizeKey, season.name))
            }
        },
    )

/** The menu of a category. [line] is any line in it: clothing gives its size and season too. */
internal fun InventoryLinks.categoryActions(line: InventoryLineDetails): List<InventoryAction> =
    listOfNotNull(
        customise?.let { InventoryAction(R.string.customise_rename) { it.askName(line.category) } },
        customise?.let { InventoryAction(noteLabel(line.categoryNote)) { it.askCategoryNote(line) } },
        onTransfer?.let { open ->
            InventoryAction(R.string.inventory_transfer) {
                open(
                    TransferRoute(
                        fromChildId = line.line.childId,
                        sizeKey = line.line.sizeKey,
                        season = line.line.season?.name,
                        categoryId = line.categoryId,
                    ),
                )
            }
        },
        customise?.let { InventoryAction(R.string.customise_remove) { it.remove(line.category, line.line.place) } },
    )

/** Shown below an open line. */
internal fun InventoryLinks.lineActions(line: InventoryLineDetails): List<InventoryAction> =
    listOfNotNull(
        editAction(line) ?: customise?.let { InventoryAction(R.string.customise_rename) { it.askName(line.item) } },
        customise?.let { InventoryAction(noteLabel(line.line.note)) { it.askLineNote(line) } },
        neutralAction(line),
        onTransfer?.let { open ->
            InventoryAction(R.string.inventory_transfer) {
                open(TransferRoute(fromChildId = line.line.childId, lineId = line.line.id))
            }
        },
        customise?.let { InventoryAction(R.string.customise_remove) { it.remove(line.item, line.line.place) } },
    )

/** An own item has a form for its name, category and picture; one of the catalogue only gets a name. */
private fun InventoryLinks.editAction(line: InventoryLineDetails): InventoryAction? {
    val open = onEditItem ?: return null
    if (line.itemBuiltInKey != null) return null
    val (sizeKey, season) = line.line.place
    return InventoryAction(R.string.customise_edit) {
        open(OwnItemRoute(line.line.childId, sizeKey, season?.name, itemId = line.line.itemId))
    }
}

/** Only for clothes. They can then be suggested for a younger sibling of any gender (XFER-08). */
private fun InventoryLinks.neutralAction(line: InventoryLineDetails): InventoryAction? {
    val customise = customise ?: return null
    if (line.line.sizeKey == null) return null
    val isNeutral = line.line.isNeutral
    return InventoryAction(if (isNeutral) R.string.suggestion_neutral_remove else R.string.suggestion_neutral_mark) {
        customise.setNeutral(line.line.id, !isNeutral)
    }
}

@StringRes
private fun noteLabel(note: String?): Int =
    if (note.isNullOrBlank()) R.string.customise_note_add else R.string.customise_note_edit
