package io.github.kebasaa.littlewardrobes.domain.transfer

import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds

/** A category or item of the receiving child: created if [before] is null, else changed. */
data class Change<T>(val before: T?, val after: T)

/** What happens to one line of the selection. */
data class LineChange(
    /** The line that is copied or moved. If only its neutral pieces are, it has those alone: see [rest]. */
    val source: WardrobeLine,
    /**
     * The line the receiving child has already, which is merged. Null if it has none. If two selected lines
     * go into the same one, this is how the first has left it: undo them from the last to the first.
     */
    val before: WardrobeLine?,
    /** The receiving child's line afterwards. */
    val after: WardrobeLine,
    /** The receiving child's item afterwards, with the name it has there. */
    val item: WardrobeItem,
    /**
     * If only the neutral pieces of a line are copied or moved, the giving child's whole line and what a move
     * leaves of it. Null if all of it is copied or moved.
     */
    val rest: Change<WardrobeLine>? = null,
) {
    val isMerged: Boolean get() = before != null
}

/**
 * Everything that a copy or move changes for the receiving child, and so also what the preview shows
 * (XFER-06) and what undoing puts back. A move removes the [LineChange.source] lines besides, or leaves their
 * [LineChange.rest].
 */
data class TransferPlan(
    /** Only those that are created or changed. */
    val categories: List<Change<WardrobeCategory>>,
    val items: List<Change<WardrobeItem>>,
    /** One for each selected line, in display order. */
    val lines: List<LineChange>,
)

/**
 * Where the receiving child has [category], or gets it: a built-in one has a fixed ID (work_plan.md B3).
 * For one of the parents' own, the ID is made from the original's, so that the same copy made on two
 * phones, or made again, gives one category and not two.
 */
fun receivedCategoryId(toChildId: String, category: WardrobeCategory): String =
    FixedIds.inventoryCategory(toChildId, category.builtInKey ?: copyKey(category.id))

/** As [receivedCategoryId], for an item. */
fun receivedItemId(toChildId: String, item: WardrobeItem): String =
    FixedIds.inventoryItem(toChildId, item.builtInKey ?: copyKey(item.id))

/** Never a key of the catalogue: those start with their kind and a dot. */
private fun copyKey(originalId: String): String = "copy:$originalId"

/**
 * Copies the [selected] lines of [source] to [target] (work_plan.md B10 "Copy and move"). Nothing is
 * stored here; IDs that [source] does not have are left out.
 *
 * - **Items and categories** are matched by their key in the catalogue. One of the parents' own matches
 *   its earlier copy or original, else one with the same name in the same category. What the receiving
 *   child does not have is created with its name, picture and note.
 * - **What the receiving child uses stays as it is**, its names and category notes included. An item or
 *   category left over from before, without a line, takes over what has no value yet.
 * - **A line that is there already** is merged: what they have is added up, the larger wanted number
 *   counts, and the notes are joined. For the neutral mark see [NeutralMark.together].
 *
 * @param neutralOnly takes only the neutral pieces of a line that has others as well (XFER-08). Lines without a
 *   neutral piece, which the parents selected themselves, are taken as a whole.
 */
fun planTransfer(
    source: Wardrobe,
    selected: Set<String>,
    target: Wardrobe,
    neutralOnly: Boolean = false,
): TransferPlan {
    require(source.childId != target.childId) { "Nothing can be copied to the same child" }
    return TransferPlanner(source, target, neutralOnly).plan(selected)
}

