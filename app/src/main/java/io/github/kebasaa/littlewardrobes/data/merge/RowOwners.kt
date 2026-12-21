package io.github.kebasaa.littlewardrobes.data.merge

import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.domain.merge.RowVersion
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Finds the children and pregnancies that a row belongs to, i.e. with which of them it is deleted for good
 * (`ErasureRepository`). Those without any are for the whole household.
 *
 * @param find a row by its key, also a removed one.
 * @param childrenOf the children and expected babies of a pregnancy, also the removed ones.
 */
internal class RowOwners(
    private val find: suspend (RowKey) -> RowVersion?,
    private val childrenOf: suspend (pregnancyId: String) -> List<RowVersion>,
) {
    private val known = mutableMapOf<RowKey, Set<RowKey>>()

    suspend fun of(table: String, row: RowVersion): Set<RowKey> {
        val key = RowKey(table, row.id)
        return known[key] ?: ownersOf(table, row).also { known[key] = it }
    }

    private suspend fun ownersOf(table: String, row: RowVersion): Set<RowKey> = when (table) {
        Tables.CHILD -> setOf(RowKey(Tables.CHILD, row.id)) + pregnancyOfBaby(row)
        Tables.PREGNANCY -> setOf(RowKey(Tables.PREGNANCY, row.id))
        Tables.PREGNANCY_ENTRY -> setOfNotNull(row.text("pregnancyId")?.let { RowKey(Tables.PREGNANCY, it) })
        Tables.PREGNANCY_BABY_VALUES -> ownersOfValues(row)
        Tables.INVENTORY_TRANSFER -> ownersOfChild(row.text("fromChildId")) + ownersOfChild(row.text("toChildId"))
        Tables.INVENTORY_CATEGORY,
        Tables.INVENTORY_ITEM,
        Tables.INVENTORY_LINE,
        Tables.MEASUREMENT,
        Tables.CLOTHING_SIZE_RECORD,
        Tables.SIZE_OVERRIDE,
        Tables.SHOE_SIZE_RECORD,
        Tables.MILESTONE_RECORD,
        Tables.TIMELINE_EVENT,
        -> ownersOfChild(row.text("childId"))
        Tables.MEDIA_LINK -> ownersOfLink(row)
        else -> emptySet()
    }

    /** Only for a baby that began with the pregnancy. Another child can be linked to it and unlinked again. */
    private fun pregnancyOfBaby(child: RowVersion): Set<RowKey> {
        val pregnancyId = child.text("pregnancyId") ?: return emptySet()
        val babyIndex = child.number("babyIndex") ?: return emptySet()
        val isItsBaby = child.id == FixedIds.expectedBaby(pregnancyId, babyIndex)
        return if (isItsBaby) setOf(RowKey(Tables.PREGNANCY, pregnancyId)) else emptySet()
    }

    private suspend fun ownersOfChild(id: String?): Set<RowKey> {
        val key = RowKey(Tables.CHILD, id ?: return emptySet())
        val child = find(key) ?: return setOf(key)
        return of(Tables.CHILD, child)
    }

    /** The pregnancy, and the child that is this baby of it. */
    private suspend fun ownersOfValues(values: RowVersion): Set<RowKey> {
        val entry = values.text("entryId")?.let { find(RowKey(Tables.PREGNANCY_ENTRY, it)) }
        val pregnancyId = entry?.text("pregnancyId") ?: return emptySet()
        val babyIndex = values.number("babyIndex") ?: return emptySet()
        val babies = childrenOf(pregnancyId).filter { it.number("babyIndex") == babyIndex }.map { it.id }
        return setOf(RowKey(Tables.PREGNANCY, pregnancyId)) +
            (babies + FixedIds.expectedBaby(pregnancyId, babyIndex)).map { RowKey(Tables.CHILD, it) }
    }

    private suspend fun ownersOfLink(link: RowVersion): Set<RowKey> {
        val table = link.text("ownerTable") ?: return emptySet()
        val id = link.text("ownerId") ?: return emptySet()
        if (table == Tables.MEDIA_LINK) return emptySet()
        return find(RowKey(table, id))?.let { of(table, it) }.orEmpty()
    }
}

internal fun RowVersion.text(field: String): String? = (fields[field] as? JsonPrimitive)?.contentOrNull

private fun RowVersion.number(field: String): Int? = (fields[field] as? JsonPrimitive)?.intOrNull
