package io.github.kebasaa.littlewardrobes.domain.merge

import io.github.kebasaa.littlewardrobes.data.db.SyncMeta
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import java.util.Random
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Two versions of one row (work_plan.md B8 "Merge"). Phone "a" and phone "b" changed it. */
class RowMergeTest {
    private fun at(time: Long, device: String) = Hlc(time, 0, device)

    private fun json(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is Number -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        else -> JsonPrimitive(value.toString())
    }

    private fun values(fields: Array<out Pair<String, Any?>>): Map<String, JsonElement> =
        fields.associate { (name, value) -> name to json(value) }

    // As SyncedWriter does it.

    private fun created(clock: Hlc, vararg fields: Pair<String, Any?>): RowVersion {
        val values = values(fields)
        val clocks = (values.keys + DELETED_AT).associateWith { clock }
        return RowVersion("row", "home", clock, clock, deletedAt = null, clocks = clocks, fields = values)
    }

    private fun RowVersion.changed(clock: Hlc, vararg fields: Pair<String, Any?>): RowVersion {
        val values = values(fields)
        return copy(updatedAt = clock, clocks = clocks.changedAt(clock, values.keys), fields = this.fields + values)
    }

    private fun RowVersion.removed(clock: Hlc): RowVersion =
        copy(updatedAt = clock, deletedAt = clock, clocks = clocks.changedAt(clock, setOf(DELETED_AT)))

    private fun RowVersion.restored(clock: Hlc): RowVersion = removed(clock).copy(deletedAt = null)

    /** Merges in both orders, which must give the same, and once more, which must change nothing. */
    private fun merge(one: RowVersion, other: RowVersion, table: String = Tables.MEASUREMENT): MergedRow {
        val rules = MergeRules.of(table)
        val merged = mergeRows(one, other, rules)
        assertEquals(merged, mergeRows(other, one, rules))
        for (version in listOf(one, other)) {
            assertEquals(MergedRow(merged.row, emptyList()), mergeRows(merged.row, version, rules))
            assertEquals(MergedRow(merged.row, emptyList()), mergeRows(version, merged.row, rules))
        }
        return merged
    }

    private fun MergedRow.value(field: String): JsonElement? = row.fields[field]

    private val base = created(at(1, "a"), "heightCm" to 60.5, "weightKg" to 5.5, "note" to "x")

    @Test
    fun theNameOfTheRemovalIsThatOfTheDatabase() = assertEquals(SyncMeta.DELETED_AT, DELETED_AT)

    @Test
    fun changesOfDifferentFieldsAreBothKept() {
        val merged = merge(base.changed(at(5, "a"), "heightCm" to 61.5), base.changed(at(6, "b"), "weightKg" to 6.5))
        assertEquals(listOf(json(61.5), json(6.5)), listOf(merged.value("heightCm"), merged.value("weightKg")))
        assertEquals(emptyList<FieldConflict>(), merged.conflicts)
        assertEquals(at(6, "b"), merged.row.updatedAt)
    }

    @Test
    fun theLaterChangeOfTheSameFieldCountsAndTheOtherOneIsAConflict() {
        val merged = merge(base.changed(at(5, "a"), "heightCm" to 61.5), base.changed(at(6, "b"), "heightCm" to 62.5))
        assertEquals(json(62.5), merged.value("heightCm"))
        assertEquals(listOf(FieldConflict("heightCm", json(62.5), json(61.5), at(5, "a"))), merged.conflicts)
    }

    @Test
    fun aChangeThatKnewTheOtherOneIsNoConflict() {
        val first = base.changed(at(5, "a"), "heightCm" to 61.5)
        val merged = merge(first, first.changed(at(6, "b"), "heightCm" to 62.5))
        assertEquals(json(62.5), merged.value("heightCm"))
        assertEquals(emptyList<FieldConflict>(), merged.conflicts)
    }

    /** Nothing of phone "a" is in any field any more, and still "b" is known to have seen it. */
    @Test
    fun whatWasReplacedIsStillKnown() {
        val mine = created(at(1, "a"), "note" to "x")
        val theirs = mine.changed(at(2, "b"), "note" to "y").removed(at(3, "b")).restored(at(4, "b"))
        assertEquals(at(1, "a"), theirs.clocks["seen:a"])
        assertEquals(MergedRow(theirs, emptyList()), merge(mine, theirs))

        val changedAgain = mine.changed(at(9, "a"), "note" to "z")
        assertEquals(listOf(json("y")), merge(changedAgain, theirs).conflicts.map { it.other })
    }

