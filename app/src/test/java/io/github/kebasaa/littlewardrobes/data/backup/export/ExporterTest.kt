package io.github.kebasaa.littlewardrobes.data.backup.export

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.ClothingSizeRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.DeviceEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryCategoryEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryItemEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryTransferEntity
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaLinkEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDefinitionEntity
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDomain
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.PhotoReminderEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.db.ShoeSizeRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.SizeOverrideEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncConflictEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncPeerEntity
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventType
import io.github.kebasaa.littlewardrobes.data.db.TransferMode
import io.github.kebasaa.littlewardrobes.data.media.MediaFiles
import io.github.kebasaa.littlewardrobes.data.media.MediaStore
import io.github.kebasaa.littlewardrobes.data.repo.BabyBirth
import io.github.kebasaa.littlewardrobes.data.repo.BabyValues
import io.github.kebasaa.littlewardrobes.data.repo.NewMedia
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntryDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import io.github.kebasaa.littlewardrobes.reference.CatalogueNames
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val ANNA = "id-of-anna"
private const val BEN = "id-of-ben"

/** With everything that a file format can stumble over. */
private const val NAME = "Anna \"Ännchen\", née\r\nMüller 日本"

/** In every text about someone who must not be in the export of Anna. */
private const val SECRET = "SecretOfBen"

private const val ANNAS_TEXT = "of Anna, \"quoted\""
private const val PEER_ADDRESS = "192.0.2.99"

/**
 * The export of a household with several children, twins, photos and removed rows (DATA-03 to DATA-05): the
 * backup has everything, the export of one child nothing of the others.
 */
@RunWith(RobolectricTestRunner::class)
class ExporterTest {
    @get:Rule
    val phone = AppDatabaseRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val day = LocalDate.of(2026, 9, 25)
    private val settings = ExportedSettings(setOf(ANNA), sizeReminderWeeks = 3, birthRemindersOff = setOf("old"))

    private lateinit var mediaStore: MediaStore
    private lateinit var pregnancies: PregnancyRepository

    @Before
    fun createRepositories() {
        val files = MediaFiles(folder.root, phone.wall)
        mediaStore = MediaStore(context, files, phone.db.mediaAssetDao(), phone.tables, phone.writer, phone.wall)
        pregnancies = PregnancyRepository(phone.db, phone.tables, phone.writer, mediaStore)
    }

    private fun exporter(settings: () -> ExportedSettings = { this.settings }): Exporter = Exporter(
        context = context,
        database = phone.db,
        media = MediaFiles(folder.root, phone.wall),
        sizeSlots = { SizeSlots.load(context.assets) },
        shoeSizes = { ShoeSizes.load(context.assets) },
        settings = { settings() },
        now = { Instant.parse("2026-12-18T09:30:00Z") },
    )

    // What is in the database

    private suspend fun addPhoto(content: String): MediaAssetEntity =
        mediaStore.importFrom("image/jpeg", "$content.jpg") { ByteArrayInputStream(content.toByteArray()) }

