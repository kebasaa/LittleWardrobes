package io.github.kebasaa.littlewardrobes.data.db

import app.cash.turbine.test
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedTable
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The database as a whole, under Robolectric: the pattern for all DAO tests. */
@RunWith(RobolectricTestRunner::class)
class AppDatabaseTest {
    @get:Rule
    val phone = AppDatabaseRule()

    private val db get() = phone.db
    private val tables get() = phone.tables
    private val writer get() = phone.writer

    private val day = LocalDate.of(2026, 12, 18)
    private val moment = Instant.ofEpochMilli(1_797_582_600_120)

    /** Every column of every synced table is stored and read back, also in the JSON form. */
    @Test
    fun rowsAreReadBackAsWritten() = runTest {
        check(tables.households, HouseholdEntity("household-2", name = "Home"))
        check(
            tables.devices,
            DeviceEntity(
                "device",
                "Pixel",
                "ab12",
                pairedAt = moment,
                revokedAt = moment,
                role = DeviceRole.VIEWER,
                roleSetAt = moment,
            ),
        )
        check(
            tables.children,
            ChildEntity(
                id = "child",
                name = "Mia",
                birthDate = day,
                birthWeightG = 3400,
                birthLengthCm = 50.5,
                gender = Gender.GIRL,
                referenceSex = ReferenceSex.GIRL,
                photoAssetId = "asset",
                sizeSystem = SizeSystem.AGE,
                fourSeasons = true,
                pregnancyId = "pregnancy",
                babyIndex = 1,
                sortOrder = 2,
                archivedAt = moment,
                dueDate = day.plusWeeks(5),
                correctedAge = false,
            ),
        )
        check(
            tables.pregnancies,
            PregnancyEntity(
                id = "pregnancy",
                dueDate = day,
                dueDateBasis = DueDateBasis.LAST_PERIOD,
                babyCount = 2,
                status = PregnancyStatus.BORN,
                endDate = day,
                note = "note",
                sortOrder = 1,
            ),
        )
        check(
            tables.pregnancyEntries,
            PregnancyEntryEntity(
                id = "entry",
                pregnancyId = "pregnancy",
                date = day,
                kind = PregnancyEntryKind.CHECKUP,
                title = "title",
                provider = "provider",
                notes = "notes",
                motherWeightKg = 70.5,
                bloodPressureSystolic = 115,
                bloodPressureDiastolic = 75,
                fundalHeightCm = 24.5,
            ),
        )
        check(
            tables.pregnancyBabyValues,
            PregnancyBabyValuesEntity(
                id = "values",
                entryId = "entry",
                babyIndex = 2,
                heartRateBpm = 140,
                estimatedWeightG = 650,
                crownRumpMm = 60.5,
                biparietalMm = 61.5,
                headCircumferenceMm = 221.5,
                abdominalCircumferenceMm = 196.5,
                femurLengthMm = 43.5,
                position = "head down",
            ),
        )
        check(
            tables.inventoryCategories,
            InventoryCategoryEntity(
                id = "category",
                childId = "child",
                kind = InventoryKind.ESSENTIAL,
                builtInKey = "essential.bath",
                customName = "Bath",
                note = "note",
                sortOrder = 3,
                archivedAt = moment,
            ),
        )
        check(
            tables.inventoryItems,
            InventoryItemEntity(
                id = "item",
                childId = "child",
                categoryId = "category",
                builtInKey = "essential.towel",
                customName = "Towel",
                illustrationKey = "ill_towel",
                sortOrder = 4,
                archivedAt = moment,
            ),
        )
        check(
            tables.inventoryLines,
            InventoryLineEntity("line", "child", "item", "eu68", Season.AUTUMN, 4, 6, "note", true, neutralCount = 3),
        )
        check(
            tables.inventoryTransfers,
            InventoryTransferEntity("transfer", "child", "other", TransferMode.MOVE, day, scope = "{}", lineCount = 7),
        )
        check(
            tables.measurements,
            MeasurementEntity("measurement", "child", day, 68.5, 7.9, 43.5, note = "note", footCm = 11.5),
        )
        check(
            tables.clothingSizeRecords,
            ClothingSizeRecordEntity("size", "child", day, "eu68", ClothingSizeSource.ACCEPTED_PREDICTION),
        )
        check(tables.sizeOverrides, SizeOverrideEntity("override", "child", "eu74", validFrom = day, note = "note"))
        check(tables.shoeSizeRecords, ShoeSizeRecordEntity("shoes", "child", day, "shoe_eu22", note = "note"))
        check(
            tables.milestoneDefinitions,
            MilestoneDefinitionEntity("definition", MilestoneDomain.SOCIAL, "First joke", "notes", archivedAt = moment),
        )
        check(
            tables.milestoneRecords,
            MilestoneRecordEntity("record", "child", "custom:definition", day, 6, approxAgeMonthsTo = 8, "notes"),
        )
        check(
            tables.timelineEvents,
            TimelineEventEntity("event", "child", day, TimelineEventType.CHILD_PHOTO, "title", "text", "measurement"),
        )
        check(
            tables.mediaAssets,
            MediaAssetEntity(
                id = "asset",
                sha256 = "ab",
                mimeType = "video/mp4",
                originalFileName = "VID_1.mp4",
                byteSize = 5_000_000_000,
                takenAt = LocalDateTime.of(2026, 12, 18, 9, 30),
                width = 1920,
                height = 1080,
                durationMs = 12_345,
            ),
        )
        check(
            tables.mediaLinks,
            MediaLinkEntity("link", "asset", Tables.MEASUREMENT, "measurement", MediaRole.REPORT, "caption", 5),
        )
        // Nothing above was forgotten.
        assertEquals(tables.all.map { it.name }.toSet(), checked)
        assertEquals(19, checked.size)
    }