    @Test
    fun equalValuesAreNoConflict() {
        val merged = merge(base.changed(at(5, "a"), "note" to "same"), base.changed(at(6, "b"), "note" to "same"))
        assertEquals(json("same"), merged.value("note"))
        assertEquals(emptyList<FieldConflict>(), merged.conflicts)
    }

    /** E.g. the same expected baby, or the same milestone: the IDs are fixed. */
    @Test
    fun whatOnlyOnePhoneFilledInIsKeptIfBothCreatedTheRow() {
        val filled = created(at(1, "a"), "name" to "Mia", "note" to null)
        val empty = created(at(9, "b"), "name" to null, "note" to "from b")
        val merged = merge(filled, empty, Tables.CHILD)
        assertEquals(listOf(json("Mia"), json("from b")), listOf(merged.value("name"), merged.value("note")))
        assertEquals(emptyList<FieldConflict>(), merged.conflicts)
        assertEquals(at(1, "a"), merged.row.createdAt)

        // Emptied on purpose later, it stays empty.
        val emptied = merged.row.changed(at(20, "b"), "name" to null)
        assertEquals(JsonNull, merge(merge(filled, empty, Tables.CHILD).row, emptied, Tables.CHILD).value("name"))
    }

    @Test
    fun emptyingIsAChangeButNoValueToAskAbout() {
        val emptied = base.changed(at(5, "a"), "note" to null)
        val before = merge(emptied, base.changed(at(6, "b"), "note" to "y"))
        assertEquals(json("y"), before.value("note"))
        assertEquals(emptyList<FieldConflict>(), before.conflicts)

        // The later one counts here too, and the text is not lost.
        val after = merge(emptied, base.changed(at(4, "b"), "note" to "y"))
        assertEquals(JsonNull, after.value("note"))
        assertEquals(listOf(FieldConflict("note", JsonNull, json("y"), at(4, "b"))), after.conflicts)
    }

    // Removed rows

    @Test
    fun aRowStaysRemovedIfTheRemovalIsLater() {
        val merged = merge(base.removed(at(7, "a")), base.changed(at(6, "b"), "note" to "y"))
        assertEquals(at(7, "a"), merged.row.deletedAt)
        // The change is in the row, which can be restored, and the user is asked.
        assertEquals(json("y"), merged.value("note"))
        assertEquals(
            listOf(FieldConflict(DELETED_AT, json(at(7, "a").toString()), JsonNull, at(6, "b"))),
            merged.conflicts,
        )
    }

    @Test
    fun aLaterChangeBringsARemovedRowBack() {
        val removed = base.removed(at(5, "a"))
        val merged = merge(removed, base.changed(at(6, "b"), "note" to "y"))
        assertNull(merged.row.deletedAt)
        assertEquals(
            listOf(FieldConflict(DELETED_AT, JsonNull, json(at(5, "a").toString()), at(5, "a"))),
            merged.conflicts,
        )
        // Removed again by somebody who knows that.
        assertNotNull(merge(removed, merged.row.removed(at(8, "a"))).row.deletedAt)
    }

    @Test
    fun removingOrRestoringAfterTheOtherPhoneIsNoConflict() {
        val removed = base.removed(at(5, "a"))
        assertEquals(MergedRow(removed, emptyList()), merge(base, removed))
        val restored = removed.restored(at(6, "b"))
        assertEquals(MergedRow(restored, emptyList()), merge(removed, restored))
    }

    @Test
    fun removedOnBothPhonesIsRemoved() {
        val merged = merge(base.removed(at(5, "a")), base.removed(at(6, "b")))
        assertEquals(at(6, "b"), merged.row.deletedAt)
        assertEquals(emptyList<FieldConflict>(), merged.conflicts)
    }

    @Test
    fun nobodyIsAskedAboutTheCleanupOfAPhoto() {
        val asset = created(at(1, "a"), "originalFileName" to "a.jpg")
        val merged = merge(asset.removed(at(5, "a")), asset.changed(at(4, "b"), "width" to 10), Tables.MEDIA_ASSET)
        assertNotNull(merged.row.deletedAt)
        assertEquals(emptyList<FieldConflict>(), merged.conflicts)
    }