    /** A row of [childId] in every table that has any, with [text] wherever there is room for one. */
    private suspend fun fill(childId: String, text: String, photo: MediaAssetEntity) {
        val tables = phone.tables
        val writer = phone.writer
        writer.add(
            tables.inventoryCategories,
            InventoryCategoryEntity(
                id = "category-$childId",
                childId = childId,
                kind = InventoryKind.CLOTHING,
                builtInKey = "clothing.one_pieces",
                note = text,
            ),
        )
        writer.add(
            tables.inventoryItems,
            InventoryItemEntity(
                id = "item-$childId",
                childId = childId,
                categoryId = "category-$childId",
                customName = text,
                illustrationKey = "hat",
            ),
        )
        writer.add(
            tables.inventoryLines,
            InventoryLineEntity(
                id = "line-$childId",
                childId = childId,
                itemId = "item-$childId",
                sizeKey = "eu68",
                season = Season.SUMMER,
                haveCount = 4,
                wantCount = 6,
                note = text,
            ),
        )
        writer.add(
            tables.measurements,
            MeasurementEntity("measurement-$childId", childId, day, heightCm = 60.1, note = text, footCm = 11.4),
        )
        writer.add(
            tables.measurements,
            MeasurementEntity("removed-$childId", childId, day, weightKg = 5.0, note = text),
        )
        writer.remove(tables.measurements, "removed-$childId")
        writer.add(tables.clothingSizeRecords, ClothingSizeRecordEntity("size-$childId", childId, day, "eu68"))
        writer.add(
            tables.shoeSizeRecords,
            ShoeSizeRecordEntity("shoes-$childId", childId, day, "shoe_eu20", note = text),
        )
        writer.add(tables.sizeOverrides, SizeOverrideEntity("override-$childId", childId, "eu68", day, note = text))
        writer.add(
            tables.milestoneDefinitions,
            MilestoneDefinitionEntity("definition-$childId", MilestoneDomain.SOCIAL, name = text),
        )
        writer.add(
            tables.milestoneRecords,
            MilestoneRecordEntity(
                id = "milestone-$childId",
                childId = childId,
                definitionKey = MilestoneRecordEntity.customKey("definition-$childId"),
                date = day,
                notes = text,
            ),
        )
        writer.add(
            tables.timelineEvents,
            TimelineEventEntity("event-$childId", childId, day, TimelineEventType.CHILD_PHOTO, description = text),
        )
        writer.add(
            tables.mediaLinks,
            MediaLinkEntity("link-$childId", photo.id, Tables.TIMELINE_EVENT, "event-$childId", caption = text),
        )
        phone.db.photoReminderDao().save(PhotoReminderEntity(childId, intervalDays = 30, nextDue = day))
    }

    /** Anna and Ben, what the phone keeps for the sync, and a photo of Ben that was added to Anna by mistake. */
    private fun fillHousehold() {
        runBlocking {
            val writer = phone.writer
            val tables = phone.tables
            val profile = addPhoto("profile of Anna")
            val ofBen = addPhoto("photo $SECRET")
            writer.add(tables.children, ChildEntity(ANNA, NAME, birthDate = day, photoAssetId = profile.id))
            writer.add(tables.children, ChildEntity(BEN, SECRET, birthDate = day))
            fill(ANNA, ANNAS_TEXT, addPhoto("photo of Anna"))
            fill(BEN, SECRET, ofBen)

            writer.add(tables.timelineEvents, TimelineEventEntity("mistake", ANNA, day, TimelineEventType.CHILD_PHOTO))
            writer.add(tables.mediaLinks, MediaLinkEntity("mistake", ofBen.id, Tables.TIMELINE_EVENT, "mistake"))
            writer.remove(tables.timelineEvents, "mistake")
            writer.add(
                tables.inventoryTransfers,
                InventoryTransferEntity("transfer", ANNA, BEN, TransferMode.COPY, day, scope = "{}", lineCount = 1),
            )

            writer.add(tables.devices, DeviceEntity("other", "Phone $SECRET", "fingerprint", Instant.EPOCH))
            phone.db.syncPeerDao().save(SyncPeerEntity("other", lastSeenAddress = PEER_ADDRESS))
            phone.db.syncConflictDao().insert(
                SyncConflictEntity(
                    tableName = Tables.CHILD,
                    rowId = BEN,
                    field = "name",
                    keptValue = "\"$SECRET\"",
                    otherValue = "\"$SECRET 2\"",
                    otherDevice = "other",
                    otherHlc = Hlc(1_000, 0, "other"),
                ),
            )
        }
    }

