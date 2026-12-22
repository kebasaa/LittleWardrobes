package io.github.kebasaa.littlewardrobes.data.backup.restore

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportManifest
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportPaths
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportScope
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportedFile
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportedSettings
import io.github.kebasaa.littlewardrobes.data.backup.export.Exporter
import io.github.kebasaa.littlewardrobes.data.backup.export.MemoryTarget
import io.github.kebasaa.littlewardrobes.data.db.ClothingSizeRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryCategoryEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryItemEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineEntity
import io.github.kebasaa.littlewardrobes.data.db.InventoryTransferEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDefinitionEntity
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDomain
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.db.ShoeSizeRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.SizeOverrideEntity
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventType
import io.github.kebasaa.littlewardrobes.data.db.TransferMode
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhone
import io.github.kebasaa.littlewardrobes.data.repo.BabyValues
import io.github.kebasaa.littlewardrobes.data.repo.NewMedia
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntryDetails
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.robolectric.RuntimeEnvironment

private val context: Context get() = RuntimeEnvironment.getApplication()

/** A file in memory. [onRead] is called before each block. */
internal class MemorySource(var content: ByteArray, var onRead: () -> Unit = {}) : ImportSource {
    override fun size(): Long = content.size.toLong()

    override fun openInput(): InputStream {
        val input = ByteArrayInputStream(content)
        return object : InputStream() {
            override fun read(): Int = input.read()

            override fun read(target: ByteArray, offset: Int, length: Int): Int {
                onRead()
                return input.read(target, offset, length)
            }
        }
    }
}

/** An export of this phone. */
internal suspend fun SyncPhone.export(
    scope: ExportScope = ExportScope.Household,
    settings: ExportedSettings = ExportedSettings(emptySet(), sizeReminderWeeks = 6, birthRemindersOff = emptySet()),
): ByteArray {
    val exporter = Exporter(
        context = context,
        database = db,
        media = mediaFiles,
        sizeSlots = { SizeSlots.load(context.assets) },
        shoeSizes = { ShoeSizes.load(context.assets) },
        settings = { settings },
        now = { Instant.parse("2026-12-18T09:30:00Z") },
    )
    val target = MemoryTarget()
    exporter.export(scope, target)
    return target.content
}

/** A phone that can import, with everything that an import can change on it. */
internal class ImportPhone(val phone: SyncPhone) {
    /** What was last applied, with whether it was a new phone. */
    var settings: Pair<ExportedSettings, Boolean>? = null

    /** Called before the settings are stored. */
    var onSettings: () -> Unit = {}
    var freeBytes = Long.MAX_VALUE

    val placing = File(context.noBackupFilesDir, "placing-${phone.id}")
    val importer = Importer(
        context = context,
        database = phone.db,
        tables = phone.tables,
        merge = phone.merge,
        clock = phone.clock,
        media = phone.mediaFiles,
        placing = placing,
        applySettings = { settings, isNewPhone ->
            onSettings()
            this.settings = settings to isNewPhone
        },
        freeBytes = { freeBytes },
    )

    suspend fun check(content: ByteArray): ImportSummary = importer.check(MemorySource(content)).summary

    suspend fun take(content: ByteArray, bringBackDeleted: Boolean = false): ImportReport {
        var report: ImportReport? = null
        importer.run(importer.check(MemorySource(content)), bringBackDeleted) { report = it }
        return checkNotNull(report)
    }

    /** Why the file is refused, null if it is not. */
    suspend fun problemWith(content: ByteArray): ImportProblem? = try {
        take(content)
        null
    } catch (e: ImportException) {
        e.problem
    }

    /** The contents of the photos and videos by name, and whatever else is in their folder. */
    fun files(): Map<String, String> =
        phone.mediaFolder.walk().filter { it.isFile }.associate { it.name to it.readText() }

    /** Everything on the phone, except the settings. */
    suspend fun records(): List<Any> = listOf(
        phone.rows(),
        phone.log(),
        phone.db.syncConflictDao().findAll(),
        phone.db.photoReminderDao().findAll(),
        files(),
    )

    /** What is left of an import that should have cleared up after itself. */
    fun leftovers(): List<File> =
        listOf(File(context.cacheDir, "import"), placing, File("${placing.path}_settings")).filter { it.exists() } +
            File(phone.mediaFolder, "incoming").listFiles().orEmpty()
}

