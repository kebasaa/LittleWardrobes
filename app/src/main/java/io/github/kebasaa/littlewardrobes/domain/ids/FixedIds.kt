package io.github.kebasaa.littlewardrobes.domain.ids

import java.util.UUID

/**
 * IDs for rows that are unique by their content (work_plan.md B3). Two phones that add the same
 * thing before they sync get the same ID, so the merge sees one row instead of two.
 *
 * All other rows, including custom categories and items, use [uuidV7].
 *
 * **Never change what goes into an ID**: rows already stored, exported or on another phone would
 * no longer match. FixedIdsTest has known values to guard this.
 */
object FixedIds {
    /** The category [builtInKey] of the catalogue in the profile [childId]. */
    fun inventoryCategory(childId: String, builtInKey: String): String =
        nameBased("InventoryCategory", childId, builtInKey)

    /** The item [builtInKey] of the catalogue in the profile [childId]. */
    fun inventoryItem(childId: String, builtInKey: String): String =
        nameBased("InventoryItem", childId, builtInKey)

    /**
     * The line of [itemId] for a size slot and a season, for built-in and custom items alike.
     * [season] is the value stored in the database, e.g. `SUMMER`. Both are null for essentials.
     */
    fun inventoryLine(itemId: String, sizeKey: String?, season: String?): String =
        nameBased("InventoryLine", itemId, sizeKey, season)

    /** The values of one baby (from 1) in a pregnancy entry. */
    fun pregnancyBabyValues(entryId: String, babyIndex: Int): String =
        nameBased("PregnancyBabyValues", entryId, babyIndex.toString())

    /** The child profile of an expected baby (from 1). Other children have random IDs. */
    fun expectedBaby(pregnancyId: String, babyIndex: Int): String =
        nameBased("Child", pregnancyId, babyIndex.toString())

    /**
     * The record that a child reached a milestone. [definitionKey] is the value stored in the
     * database, e.g. `builtin:gross.walk_alone`.
     */
    fun milestoneRecord(childId: String, definitionKey: String): String =
        nameBased("MilestoneRecord", childId, definitionKey)

    /** The photo or video file with this content. [sha256] is lower-case hex. */
    fun mediaAsset(sha256: String): String = nameBased("MediaAsset", sha256)

    /** Each part is written with its length, so different parts can never give the same name. */
    private fun nameBased(table: String, vararg parts: String?): String {
        val name = listOf(table, *parts).joinToString(separator = "") { part ->
            if (part == null) "-;" else "${part.length}:$part;"
        }
        return UUID.nameUUIDFromBytes(name.toByteArray(Charsets.UTF_8)).toString()
    }
}
