package io.github.kebasaa.littlewardrobes.ui.inventory

import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.ui.inventory.components.InventoryAction

// What the menus of the inventory offer. While a list is empty, its menu is not shown at all.
// WP-2.4 adds renaming, notes and removing to lineActions and categoryActions.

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
    )

/** Shown below an open line. */
internal fun InventoryLinks.lineActions(line: InventoryLineDetails): List<InventoryAction> =
    listOfNotNull(
        onTransfer?.let { open ->
            InventoryAction(R.string.inventory_transfer) {
                open(TransferRoute(fromChildId = line.line.childId, lineId = line.line.id))
            }
        },
    )
