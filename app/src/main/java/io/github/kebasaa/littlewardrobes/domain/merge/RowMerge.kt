package io.github.kebasaa.littlewardrobes.domain.merge

import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The clock of [RowVersion.deletedAt] in [RowVersion.clocks], as `SyncMeta.DELETED_AT`. */
internal const val DELETED_AT = "deletedAt"

/** A row of any synced table, as one phone or a file has it. Also the form in which rows are sent. */
@Serializable
data class RowVersion(
    val id: String,
    val householdId: String,
    val createdAt: Hlc,
    val updatedAt: Hlc,
    /** Null if the row is live. */
    val deletedAt: Hlc? = null,
    /** `SyncMeta.fieldClocks` */
    val clocks: Map<String, Hlc>,
    /** The values by the name of the field, without the ones above. */
    val fields: Map<String, JsonElement>,
) {
    /** The last change of each device that this version includes. */
    internal val seen: Map<String, Hlc> get() = latestByDevice(clocks.values + createdAt + updatedAt)

    /** See [seen]. */
    fun lastChanges(): Collection<Hlc> = seen.values

    fun hasChange(clock: Hlc): Boolean = seen.includes(clock)

    /** Whether the user sees the same in both. */
    fun looksLike(other: RowVersion): Boolean =
        fields == other.fields && (deletedAt == null) == (other.deletedAt == null)
}

/**
 * Two phones changed a value without knowing of each other, and [other] lost.
 *
 * @property field the name of the field or of the [FieldGroup]; [DELETED_AT] if one phone removed the row while
 *   the other one changed it. The value is then the time of the removal, or null for "not removed".
 * @property kept for a group, an object with all its fields. The same for [other].
 * @property otherHlc the change that [other] comes from.
 */
data class FieldConflict(val field: String, val kept: JsonElement, val other: JsonElement, val otherHlc: Hlc)

data class MergedRow(val row: RowVersion, val conflicts: List<FieldConflict>)

/**
 * Puts two versions of the same row together (work_plan.md B8 "Merge"). The result is the same whichever comes
 * first, and merging one of them again changes nothing.
 *
 * - If one version includes all changes of the other, it is the result.
 * - Else the later change of each field counts. A value that loses against a change that did not know it is a
 *   [FieldConflict], unless it means the same or is empty ([MergeRules.meaningfulEmpty]).
 * - A field that has been empty since the row was created does not count as a change. So if two phones created
 *   the same row (`FixedIds`), what only one of them filled in is kept.
 * - A removed row stays removed only if nothing was changed later on the other phone.
 * - An archiving made while [MergeRules.unarchivedBy] was empty gives way to a value of it set at the same time on
 *   the other phone, without a conflict: the twins case of B8.
 */
fun mergeRows(mine: RowVersion, theirs: RowVersion, rules: MergeRules = MergeRules()): MergedRow {
    require(mine.id == theirs.id) { "Two different rows" }
    val mineSeen = mine.seen
    val theirsSeen = theirs.seen
    if (mineSeen.includesAll(theirsSeen)) return MergedRow(mine, emptyList())
    if (theirsSeen.includesAll(mineSeen)) return MergedRow(theirs, emptyList())

    val fields = mutableMapOf<String, JsonElement>()
    val clocks = mutableMapOf<String, Hlc>()
    val conflicts = mutableListOf<FieldConflict>()
    val unarchiving = unarchiving(mine, theirs, rules)
    for (group in groupsOf(mine, theirs, rules)) {
        val my = Value(mine, group)
        val their = Value(theirs, group)
        if (unarchiving != null && group.name == MergeRules.ARCHIVED_AT) {
            val kept = if (unarchiving === mine) my else their
            fields += kept.fields
            clocks += kept.clocks
            continue
        }
        val isMineKept = my >= their
        val kept = if (isMineKept) my else their
        val other = if (isMineKept) their else my
        fields += kept.fields
        clocks += kept.clocks
        val otherClock = other.clock
        val isConcurrent = otherClock != null && !(if (isMineKept) mineSeen else theirsSeen).includes(otherClock)
        if (otherClock != null && isConcurrent && other.isLostAgainst(kept, group, rules)) {
            conflicts += FieldConflict(group.name, kept.asJson(), other.asJson(), otherClock)
        }
    }

    val removal = listOfNotNull(mine.deletedAt, theirs.deletedAt).maxOrNull()
    val lastEdit = clocks.values.maxOrNull()
    val lastRevival = listOf(mine, theirs).filter { it.deletedAt == null }
        .mapNotNull { it.clocks[DELETED_AT] }.maxOrNull()
    val isRemoved = removal != null &&
        (lastEdit == null || removal > lastEdit) && (lastRevival == null || removal > lastRevival)
    listOfNotNull(mine.clocks[DELETED_AT], theirs.clocks[DELETED_AT]).maxOrNull()?.let { clocks[DELETED_AT] = it }
    if (rules.asksAboutRemoval) removalConflict(mine, theirs, isRemoved)?.let { conflicts += it }

    val merged = RowVersion(
        id = mine.id,
        householdId = minOf(mine.householdId, theirs.householdId),
        createdAt = minOf(mine.createdAt, theirs.createdAt),
        updatedAt = maxOf(mine.updatedAt, theirs.updatedAt),
        deletedAt = removal.takeIf { isRemoved },
        clocks = clocksOf(clocks, latestByDevice(mineSeen.values + theirsSeen.values)),
        fields = fields,
    )
    return MergedRow(merged, conflicts)
}

