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

/**
 * The menu of a category. [line] is any line in it: clothing gives its size and season too.
 *
 * @param canBeNeutral the lines that get the neutral mark from here, if it is offered: see [neutralAction].
 */
internal fun InventoryLinks.categoryActions(
    line: InventoryLineDetails,
    canBeNeutral: List<InventoryLineDetails> = emptyList(),
): List<InventoryAction> =
    listOfNotNull(
        customise?.let { InventoryAction(R.string.customise_rename) { it.askName(line.category) } },
        customise?.let { InventoryAction(noteLabel(line.categoryNote)) { it.askCategoryNote(line) } },
        neutralAction(canBeNeutral),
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

/**
 * Shown below an open line.
 *
 * @param canBeNeutral whether the neutral mark makes a difference for this child: see [neutralAction].
 */
internal fun InventoryLinks.lineActions(
    line: InventoryLineDetails,
    canBeNeutral: Boolean = false,
): List<InventoryAction> =
    listOfNotNull(
        editAction(line) ?: customise?.let { InventoryAction(R.string.customise_rename) { it.askName(line.item) } },
        customise?.let { InventoryAction(noteLabel(line.line.note)) { it.askLineNote(line) } },
        if (canBeNeutral && line.line.sizeKey != null) neutralAction(line) else null,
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

/** As below, for one line. With several pieces the parents are asked how many of them are neutral. */
private fun InventoryLinks.neutralAction(line: InventoryLineDetails): InventoryAction? {
    val customise = customise ?: return null
    if (line.line.haveCount < 2) return neutralAction(listOf(line))
    val label = if (line.line.isNeutral) R.string.suggestion_neutral_change else R.string.suggestion_neutral_mark
    return InventoryAction(label) { customise.askNeutral(line) }
}

/**
 * Marks clothes as neutral, or removes the mark if all of [lines] have it. They are then suggested for a younger
 * sibling of any gender (XFER-08). Not offered for a neutral child, whose clothes all count as neutral.
 */
private fun InventoryLinks.neutralAction(lines: List<InventoryLineDetails>): InventoryAction? {
    val customise = customise ?: return null
    if (lines.isEmpty()) return null
    val isNeutral = lines.all { it.line.isNeutral }
    return InventoryAction(if (isNeutral) R.string.suggestion_neutral_remove else R.string.suggestion_neutral_mark) {
        customise.setNeutral(lines.map { it.line.id }, !isNeutral)
    }
}

@StringRes
private fun noteLabel(note: String?): Int =
    if (note.isNullOrBlank()) R.string.customise_note_add else R.string.customise_note_edit
