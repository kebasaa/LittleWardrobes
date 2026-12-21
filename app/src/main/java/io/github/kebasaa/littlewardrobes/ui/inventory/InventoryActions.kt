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
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.backToGenderText
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.category
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.item
import io.github.kebasaa.littlewardrobes.ui.inventory.customise.neutralOrText

// What the menus of the inventory offer. While a list is empty, its menu is not shown at all.

/** A long press on a size. */
internal fun InventoryLinks.sizeActions(childId: String, sizeKey: String): List<MenuAction> =
    listOfNotNull(
        onTransfer?.let { open ->
            MenuAction(R.string.inventory_transfer_size) { open(TransferRoute(childId, sizeKey)) }
        },
    )

/** The menu beside the season tabs. */
internal fun InventoryLinks.seasonActions(childId: String, sizeKey: String, season: Season): List<MenuAction> =
    listOfNotNull(
        onTransfer?.let { open ->
            MenuAction(R.string.inventory_transfer_season) {
                open(TransferRoute(childId, sizeKey, season.name))
            }
        },
    )

/**
 * The menu of a category. [line] is any line in it: clothing gives its size and season too.
 *
 * @param inCategory the lines that get the neutral mark from here, or lose it: see [neutralAction].
 * @param gender of the child.
 */
internal fun InventoryLinks.categoryActions(
    line: InventoryLineDetails,
    inCategory: List<InventoryLineDetails> = emptyList(),
    gender: Gender = Gender.NEUTRAL,
): List<MenuAction> =
    listOfNotNull(
        customise?.let { MenuAction(R.string.customise_rename) { it.askName(line.category) } },
        customise?.let { MenuAction(noteLabel(line.categoryNote)) { it.askCategoryNote(line) } },
        neutralAction(inCategory, gender),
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

/**
 * Shown below an open line.
 *
 * @param gender of the child, which decides about the neutral mark: see [neutralAction].
 */
internal fun InventoryLinks.lineActions(
    line: InventoryLineDetails,
    gender: Gender = Gender.NEUTRAL,
): List<MenuAction> =
    listOfNotNull(
        editAction(line) ?: customise?.let { MenuAction(R.string.customise_rename) { it.askName(line.item) } },
        customise?.let { MenuAction(noteLabel(line.line.note)) { it.askLineNote(line) } },
        // Only clothing is handed down by gender (XFER-08).
        if (line.categoryKind == InventoryKind.CLOTHING) neutralAction(line, gender) else null,
        onTransfer?.let { open ->
            MenuAction(R.string.inventory_transfer) {
                open(TransferRoute(fromChildId = line.line.childId, lineId = line.line.id))
            }
        },
        customise?.let { MenuAction(R.string.customise_remove) { it.remove(line.item, line.line.place) } },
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

/** As below, for one line. With several pieces the parents are asked how many of them are neutral. */
private fun InventoryLinks.neutralAction(line: InventoryLineDetails, gender: Gender): MenuAction? {
    val customise = customise ?: return null
    if (gender == Gender.NEUTRAL || line.line.haveCount < 2) return neutralAction(listOf(line), gender)
    val label = if (line.line.isNeutral) neutralOrText(gender) else R.string.suggestion_neutral_mark
    return MenuAction(label) { customise.askNeutral(line, gender) }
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
