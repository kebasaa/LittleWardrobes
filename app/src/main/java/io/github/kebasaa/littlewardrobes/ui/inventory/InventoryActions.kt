package io.github.kebasaa.littlewardrobes.ui.inventory

import androidx.annotation.StringRes
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.repo.place
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.ui.common.MenuAction
import io.github.kebasaa.littlewardrobes.ui.inventory.catalogue.OwnItemRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.components.LineActions
import io.github.kebasaa.littlewardrobes.ui.inventory.components.NeutralMarking
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.backToGenderText
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.category
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.item

// What the menus of the inventory offer. While a list is empty, its menu is not shown at all.

/** A long press on a size. */
internal fun InventoryLinks.sizeActions(childId: String, sizeKey: String): List<MenuAction> =
    listOfNotNull(
        onTransfer?.let { open ->
            MenuAction(R.string.inventory_transfer_size) { open(TransferRoute(childId, sizeKey)) }
        },
    )

/** The menu beside the name of a season. */
internal fun InventoryLinks.seasonActions(childId: String, sizeKey: String, season: Season): List<MenuAction> =
    listOfNotNull(
        onAddItems?.let { open ->
            MenuAction(R.string.inventory_add_items) { open(AddItemsRoute(childId, sizeKey, season.name)) }
        },
        onTransfer?.let { open ->
            MenuAction(R.string.inventory_transfer_season) {
                open(TransferRoute(childId, sizeKey, season.name))
            }
        },
    )

/**
 * The menu of a category in one size and season, or of one of essentials.
 *
 * @param inCategory all its lines there.
 * @param gender of the child, for the neutral mark of clothes: see [neutralAction]. Null for what has none.
 */
internal fun InventoryLinks.categoryActions(
    inCategory: List<InventoryLineDetails>,
    gender: Gender? = null,
): List<MenuAction> {
    val line = inCategory.first()
    return listOfNotNull(
        customise?.let { MenuAction(R.string.customise_rename) { it.askName(line.category) } },
        customise?.let { MenuAction(noteLabel(line.categoryNote)) { it.askCategoryNote(line) } },
        gender?.let { neutralAction(inCategory, it) },
        onTransfer?.let { open ->
            MenuAction(R.string.inventory_transfer) {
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
        customise?.let { MenuAction(R.string.customise_remove) { it.remove(line.category, line.line.place) } },
    )
}

/**
 * For the sheet of a line.
 *
 * @param gender of the child, which decides about the neutral mark: see [neutralAction].
 */
internal fun InventoryLinks.lineActions(line: InventoryLineDetails, gender: Gender = Gender.NEUTRAL): LineActions =
    LineActions(
        edit = editAction(line) ?: customise?.let { MenuAction(R.string.customise_rename) { it.askName(line.item) } },
        note = customise?.let { MenuAction(noteLabel(line.line.note)) { it.askLineNote(line) } },
        // Only clothing is handed down by gender (XFER-08).
        neutral = if (line.categoryKind == InventoryKind.CLOTHING) neutralMarking(line, gender) else null,
        transfer = onTransfer?.let { open ->
            MenuAction(R.string.inventory_transfer) {
                open(TransferRoute(fromChildId = line.line.childId, lineId = line.line.id))
            }
        },
        remove = customise?.let { MenuAction(R.string.customise_remove) { it.remove(line.item, line.line.place) } },
    )

/** An own item has a form for its name, category and picture; one of the catalogue only gets a name. */
private fun InventoryLinks.editAction(line: InventoryLineDetails): MenuAction? {
    val open = onEditItem ?: return null
    if (line.itemBuiltInKey != null) return null
    val (sizeKey, season) = line.line.place
    return MenuAction(R.string.customise_edit) {
        open(OwnItemRoute(line.line.childId, sizeKey, season?.name, itemId = line.line.itemId))
    }
}

/**
 * As [neutralAction], for one line. With several pieces the parents say how many of them are neutral. All clothes of
 * a neutral child count as neutral: there a mark that came along with a copy or move can only be taken away.
 */
private fun InventoryLinks.neutralMarking(line: InventoryLineDetails, gender: Gender): NeutralMarking? {
    val customise = customise ?: return null
    if (gender == Gender.NEUTRAL && !line.line.isNeutral) return null
    return NeutralMarking(
        onMark = { customise.markNeutral(line.line.id, it) },
        onPieces = if (gender == Gender.NEUTRAL || line.line.haveCount < 2) {
            null
        } else {
            { customise.markNeutralPieces(line.line.id, it) }
        },
    )
}

/**
 * Marks clothes as neutral, so that they are suggested for a younger sibling of any gender (XFER-08). If all of
 * [lines] have the mark, the same button makes them girls' or boys' clothes again, as the child is of that
 * [gender]. Not offered for a neutral child, whose clothes all count as neutral; there a mark that came along
 * with a copy or move can only be taken away.
 */
private fun InventoryLinks.neutralAction(lines: List<InventoryLineDetails>, gender: Gender): MenuAction? {
    val customise = customise ?: return null
    if (gender == Gender.NEUTRAL) {
        val marked = lines.filter { it.line.isNeutral }
        if (marked.isEmpty()) return null
        return MenuAction(backToGenderText(gender)) {
            customise.setNeutral(marked.map { it.line.id }, isNeutral = false, gender = gender)
        }
    }
    if (lines.isEmpty()) return null
    val isNeutral = lines.all { it.line.isNeutral }
    return MenuAction(if (isNeutral) backToGenderText(gender) else R.string.suggestion_neutral_mark) {
        customise.setNeutral(lines.map { it.line.id }, !isNeutral, gender)
    }
}

@StringRes
private fun noteLabel(note: String?): Int =
    if (note.isNullOrBlank()) R.string.customise_note_add else R.string.customise_note_edit