    /** Twins with a check-up. The second one is the secret. Returns the ID of the pregnancy. */
    private fun addTwins(): String = runBlocking {
        val scan = addPhoto("scan")
        val id = pregnancies.create(PregnancyDetails(babyCount = 2, names = listOf("First", SECRET))).id
        val entry = PregnancyEntryDetails(
            date = day,
            kind = PregnancyEntryKind.ULTRASOUND,
            motherWeightKg = 65.5,
            babies = mapOf(
                1 to BabyValues(heartRateBpm = 141),
                2 to BabyValues(heartRateBpm = 152, position = SECRET),
            ),
        )
        pregnancies.addEntry(id, entry, listOf(NewMedia(scan.id, MediaRole.PICTURE)))
        id
    }

    /** Both twins are born. Returns the ID of the first one. */
    private fun birthOfBoth(pregnancyId: String): String = runBlocking {
        val births = mapOf(1 to BabyBirth(day, "First"), 2 to BabyBirth(day, SECRET))
        pregnancies.recordBirth(pregnancyId, births).first().id
    }

    // What is in the file

    private class Export(val report: ExportReport, content: ByteArray) {
        val files: Map<String, ByteArray> = unzip(content)
        val manifest: ExportManifest = ExportManifest.parse(text(ExportPaths.MANIFEST))

        fun text(path: String): String = files.getValue(path).decodeToString()

        fun json(table: String): List<JsonObject> =
            Json.parseToJsonElement(text(ExportPaths.json(table))).jsonArray.map { it.jsonObject }

        fun ids(table: String): Set<String> = json(table).map { it.getValue("id").jsonPrimitive.content }.toSet()

        /** The line of the CSV file in which [value] is a field, by column. */
        fun csvRow(table: String, value: String): Map<String?, String?> {
            val lines = parseCsv(text(ExportPaths.csv(table)))
            return lines.first().zip(lines.drop(1).single { value in it }).toMap()
        }

        fun rowsOf(table: String): Int? = manifest.tables.firstOrNull { it.name == table }?.rows

        fun photos(): Set<String?> = manifest.media.map { it.originalFileName }.toSet()

        /** The files in which [text] is anywhere, also in what SQLite does not show. */
        fun filesWith(text: String): Set<String> =
            files.filter { (path, bytes) -> text in path || bytes.contains(text.encodeToByteArray()) }.keys
    }

    private fun exported(scope: ExportScope): Export {
        val target = MemoryTarget()
        val report = runBlocking { exporter().export(scope, target) }
        return Export(report, target.content)
    }

    private fun exportedChild(id: String, withPregnancy: Boolean = false): Export =
        exported(ExportScope(ExportScope.Kind.CHILD, id, withPregnancy))

    private fun exportedPregnancy(id: String): Export = exported(ExportScope(ExportScope.Kind.PREGNANCY, id))

    /** Opens the copy of the database as the app opens its own. Room checks its structure then. */
    private fun withDatabase(export: Export, block: suspend (AppDatabase) -> Unit) {
        val file = context.getDatabasePath("exported.db")
        file.parentFile?.mkdirs()
        file.writeBytes(export.files.getValue(ExportPaths.DATABASE))
        val database = AppDatabase.create(context, file.name)
        try {
            runBlocking { block(database) }
        } finally {
            database.close()
            context.deleteDatabase(file.name)
        }
    }