    private val checked = mutableSetOf<String>()

    private suspend fun <T : SyncedRow<T>> check(table: SyncedTable<T>, row: T) {
        val stored = writer.add(table, row)
        assertEquals(stored, table.dao.findById(row.id))
        assertEquals(row, stored.withSync(SyncMeta.Unsaved))
        assertEquals(stored, Json.decodeFromString(table.serializer, Json.encodeToString(table.serializer, stored)))
        checked += table.name
    }

    @Test
    fun theHouseholdIsMadeOnceWithTheFirstRow() = runTest {
        assertNull(db.householdDao().findCurrent())

        val first = writer.add(tables.children, ChildEntity("one", birthDate = day))
        val second = writer.add(tables.children, ChildEntity("two", birthDate = day))

        val household = checkNotNull(db.householdDao().findCurrent())
        assertEquals(household.id, household.sync.householdId)
        assertEquals(household.id, first.sync.householdId)
        assertEquals(household.id, second.sync.householdId)
        // It comes first in the change log, so another phone gets it before the children.
        val changes = db.changeLogDao().findAfter("phone", after = null, limit = 10)
        assertEquals(listOf(household.id, "one", "two"), changes.map { it.rowId })
        assertEquals(listOf(Tables.HOUSEHOLD, Tables.CHILD, Tables.CHILD), changes.map { it.tableName })
    }

    @Test
    fun theChangeLogIsReadFromAVersionVector() = runTest {
        val changes = listOf(
            ChangeLogEntity(tableName = "Child", rowId = "1", originDevice = "a", hlc = Hlc(1, 0, "a")),
            ChangeLogEntity(tableName = "Child", rowId = "2", originDevice = "b", hlc = Hlc(2, 0, "b")),
            ChangeLogEntity(tableName = "Child", rowId = "3", originDevice = "a", hlc = Hlc(3, 0, "a")),
            ChangeLogEntity(tableName = "Child", rowId = "4", originDevice = "a", hlc = Hlc(3, 1, "a")),
        )
        changes.forEach { db.changeLogDao().insert(it) }

        assertEquals(
            mapOf("a" to Hlc(3, 1, "a"), "b" to Hlc(2, 0, "b")),
            db.changeLogDao().versionVector().associate { it.originDevice to it.hlc },
        )
        assertEquals(
            listOf("3", "4"),
            db.changeLogDao().findAfter("a", after = Hlc(1, 0, "a"), limit = 10).map { it.rowId },
        )
        assertEquals(listOf("1", "3"), db.changeLogDao().findAfter("a", after = null, limit = 2).map { it.rowId })
    }

    @Test
    fun peersAndConflictsAreKept() = runTest {
        db.syncPeerDao().save(SyncPeerEntity("b"))
        val synced = SyncPeerEntity("b", "192.168.1.7:4711", moment, mapOf("a" to Hlc(1, 0, "a")))
        db.syncPeerDao().save(synced)
        assertEquals(listOf(synced), db.syncPeerDao().observeAll().first())
        assertEquals(synced, db.syncPeerDao().findById("b"))

        db.syncConflictDao().insert(
            SyncConflictEntity(
                tableName = Tables.INVENTORY_LINE,
                rowId = "line",
                field = "haveCount",
                keptValue = "4",
                otherValue = "5",
                otherDevice = "b",
                otherHlc = Hlc(2, 0, "b"),
            ),
        )
        val open = db.syncConflictDao().observeOpen().first().single()
        db.syncConflictDao().resolve(open.id, moment)
        assertEquals(emptyList<SyncConflictEntity>(), db.syncConflictDao().observeOpen().first())
        assertEquals(open.copy(resolvedAt = moment), db.syncConflictDao().findById(open.id))
    }

    /** A fixed ID, so that the same photo added twice is one asset. */
    @Test
    fun theSamePhotoIsOneAsset() = runTest {
        val photo = MediaAssetEntity(FixedIds.mediaAsset("ab"), "ab", "image/jpeg", byteSize = 1)
        writer.add(tables.mediaAssets, photo)
        writer.add(tables.mediaAssets, photo.copy(originalFileName = "copy.jpg"))

        assertNull(db.mediaAssetDao().findAll().single().originalFileName)
        assertNotNull(db.mediaAssetDao().observeById(photo.id).first())
    }

    @Test
    fun observerSeesAChange() = runTest {
        // Generous timeout: the first query also opens the database.
        db.childDao().observeChildren().test(timeout = 10.seconds) {
            assertEquals(emptyList<ChildEntity>(), awaitItem())

            val child = writer.add(tables.children, ChildEntity("child", birthDate = day))
            // Wait for the emission that follows the insert.
            var rows = awaitItem()
            while (rows.isEmpty()) rows = awaitItem()
            assertEquals(listOf(child), rows)

            cancelAndIgnoreRemainingEvents()
        }
    }
}