    // Fields that belong together

    @Test
    fun aMilestoneHasADateOrAnAgeButNeverBoth() {
        val date = created(
            at(1, "a"), "date" to "2026-11-03", "approxAgeMonths" to null, "approxAgeMonthsTo" to null, "notes" to null,
        )
        val age = created(
            at(2, "b"), "date" to null, "approxAgeMonths" to 9, "approxAgeMonthsTo" to 10, "notes" to "at home",
        )
        val merged = merge(date, age, Tables.MILESTONE_RECORD)
        assertEquals(age.fields, merged.row.fields)
        val achieved = listOf("date", "approxAgeMonths", "approxAgeMonthsTo")
        assertEquals(
            listOf(
                FieldConflict(
                    "achieved",
                    kept = JsonObject(age.fields.filterKeys { it in achieved }),
                    other = JsonObject(date.fields.filterKeys { it in achieved }),
                    otherHlc = at(1, "a"),
                ),
            ),
            merged.conflicts,
        )
    }

    @Test
    fun oneOfTheAgesIsNotMixedWithTheOther() {
        val record = created(at(1, "a"), "date" to null, "approxAgeMonths" to 9, "approxAgeMonthsTo" to 12)
        val merged = merge(
            record.changed(at(5, "a"), "approxAgeMonthsTo" to 10),
            record.changed(at(6, "b"), "approxAgeMonths" to 11),
            Tables.MILESTONE_RECORD,
        )
        assertEquals(json(11), merged.value("approxAgeMonths"))
        assertEquals(json(12), merged.value("approxAgeMonthsTo"))
        assertEquals(listOf("achieved"), merged.conflicts.map { it.field })
    }

    // Fields for which "empty" says something

    @Test
    fun twoDatesOfArchivingAreNoConflict() {
        val child = created(at(1, "a"), "archivedAt" to null)
        val one = child.changed(at(5, "a"), "archivedAt" to "2026-12-18")
        val other = child.changed(at(6, "b"), "archivedAt" to "2026-12-19")
        assertEquals(emptyList<FieldConflict>(), merge(one, other, Tables.CHILD).conflicts)

        val back = one.changed(at(7, "a"), "archivedAt" to null)
        assertEquals(listOf(json("2026-12-19")), merge(back, other, Tables.CHILD).conflicts.map { it.other })
    }

    /** Whoever adds a category wants to see it. */
    @Test
    fun addingWhatTheOtherPhoneArchivedShowsIt() {
        val archived = created(at(1, "a"), "archivedAt" to null).changed(at(2, "a"), "archivedAt" to "2026-12-18")
        val merged = merge(archived, created(at(5, "b"), "archivedAt" to null), Tables.INVENTORY_CATEGORY)
        assertEquals(JsonNull, merged.value("archivedAt"))
    }

    @Test
    fun aBirthThatWasUndoneIsAskedAbout() {
        val born = created(at(1, "a"), "birthDate" to "2026-12-01")
        val merged = merge(
            born.changed(at(5, "a"), "birthDate" to null),
            born.changed(at(6, "b"), "birthDate" to "2026-12-02"),
            Tables.CHILD,
        )
        assertEquals(listOf(FieldConflict("birthDate", json("2026-12-02"), JsonNull, at(5, "a"))), merged.conflicts)
    }

    // Any history

    private val fields = listOf("date", "approxAgeMonths", "approxAgeMonthsTo", "notes", "archivedAt", "count")