    private fun SupportSQLiteDatabase.rows(table: String): List<List<String?>> {
        val lines = mutableListOf<List<String?>>()
        query("SELECT * FROM `$table` ORDER BY rowid").use { rows ->
            while (rows.moveToNext()) lines += List(rows.columnCount) { rows.getString(it) }
        }
        return lines
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun allTables(): Set<String> =
        ExportTables.conditions(ExportScope(ExportScope.Kind.CHILD, "any")).keys + ExportTables.householdOnly.keys

    // The household

    @Test
    fun theManifestListsEveryFileWithItsChecksum() {
        fillHousehold()
        val export = exported(ExportScope.Household)
        val manifest = export.manifest

        assertEquals(ExportManifest.FORMAT, manifest.format)
        assertEquals(ExportManifest.FORMAT_VERSION, manifest.formatVersion)
        assertEquals("2026-12-18T09:30:00Z", manifest.exportedAt)
        assertEquals(ExportScope.Household, manifest.scope)
        assertEquals(phone.db.openHelper.writableDatabase.version, manifest.schemaVersion)
        // Last, so a file that was cut off has none.
        assertEquals(manifest.files.map { it.path } + ExportPaths.MANIFEST, export.files.keys.toList())
        for (file in manifest.files) {
            val bytes = export.files.getValue(file.path)
            assertEquals(file.path, bytes.size.toLong(), file.bytes)
            assertEquals(file.path, sha256(bytes), file.sha256)
        }
    }

    @Test
    fun theBackupHasEveryTableInEveryFormat() {
        fillHousehold()
        addTwins()
        val export = exported(ExportScope.Household)

        assertEquals(allTables(), export.manifest.tables.map { it.name }.toSet())
        assertEquals(listOf(Tables.SYNC_PEER), export.manifest.leftOutTables.map { it.name })
        for (table in export.manifest.tables) {
            val name = table.name
            assertTrue("$name is empty, so this test says nothing about it", table.rows > 0)
            val json = export.json(name)
            assertEquals(name, table.rows, json.size)
            val csv = parseCsv(export.text(ExportPaths.csv(name)))
            assertEquals(name, table.rows + 1, csv.size)
            assertEquals(name, setOf(csv.first().size), csv.map { it.size }.toSet())
            assertEquals(name, json.first().keys.toList(), csv.first().take(json.first().size))
            assertTrue(name, "## $name\n" in export.text(ExportPaths.SCHEMA))
        }
        assertEquals(settings, ExportedSettings.parse(export.text(ExportPaths.SETTINGS)))
        val readme = export.text(ExportPaths.README)
        assertTrue("2026-12-18T09:30:00Z" in readme)
        assertFalse("Something is not filled in: $readme", "{" in readme)
    }

    /** With IDs, clocks and removed rows, so that an import restores the same household. */
    @Test
    fun theDatabaseHasEveryRowAsItWas() {
        fillHousehold()
        addTwins()
        val original = phone.db.openHelper.writableDatabase

        withDatabase(exported(ExportScope.Household)) { copy ->
            val database = copy.openHelper.writableDatabase
            assertEquals(original.version, database.version)
            for (table in allTables()) assertEquals(table, original.rows(table), database.rows(table))
            assertEquals(emptyList<List<String?>>(), database.rows(Tables.SYNC_PEER))
            // And the app can use it.
            assertEquals(NAME, copy.childDao().findById(ANNA)?.name)
            assertEquals(phone.db.childDao().findById(ANNA), copy.childDao().findById(ANNA))
            database.query("PRAGMA integrity_check").use { result ->
                result.moveToFirst()
                assertEquals("ok", result.getString(0))
            }
        }
    }

    @Test
    fun theAddressesOfOtherPhonesAreInNoExport() {
        fillHousehold()
        assertEquals(emptySet<String>(), exported(ExportScope.Household).filesWith(PEER_ADDRESS))
    }

    @Test
    fun jsonAndCsvKeepEveryValue() {
        fillHousehold()
        val export = exported(ExportScope.Household)

        val anna = export.json(Tables.CHILD).single { it["id"] == JsonPrimitive(ANNA) }
        assertEquals(JsonPrimitive(NAME), anna["name"])
        assertEquals(JsonNull, anna["pregnancyId"])
        assertEquals(JsonPrimitive("2026-09-25"), anna["birthDate"])
        val measurements = export.json(Tables.MEASUREMENT).associateBy { it.getValue("id").jsonPrimitive.content }
        assertEquals(JsonPrimitive(60.1), measurements.getValue("measurement-$ANNA")["heightCm"])
        assertEquals(JsonNull, measurements.getValue("measurement-$ANNA")["deletedAt"])
        assertNotEquals(JsonNull, measurements.getValue("removed-$ANNA")["deletedAt"])

        val row = export.csvRow(Tables.CHILD, ANNA)
        assertEquals(NAME, row["name"])
        assertNull(row["pregnancyId"])
        assertEquals("60.1", export.csvRow(Tables.MEASUREMENT, "measurement-$ANNA")["heightCm"])
        // The foot length, for the shoe size (INV-14), is a column of its own.
        assertEquals("11.4", export.csvRow(Tables.MEASUREMENT, "measurement-$ANNA")["footCm"])
        assertNull(export.csvRow(Tables.MEASUREMENT, "measurement-$ANNA")["weightKg"])
    }

    /** So that the table can be read without the app. */
    @Test
    fun theInventoryInCsvHasReadableNames() {
        fillHousehold()
        val row = exported(ExportScope.Household).csvRow(Tables.INVENTORY_LINE, "line-$ANNA")
        val names = CatalogueNames(context)

        assertEquals(ANNAS_TEXT, row["itemName"])
        assertEquals(names.category("clothing.one_pieces"), row["categoryName"])
        assertEquals("68", row["euSize"])
        assertEquals(names.ageLabel("eu68"), row["ageLabel"])
        assertEquals("4", row["haveCount"])
    }

    @Test
    fun theShoesInCsvHaveTheirSize() {
        fillHousehold()
        runBlocking {
            phone.writer.add(
                phone.tables.inventoryLines,
                InventoryLineEntity(
                    id = "boots",
                    childId = ANNA,
                    itemId = "item-$ANNA",
                    sizeKey = "shoe_eu24",
                    season = Season.WINTER,
                    haveCount = 1,
                    wantCount = 1,
                ),
            )
        }
        val row = exported(ExportScope.Household).csvRow(Tables.INVENTORY_LINE, "boots")
        assertEquals("24", row["euSize"])
        assertNull(row["ageLabel"])
    }

    @Test
    fun thePhotosAreTheOriginalsWithTheirRecords() {
        fillHousehold()
        val export = exported(ExportScope.Household)
        val media = export.manifest.media.associateBy { it.originalFileName }

        assertEquals(setOf("photo of Anna.jpg", "profile of Anna.jpg", "photo $SECRET.jpg"), export.photos())
        val photo = media.getValue("photo of Anna.jpg")
        assertArrayEquals("photo of Anna".toByteArray(), export.files.getValue(checkNotNull(photo.path)))
        assertEquals(listOf(MediaUse(Tables.TIMELINE_EVENT, "event-$ANNA", "PICTURE", ANNAS_TEXT)), photo.records)
        assertEquals(
            listOf(MediaUse(Tables.CHILD, ANNA, MediaUse.PROFILE_PICTURE)),
            media.getValue("profile of Anna.jpg").records,
        )
        assertEquals(ExportReport("export.zip", missingMedia = 0, damagedMedia = 0), export.report)
    }

    /** Not synced yet, or damaged on the phone: the export goes on, and says so. */
    @Test
    fun missingAndDamagedPhotosAreNamed() {
        fillHousehold()
        val (missing, damaged) = runBlocking {
            val missing = addPhoto("missing")
            val damaged = addPhoto("damaged")
            checkNotNull(mediaStore.fileOf(missing)).delete()
            checkNotNull(mediaStore.fileOf(damaged)).writeText("something else")
            missing to damaged
        }

        val export = exported(ExportScope.Household)

        assertEquals(ExportReport("export.zip", missingMedia = 1, damagedMedia = 1), export.report)
        val entry = export.manifest.missingMedia.single()
        assertEquals(missing.id, entry.assetId)
        assertNull(entry.path)
        assertEquals(listOf(damaged.id), export.manifest.media.filter { it.isDamaged }.map { it.assetId })
        // Their rows are in the tables all the same.
        assertTrue(export.ids(Tables.MEDIA_ASSET).containsAll(listOf(missing.id, damaged.id)))
    }

    @Test
    fun anEmptyHouseholdCanBeExported() {
        val export = exported(ExportScope.Household)
        assertEquals(setOf(0), export.manifest.tables.map { it.rows }.toSet())
        assertEquals(emptyList<JsonObject>(), export.json(Tables.CHILD))
    }

    // One child

    /** The bytes of all files are searched, so also what SQLite would not show any more. */
    @Test
    fun theExportOfOneChildHasNothingOfTheOthers() {
        fillHousehold()
        addTwins()
        // The same photo again is the same asset.
        val ofBen = runBlocking { addPhoto("photo $SECRET") }
        val export = exportedChild(ANNA, withPregnancy = true)

        assertEquals(emptySet<String>(), export.filesWith(SECRET))
        assertEquals(emptySet<String>(), export.filesWith(ofBen.sha256))
        // Only whom the clothes were copied to.
        assertEquals(
            setOf(
                ExportPaths.DATABASE,
                ExportPaths.json(Tables.INVENTORY_TRANSFER),
                ExportPaths.csv(Tables.INVENTORY_TRANSFER),
            ),
            export.filesWith(BEN),
        )
        assertFalse(ExportPaths.SETTINGS in export.files)
        val leftOut = export.manifest.leftOutTables.map { it.name }.toSet()
        assertEquals(ExportTables.householdOnly.keys + ExportTables.never.keys, leftOut)
        withDatabase(export) { copy ->
            for (table in leftOut) {
                assertEquals(table, emptyList<List<String?>>(), copy.openHelper.writableDatabase.rows(table))
            }
        }
    }

    @Test
    fun theExportOfOneChildHasAllOfThatChild() {
        fillHousehold()
        val export = exportedChild(ANNA)

        assertEquals(setOf(ANNA), export.ids(Tables.CHILD))
        assertEquals(setOf("measurement-$ANNA", "removed-$ANNA"), export.ids(Tables.MEASUREMENT))
        assertEquals(setOf("event-$ANNA", "mistake"), export.ids(Tables.TIMELINE_EVENT))
        assertEquals(setOf("category-$ANNA"), export.ids(Tables.INVENTORY_CATEGORY))
        assertEquals(setOf("item-$ANNA"), export.ids(Tables.INVENTORY_ITEM))
        assertEquals(setOf("line-$ANNA"), export.ids(Tables.INVENTORY_LINE))
        assertEquals(setOf("size-$ANNA"), export.ids(Tables.CLOTHING_SIZE_RECORD))
        assertEquals(setOf("shoes-$ANNA"), export.ids(Tables.SHOE_SIZE_RECORD))
        assertEquals(setOf("override-$ANNA"), export.ids(Tables.SIZE_OVERRIDE))
        assertEquals(setOf("milestone-$ANNA"), export.ids(Tables.MILESTONE_RECORD))
        assertEquals(setOf("definition-$ANNA"), export.ids(Tables.MILESTONE_DEFINITION))
        assertEquals(setOf("transfer"), export.ids(Tables.INVENTORY_TRANSFER))
        assertEquals(1, export.rowsOf(Tables.HOUSEHOLD))
        assertEquals(0, export.rowsOf(Tables.PREGNANCY))
        assertEquals(setOf("photo of Anna.jpg", "profile of Anna.jpg"), export.photos())
        assertEquals(0, export.report.missingMedia)
    }

    /** The pregnancy has the mother's data, so it is only taken along if the user says so. */
    @Test
    fun theExportOfAChildLeavesOutItsPregnancy() {
        val first = birthOfBoth(addTwins())
        val export = exportedChild(first)

        assertEquals(setOf(first), export.ids(Tables.CHILD))
        for (table in listOf(Tables.PREGNANCY, Tables.PREGNANCY_ENTRY, Tables.PREGNANCY_BABY_VALUES)) {
            assertEquals(table, 0, export.rowsOf(table))
        }
        assertEquals(emptySet<String?>(), export.photos())
        assertEquals(emptySet<String>(), export.filesWith(SECRET))
    }

    @Test
    fun withThePregnancyTheValuesOfTheTwinStayOut() {
        val id = addTwins()
        val first = birthOfBoth(id)
        val export = exportedChild(first, withPregnancy = true)

        assertEquals(setOf(first), export.ids(Tables.CHILD))
        assertEquals(setOf(id), export.ids(Tables.PREGNANCY))
        assertEquals(JsonPrimitive(65.5), export.json(Tables.PREGNANCY_ENTRY).single()["motherWeightKg"])
        assertEquals(JsonPrimitive(141), export.json(Tables.PREGNANCY_BABY_VALUES).single()["heartRateBpm"])
        assertEquals(setOf("scan.jpg"), export.photos())
        assertEquals(emptySet<String>(), export.filesWith(SECRET))
    }

    // A pregnancy

    @Test
    fun anOngoingPregnancyIsExportedWithAllItsBabies() {
        fillHousehold()
        val id = addTwins()
        val export = exportedPregnancy(id)

        assertEquals(setOf(id), export.ids(Tables.PREGNANCY))
        assertEquals(2, export.rowsOf(Tables.CHILD))
        assertEquals(1, export.rowsOf(Tables.PREGNANCY_ENTRY))
        assertEquals(2, export.rowsOf(Tables.PREGNANCY_BABY_VALUES))
        assertEquals(setOf("scan.jpg"), export.photos())
        assertEquals(emptySet<String>(), export.filesWith(ANNA) + export.filesWith(BEN))
    }

    /** A baby that was born is a child of its own. */
    @Test
    fun theExportOfAPregnancyLeavesOutTheBabyThatWasBorn() {
        val id = addTwins()
        runBlocking { pregnancies.recordBirth(id, mapOf(2 to BabyBirth(day, SECRET))) }
        val export = exportedPregnancy(id)

        assertEquals(1, export.rowsOf(Tables.CHILD))
        assertEquals(1, export.rowsOf(Tables.PREGNANCY_BABY_VALUES))
        assertEquals(emptySet<String>(), export.filesWith(SECRET))
    }

    // When it goes wrong

    /** Why the export failed, null if it did not. */
    private fun problemWith(target: MemoryTarget, source: Exporter = exporter()): ExportProblem? = try {
        runBlocking { source.export(ExportScope.Household, target) }
        null
    } catch (e: ExportException) {
        e.problem
    }

    private fun temporaryFiles(): List<File> =
        File(context.cacheDir, "export").walk().filter { it.isFile }.toList()

    @Test
    fun aFullDestinationIsNoSuccess() {
        fillHousehold()
        val target = MemoryTarget(room = 5_000)

        assertEquals(ExportProblem.WRITING, problemWith(target))
        assertFalse(target.looksComplete())
        assertEquals(emptyList<File>(), temporaryFiles())
    }

    /** Some apps behind the file picker only say so when it is too late, or not at all. */
    @Test
    fun aFileThatIsNotWholeIsNoSuccess() {
        fillHousehold()
        assertEquals(ExportProblem.CHECKING, problemWith(MemoryTarget(keeps = 5_000)))
    }

    @Test
    fun whatCannotBeReadIsNoSuccess() {
        fillHousehold()
        val target = MemoryTarget()

        assertEquals(ExportProblem.READING, problemWith(target, exporter { throw IOException("Broken") }))
        assertFalse(target.looksComplete())
    }

    @Test
    fun theTemporaryFilesAreGoneAfterwards() {
        fillHousehold()
        exported(ExportScope.Household)
        assertEquals(emptyList<File>(), temporaryFiles())
    }
}