private class TransferPlanner(
    private val source: Wardrobe,
    private val target: Wardrobe,
    private val neutralOnly: Boolean,
) {
    private val sourceCategories = source.categories.associateBy { it.id }
    private val targetCategories = target.categories.associateBy { it.id }
    private val targetItems = target.items.associateBy { it.id }

    /** The target's rows by the ID that their copy would have in the source: what the source has from there. */
    private val originalCategories = target.categories.associateBy { receivedCategoryId(source.childId, it) }
    private val originalItems = target.items.associateBy { receivedItemId(source.childId, it) }

    /** The target's lines as they are after the lines planned so far: two can go into the same one. */
    private val targetLines = target.lines.associateBy { it.id }.toMutableMap()

    /** What the parents see of the target. */
    private val usedItems = target.lines.map { it.itemId }.toSet()
    private val usedCategories = target.items.filter { it.id in usedItems }.map { it.categoryId }.toSet()

    /** The target's categories by the ID of the source's, once they have been needed. */
    private val categories = LinkedHashMap<String, Change<WardrobeCategory>>()

    fun plan(selected: Set<String>): TransferPlan {
        val linesByItem = source.lines.filter { it.id in selected }.groupBy { it.itemId }
        // Without its category a line cannot be shown, so it cannot have been selected either.
        val items = source.items.filter { it.id in linesByItem && it.categoryId in sourceCategories }
            .sortedBy { item -> source.categories.indexOfFirst { it.id == item.categoryId } }
        val changes = items.map { item -> item to receive(item) }
        return TransferPlan(
            categories = categories.values.filter { it.before != it.after },
            items = changes.map { (_, change) -> change }.filter { it.before != it.after },
            lines = changes.flatMap { (item, change) ->
                linesByItem.getValue(item.id).map { receive(it, change.after) }
            },
        )
    }

    /** The copy of [item] made earlier, or the one that [item] was copied from, else one of the same name. */
    private fun matchItem(item: WardrobeItem): WardrobeItem? =
        targetItems[receivedItemId(target.childId, item)]
            ?: originalItems[item.id]
            ?: sameOwnItem(item)

    private fun sameOwnItem(item: WardrobeItem): WardrobeItem? {
        if (item.builtInKey != null) return null
        val category = matchCategory(sourceCategories.getValue(item.categoryId)) ?: return null
        return target.items.firstOrNull {
            it.builtInKey == null && it.categoryId == category.id && sameName(it.name, item.name)
        }
    }

    /** As [matchItem]. */
    private fun matchCategory(category: WardrobeCategory): WardrobeCategory? =
        targetCategories[receivedCategoryId(target.childId, category)]
            ?: originalCategories[category.id]
            ?: target.categories.firstOrNull {
                category.builtInKey == null && it.builtInKey == null && it.kind == category.kind &&
                    sameName(it.name, category.name)
            }

    private fun receive(item: WardrobeItem): Change<WardrobeItem> {
        val match = matchItem(item)
        val category = sourceCategories.getValue(item.categoryId)
        if (match == null) {
            val created = item.copy(
                id = receivedItemId(target.childId, item),
                categoryId = receiveCategory(category).id,
            )
            return Change(before = null, after = created)
        }
        // The parents may have put their item into another category for this child: it stays there.
        val home = targetCategories[match.categoryId]
        val homeId = if (home == null || home == matchCategory(category)) receiveCategory(category).id else home.id
        val name = if (match.id in usedItems) match.name else match.name ?: item.name
        return Change(before = match, after = match.copy(categoryId = homeId, name = name))
    }

    private fun receiveCategory(category: WardrobeCategory): WardrobeCategory =
        categories.getOrPut(category.id) {
            val match = matchCategory(category)
            val after = when {
                match == null -> category.copy(id = receivedCategoryId(target.childId, category))
                match.id in usedCategories -> match
                else -> match.copy(name = match.name ?: category.name, note = match.note ?: category.note)
            }
            Change(before = match, after = after)
        }.after

    private fun receive(whole: WardrobeLine, item: WardrobeItem): LineChange {
        val rest = if (neutralOnly) restOf(whole) else null
        val line = if (rest == null) {
            whole
        } else {
            whole.copy(have = whole.have - rest.have, neutral = NeutralMark.All)
        }
        val id = FixedIds.inventoryLine(item.id, line.sizeKey, line.season?.name)
        val before = targetLines[id]
        val after = if (before == null) {
            line.copy(id = id, itemId = item.id)
        } else {
            before.copy(
                have = before.have + line.have,
                want = maxOf(before.want, line.want),
                note = joinNotes(before.note, line.note),
                neutral = before.neutral.together(before.have, line.neutral, line.have),
            )
        }
        targetLines[id] = after
        return LineChange(
            source = line,
            before = before,
            after = after,
            item = item,
            rest = rest?.let { Change(before = whole, after = it) },
        )
    }

    /** [line] without its neutral pieces; null if it has none or no others. As many as before are still needed. */
    private fun restOf(line: WardrobeLine): WardrobeLine? {
        val neutral = line.neutral.piecesOf(line.have)
        if (neutral == 0 || neutral == line.have) return null
        return line.copy(
            have = line.have - neutral,
            want = (line.want - neutral).coerceAtLeast(0),
            neutral = NeutralMark.None,
        )
    }

    private fun sameName(one: String?, other: String?): Boolean =
        one != null && other != null && one.trim().equals(other.trim(), ignoreCase = true)
}

/** Both notes, the receiving child's first, without repeating what it says already. */
internal fun joinNotes(own: String?, added: String?): String? {
    if (own.isNullOrBlank()) return added ?: own
    if (added.isNullOrBlank()) return own
    val known = own.lines().map { it.trim() }.toSet()
    val new = added.lines().filter { it.trim() !in known }
    return (listOf(own) + new).joinToString("\n")
}