/** Anna and Ben with a row in every table that has any for a child, and twins that are expected. */
internal suspend fun SyncPhone.fillHousehold(): String {
    addChild("anna", "Anna", photoAssetId = addPhoto("portrait of Anna").id)
    addChild("ben", "Ben")
    for (child in listOf("anna", "ben")) fill(child)
    writer.add(
        tables.inventoryTransfers,
        InventoryTransferEntity(
            id = "transfer",
            fromChildId = "anna",
            toChildId = "ben",
            mode = TransferMode.COPY,
            date = SyncPhone.day,
            scope = "{}",
            lineCount = 1,
        ),
    )
    return addTwins()
}

private suspend fun SyncPhone.fill(child: String) {
    writer.add(
        tables.inventoryCategories,
        InventoryCategoryEntity("category-$child", child, InventoryKind.CLOTHING, customName = "Hats"),
    )
    writer.add(
        tables.inventoryItems,
        InventoryItemEntity("item-$child", child, "category-$child", customName = "Hat", illustrationKey = "hat"),
    )
    writer.add(
        tables.inventoryLines,
        InventoryLineEntity("line-$child", child, "item-$child", "eu68", Season.SUMMER, haveCount = 4, wantCount = 6),
    )
    measure("measurement-$child", child)
    measure("removed-$child", child)
    writer.remove(tables.measurements, "removed-$child")
    writer.add(tables.clothingSizeRecords, ClothingSizeRecordEntity("size-$child", child, SyncPhone.day, "eu68"))
    writer.add(tables.sizeOverrides, SizeOverrideEntity("override-$child", child, "eu68", SyncPhone.day))
    writer.add(tables.shoeSizeRecords, ShoeSizeRecordEntity("shoes-$child", child, SyncPhone.day, "shoe_eu20"))
    writer.add(
        tables.milestoneDefinitions,
        MilestoneDefinitionEntity("definition-$child", MilestoneDomain.SOCIAL, name = "Waves"),
    )
    val key = MilestoneRecordEntity.customKey("definition-$child")
    writer.add(tables.milestoneRecords, MilestoneRecordEntity("milestone-$child", child, key, date = SyncPhone.day))
    writer.add(
        tables.timelineEvents,
        TimelineEventEntity("event-$child", child, SyncPhone.day, TimelineEventType.CHILD_PHOTO),
    )
    mediaStore.attach(addPhoto("photo of $child").id, Tables.TIMELINE_EVENT, "event-$child", caption = "Beach")
}

/** Returns the ID of the pregnancy. */
private suspend fun SyncPhone.addTwins(): String {
    val scan = addPhoto("scan")
    val id = pregnancies.create(PregnancyDetails(babyCount = 2, names = listOf("Mia", "Noa"))).id
    val entry = PregnancyEntryDetails(
        date = SyncPhone.day,
        kind = PregnancyEntryKind.ULTRASOUND,
        motherWeightKg = 65.5,
        babies = mapOf(1 to BabyValues(heartRateBpm = 141), 2 to BabyValues(heartRateBpm = 152)),
    )
    pregnancies.addEntry(id, entry, listOf(NewMedia(scan.id, MediaRole.PICTURE)))
    return id
}

// Making files that the app would not make

internal fun zip(files: Map<String, ByteArray>): ByteArray {
    val content = ByteArrayOutputStream()
    ZipOutputStream(content).use { zip ->
        for ((path, bytes) in files) {
            zip.putNextEntry(ZipEntry(path))
            zip.write(bytes)
            zip.closeEntry()
        }
    }
    return content.toByteArray()
}

internal fun sha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

internal fun Map<String, ByteArray>.manifest(): ExportManifest =
    ExportManifest.parse(getValue(ExportPaths.MANIFEST).decodeToString())

/** Packs these files with a manifest that fits them, as somebody would who wants to deceive the app. */
internal fun Map<String, ByteArray>.packed(change: (ExportManifest) -> ExportManifest = { it }): ByteArray {
    val others = this - ExportPaths.MANIFEST
    val listed = others.map { (path, bytes) -> ExportedFile(path, bytes.size.toLong(), sha256(bytes)) }
    val manifest = change(manifest().copy(files = listed))
    return zip(others + (ExportPaths.MANIFEST to manifest.toJson().encodeToByteArray()))
}

/** These files with another database: the same one after [change]. */
internal fun Map<String, ByteArray>.withDatabase(change: (path: String) -> Unit): Map<String, ByteArray> {
    val file = File.createTempFile("changed", ".sqlite", context.cacheDir)
    try {
        file.writeBytes(getValue(ExportPaths.DATABASE))
        change(file.path)
        return this + (ExportPaths.DATABASE to file.readBytes())
    } finally {
        file.delete()
    }
}

internal fun Map<String, ByteArray>.withSql(statement: String): Map<String, ByteArray> = withDatabase { path ->
    SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE).use { it.execSQL(statement) }
}