/**
 * The version whose `archivedAt` counts whatever its clock, if the other one archived the row while
 * [MergeRules.unarchivedBy] was empty there and this one set that field without knowing of it. Null otherwise.
 */
private fun unarchiving(mine: RowVersion, theirs: RowVersion, rules: MergeRules): RowVersion? {
    val field = rules.unarchivedBy ?: return null
    fun JsonElement?.isEmpty(): Boolean =
        this == null || this is JsonNull || (this is JsonPrimitive && isString && content.isBlank())
    fun unarchives(setting: RowVersion, archived: RowVersion): Boolean {
        val setAt = setting.clocks[field] ?: return false
        return archived.fields[MergeRules.ARCHIVED_AT].isEmpty().not() && archived.fields[field].isEmpty() &&
            setting.fields[MergeRules.ARCHIVED_AT].isEmpty() && !setting.fields[field].isEmpty() &&
            setAt != setting.createdAt && !archived.seen.includes(setAt)
    }
    return when {
        unarchives(mine, theirs) -> mine
        unarchives(theirs, mine) -> theirs
        else -> null
    }
}

/** The fields that are merged each for itself, as groups of one, and those that belong together. */
private fun groupsOf(mine: RowVersion, theirs: RowVersion, rules: MergeRules): List<FieldGroup> {
    val inGroups = rules.groups.flatMap { it.fields }.toSet()
    val single = mine.fields.keys + theirs.fields.keys - inGroups
    return rules.groups + single.map { FieldGroup(it, listOf(it)) }
}

/** What a version says about a field or group. The greater one is kept. */
private class Value(version: RowVersion, group: FieldGroup) : Comparable<Value> {
    val fields: Map<String, JsonElement> = version.fields.filterKeys { it in group.fields }

    val isEmpty: Boolean = fields.values.all { it.isBlank() }

    private val stored: Map<String, Hlc> = version.clocks.filterKeys { it in group.fields }

    /** Archiving is different: whoever adds something that the other phone has archived wants to see it. */
    private val isUntouched: Boolean = isEmpty && group.name != MergeRules.ARCHIVED_AT &&
        stored.values.all { it == version.createdAt }

    val clocks: Map<String, Hlc> = if (isUntouched) emptyMap() else stored

    /** Null if nobody has set it yet: older than any change. */
    val clock: Hlc? = clocks.values.maxOrNull()

    override fun compareTo(other: Value): Int = when {
        clock == other.clock -> fields.toSortedMap().toString().compareTo(other.fields.toSortedMap().toString())
        clock == null -> -1
        other.clock == null -> 1
        else -> clock.compareTo(other.clock)
    }

    fun isLostAgainst(kept: Value, group: FieldGroup, rules: MergeRules): Boolean = when {
        fields == kept.fields -> false
        group.name == MergeRules.ARCHIVED_AT -> isEmpty != kept.isEmpty
        isEmpty -> group.name in rules.meaningfulEmpty
        else -> true
    }

    fun asJson(): JsonElement = fields.values.singleOrNull() ?: JsonObject(fields)

    private fun JsonElement.isBlank(): Boolean =
        this is JsonNull || (this is JsonPrimitive && isString && content.isBlank())
}

/** If exactly one phone has removed the row, and neither knew what the other one did. */
private fun removalConflict(mine: RowVersion, theirs: RowVersion, isRemoved: Boolean): FieldConflict? {
    val removed = listOf(mine, theirs).singleOrNull { it.deletedAt != null } ?: return null
    val live = if (removed === mine) theirs else mine
    val removal = checkNotNull(removed.deletedAt)
    if (live.seen.includes(removal)) return null
    val time = JsonPrimitive(removal.toString())
    if (!isRemoved) return FieldConflict(DELETED_AT, kept = JsonNull, other = time, otherHlc = removal)
    val unknownChange = live.seen.values.filterNot { removed.seen.includes(it) }.maxOrNull() ?: return null
    return FieldConflict(DELETED_AT, kept = time, other = JsonNull, otherHlc = unknownChange)
}