    /** Phones that change, remove and restore one row, and now and then sync with each other. */
    private inner class Household(private val random: Random, count: Int) {
        val devices = listOf("a", "b", "c").take(count)
        val rows = mutableMapOf<String, RowVersion>()
        private var time = 0L

        /** Each phone has its own idea of the time, but a change is later than what it changes. */
        private fun next(device: String): Hlc {
            time += 10
            return at(maxOf(time + random.nextInt(60), (rows[device]?.updatedAt?.wallMillis ?: 0) + 1), device)
        }

        fun change(device: String) {
            val row = rows[device]
            val clock = next(device)
            val text = "v${random.nextInt(4)}"
            rows[device] = when {
                row == null -> created(
                    clock, "date" to text.takeIf { random.nextBoolean() }, "approxAgeMonths" to null,
                    "approxAgeMonthsTo" to null, "notes" to text.takeIf { random.nextBoolean() },
                    "archivedAt" to null, "count" to random.nextInt(4),
                )
                row.deletedAt != null -> row.restored(clock)
                else -> when (random.nextInt(6)) {
                    0 -> row.removed(clock)
                    1 -> row.changed(clock, "date" to text, "approxAgeMonths" to null)
                    2 -> row.changed(clock, "date" to null, "approxAgeMonths" to random.nextInt(9))
                    3 -> row.changed(clock, "notes" to text.takeIf { random.nextBoolean() })
                    4 -> row.changed(clock, "archivedAt" to text.takeIf { random.nextBoolean() })
                    else -> row.changed(clock, "count" to random.nextInt(9))
                }
            }
        }

        /** Returns the new conflicts. */
        fun sync(one: String, other: String): List<FieldConflict> =
            receive(from = one, to = other) + receive(from = other, to = one)

        private fun receive(from: String, to: String): List<FieldConflict> {
            val sent = rows[from] ?: return emptyList()
            val mine = rows[to]
            val merged = if (mine == null) MergedRow(sent, emptyList()) else merge(mine, sent, Tables.MILESTONE_RECORD)
            rows[to] = merged.row
            return merged.conflicts
        }

        fun syncAll(): List<FieldConflict> =
            devices.flatMap { one -> devices.filter { it > one }.flatMap { sync(one, it) } }

        fun live() {
            change(devices.first())
            repeat(2 + random.nextInt(10)) {
                val device = devices[random.nextInt(devices.size)]
                val other = devices[random.nextInt(devices.size)]
                if (random.nextInt(4) == 0 && device != other) sync(device, other) else change(device)
            }
        }
    }

    @Test
    fun allPhonesComeToTheSameResult() {
        for (seed in 0L until 2_000) {
            val household = Household(Random(seed), count = 2 + (seed % 2).toInt())
            household.live()
            repeat(3) { household.syncAll() }

            assertEquals("Seed $seed", 1, household.rows.values.toSet().size)
            assertEquals("Seed $seed", emptyList<FieldConflict>(), household.syncAll())
        }
    }

    @Test
    fun theOrderInWhichThreePhonesMeetDoesNotMatter() {
        val rules = MergeRules.of(Tables.MILESTONE_RECORD)
        for (seed in 0L until 2_000) {
            val household = Household(Random(seed), count = 3)
            household.live()
            val rows = household.rows.values.toList()
            if (rows.size < 3) continue
            val results = listOf(listOf(0, 1, 2), listOf(0, 2, 1), listOf(1, 2, 0)).map { (first, second, third) ->
                mergeRows(mergeRows(rows[first], rows[second], rules).row, rows[third], rules).row
            }
            assertTrue("Seed $seed", results.all { it.looksLike(results.first()) })
        }
    }

    /** Whatever a phone had set and the other one did not know is in the result or in a conflict. */
    @Test
    fun noValueIsLost() {
        var conflictCount = 0
        for (seed in 0L until 2_000) {
            val household = Household(Random(seed), count = 2)
            household.live()
            val (mine, theirs) = household.devices.map { household.rows[it] ?: created(at(0, it), "count" to 0) }
            if (mine.fields.keys != theirs.fields.keys) continue
            val merged = merge(mine, theirs, Tables.MILESTONE_RECORD)
            conflictCount += merged.conflicts.size
            for ((version, other) in listOf(mine to theirs, theirs to mine)) {
                for (field in fields - "archivedAt") {
                    val value = version.fields.getValue(field)
                    val clock = version.clocks[field] ?: continue
                    if (value is JsonNull || other.hasChange(clock)) continue
                    val isKept = merged.value(field) == value
                    val isAskedAbout = merged.conflicts.any {
                        it.other == value || (it.other as? JsonObject)?.get(field) == value
                    }
                    assertTrue("Seed $seed, $field", isKept || isAskedAbout)
                }
            }
        }
        assertTrue(conflictCount > 100)
    }
}
