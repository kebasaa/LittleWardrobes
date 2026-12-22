package io.github.kebasaa.littlewardrobes.ui.sync.conflicts

import io.github.kebasaa.littlewardrobes.data.backup.restore.fillHousehold
import io.github.kebasaa.littlewardrobes.data.db.DeviceEntity
import io.github.kebasaa.littlewardrobes.data.db.HouseholdEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncMeta
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.merge.MergeRepository
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhone
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhones
import io.github.kebasaa.littlewardrobes.data.sync.protocol.OpenConflict
import io.github.kebasaa.littlewardrobes.data.sync.protocol.SyncConflicts
import io.github.kebasaa.littlewardrobes.domain.merge.MergeRules
import java.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Every conflict that the review shows is about something with a name, and its values are in words (SYNC-14). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class ConflictTextsTest {
    @get:Rule
    val phones = SyncPhones()

    private val a by lazy { phones.add("a") }

    private val texts by lazy { ConflictTexts(RuntimeEnvironment.getApplication(), a.db) }

    /** A row in every synced table. */
    private suspend fun fill() {
        a.fillHousehold()
        a.writer.add(a.tables.households, HouseholdEntity("household", name = "Home"), householdId = "household")
        a.writer.add(
            a.tables.devices,
            DeviceEntity("phone", name = "Pixel", certificateFingerprint = "phone", pairedAt = Instant.EPOCH),
        )
    }

    @Test
    fun everyFieldThatCanBeShownHasAName() = runTest {
        fill()
        val rows = MergeRepository.rowsOf(a.db)
        assertEquals(a.tables.all.map { it.name }.toSet(), rows.map { it.table }.toSet())

        val unnamed = rows.flatMap { (table, row) ->
            val groups = MergeRules.of(table).groups
            val fields = row.fields.keys - groups.flatMap { it.fields }.toSet() + groups.map { it.name }
            fields.filterNot { SyncConflicts.isLeftOut(table, it) || conflictFieldLabel(table, it) != null }
                .map { "$table.$it" }
        }.distinct()

        assertEquals(emptyList<String>(), unnamed)
        // Left out: only what no screen changes.
        assertFalse(SyncConflicts.isLeftOut(Tables.CHILD, "correctedAge"))
        assertFalse(SyncConflicts.isLeftOut(Tables.INVENTORY_TRANSFER, SyncMeta.DELETED_AT))
    }

    private suspend fun question(table: String, id: String, field: String, kept: JsonElement, other: JsonElement) =
        texts.textOf(
            OpenConflict(
                1,
                table,
                field,
                checkNotNull(a.tables.all.single { it.name == table }.findVersion(id)),
                kept,
                other,
            ),
            SyncPhone.day,
        )

    @Test
    fun valuesAreInTheWordsOfTheScreens() = runTest {
        fill()
        val size = question(Tables.INVENTORY_LINE, "line-anna", "sizeKey", JsonPrimitive("eu68"), JsonPrimitive("eu74"))
        assertEquals("Anna: Hat, 68 · 3–6 months, Summer", size.title)
        assertEquals("Size: 68 · 3–6 months, or 74 · 6–9 months?", size.question)

        val season =
            question(Tables.INVENTORY_LINE, "line-anna", "season", JsonPrimitive("SUMMER"), JsonPrimitive("WINTER"))
        assertEquals("Season: Summer, or Winter?", season.question)

        val corrected =
            question(Tables.CHILD, "anna", "correctedAge", JsonPrimitive(false), JsonPrimitive(true))
        assertEquals("Use corrected age: off, or on?", corrected.question)

        val picture = question(Tables.CHILD, "anna", "photoAssetId", JsonPrimitive("photo"), JsonNull)
        assertEquals("Profile picture: a photo, or the baby icon?", picture.question)

        val weight = question(Tables.CHILD, "anna", "birthWeightG", JsonPrimitive(3400), JsonPrimitive(3450))
        assertEquals("Birth weight: 3400 g, or 3450 g?", weight.question)

        val item = question(Tables.INVENTORY_ITEM, "item-anna", "deletedAt", JsonNull, JsonPrimitive("2026-09-25"))
        assertEquals("Anna: Hat", item.title)
        val hats = question(Tables.INVENTORY_CATEGORY, "category-anna", "note", JsonPrimitive("wool"), JsonNull)
        assertEquals("Anna: Hats", hats.title)

        val category =
            question(Tables.INVENTORY_ITEM, "item-anna", "categoryId", JsonPrimitive("category-anna"), JsonNull)
        assertEquals("Category: Hats, or nothing?", category.question)

        val shoes = question(Tables.SHOE_SIZE_RECORD, "shoes-anna", "note", JsonPrimitive("new"), JsonNull)
        assertEquals("Anna: shoe size of Sep 25, 2026", shoes.title)
    }
}
