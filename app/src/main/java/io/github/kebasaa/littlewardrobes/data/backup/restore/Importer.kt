package io.github.kebasaa.littlewardrobes.data.backup.restore

import android.content.Context
import android.database.sqlite.SQLiteFullException
import androidx.room.withTransaction
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportedFile
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportedSettings
import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.SyncConflictEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.media.MediaFiles
import io.github.kebasaa.littlewardrobes.data.merge.MergeReport
import io.github.kebasaa.littlewardrobes.data.merge.MergeRepository
import io.github.kebasaa.littlewardrobes.data.merge.RowKey
import io.github.kebasaa.littlewardrobes.data.merge.text
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import io.github.kebasaa.littlewardrobes.domain.hlc.HlcClock
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.domain.merge.MergeRules
import io.github.kebasaa.littlewardrobes.domain.merge.RowVersion
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.format.DateTimeParseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** @property fraction null while it is not known. */
data class ImportProgress(val step: Step, val fraction: Float? = null) {
    enum class Step {
        CHECKING,
        COPYING,

        /** Only now is anything changed. It cannot be cancelled. */
        SAVING,
    }
}

/** A file that was checked and read, and waits for the user's answer. Its rows are in memory. */
class PreparedImport internal constructor(
    internal val reader: ArchiveReader,
    internal val archive: CheckedArchive,
    internal val content: ImportContent,
    internal val profiles: List<ImportedProfile>,
    val summary: ImportSummary,
)

/**
 * Brings the content of an export into this phone (work_plan.md B9 "Import"), whether there is anything here
 * already or not. [check] changes nothing; [run] changes everything or nothing.
 *
 * What both sides know is merged by [MergeRepository], where the later change counts. What is only on one phone and
 * not merged follows one rule: for children, pregnancies and records that are **new here**, the choices
 * in the file count, and for all others the ones of this phone. This phone stays the device that it is, and knows no
 * more paired phones than before.
 *
 * One at a time, see [ImportRunner].
 *
 * @param placing remembers which files are being put among the photos, in case the app is ended before the
 *   database knows them. A file beside it remembers the choices for [applySettings] in the same way.
 * @param applySettings the choices outside the database, already without those of children that were here. The
 *   number of weeks in them is for all children, and is only to be set if `isNewPhone`.
 * @param freeBytes on this phone.
 */
class Importer(
    private val context: Context,
    private val database: AppDatabase,
    private val tables: SyncedTables,
    private val merge: MergeRepository,
    private val clock: HlcClock,
    private val media: MediaFiles,
    private val placing: File,
    private val applySettings: suspend (ExportedSettings, isNewPhone: Boolean) -> Unit,
    private val freeBytes: () -> Long,
) {
    private val tableByName = tables.all.associateBy { it.name }
    private val assets = database.mediaAssetDao()
    private val changeLog = database.changeLogDao()
    private val conflicts = database.syncConflictDao()
    private val photoReminders = database.photoReminderDao()

    /** The settings of an import whose records are stored, until [applySettings] has taken them over. */
    private val pendingSettings = File("${placing.path}_settings")

    /** For the copy of the database. Empty except while [check] runs. */
    private val folder = File(context.cacheDir, "import")

    /** Reads the whole file. Throws [ImportException], or `CancellationException`. */
    suspend fun check(source: ImportSource, onProgress: (ImportProgress) -> Unit = {}): PreparedImport =
        withContext(Dispatchers.IO) {
            folder.deleteRecursively()
            try {
                if (!folder.mkdirs()) throw ImportException(ImportProblem.NO_SPACE)
                val file = File(folder, "data.sqlite")
                val reader = ArchiveReader(source, freeBytes)
                val archive = reader.check(file, database.openHelper.readableDatabase.version) {
                    onProgress(ImportProgress(ImportProgress.Step.CHECKING, it))
                }
                onProgress(ImportProgress(ImportProgress.Step.CHECKING))
                val content = readDatabase(context, file, archive.manifest)
                val profiles = profilesIn(content, tables)
                PreparedImport(reader, archive, content, profiles, summaryOf(archive, content, profiles))
            } finally {
                folder.deleteRecursively()
            }
        }

    private suspend fun summaryOf(
        archive: CheckedArchive,
        content: ImportContent,
        profiles: List<ImportedProfile>,
    ): ImportSummary {
        val report = merge.preview(content.rows)
        val counts = countsOf(archive, content, report)
        return ImportSummary(
            scope = archive.manifest.scope.kind,
            exportedAt = try {
                Instant.parse(archive.manifest.exportedAt)
            } catch (_: DateTimeParseException) {
                null
            },
            profiles = profiles,
            isNewPhone = isNewPhone(),
            counts = counts,
            countsWithDeleted = if (report.deletedHere.isEmpty()) {
                counts
            } else {
                countsOf(archive, content, merge.preview(content.rows, bringBackDeleted = true))
            },
            deletedHere = profiles.deletedHere(report),
        )
    }

    private suspend fun countsOf(archive: CheckedArchive, content: ImportContent, report: MergeReport): ImportCounts {
        val plan = planMedia(archive, content, report)
        val newRows = report.added.toSet()
        return ImportCounts(
            added = report.added.countRecords(),
            changed = report.changed.countRecords(),
            photos = plan.toCopy.size,
            conflicts = countOpen(report, conflictsToTake(content, newRows) { it in newRows || isStored(it) }),
            missingMedia = plan.missing,
            damagedMedia = plan.damaged,
        )
    }

    private fun List<ImportedProfile>.deletedHere(report: MergeReport): List<ImportedProfile> {
        val keys = report.deletedHere.mapNotNull { it.asProfile() }.toSet()
        return filter { it.key in keys }
    }

    /**
     * Imports what [check] has read. Until the last step it can be cancelled, and then nothing was changed, as after
     * an [ImportException]. If another exception is thrown, nothing was changed either.
     *
     * @param bringBackDeleted whether the children and pregnancies of [ImportSummary.deletedHere] come back.
     * @param onDone gets the result. It is called exactly if the import has succeeded, also if the caller was cancelled
     *   in the last moment, when a returned value would be lost.
     */
    suspend fun run(
        prepared: PreparedImport,
        bringBackDeleted: Boolean,
        onProgress: (ImportProgress) -> Unit = {},
        onDone: (ImportReport) -> Unit,
    ) = withContext(Dispatchers.IO) {
        clearUp()
        val copies = mutableListOf<MediaCopy>()
        try {
            onProgress(ImportProgress(ImportProgress.Step.COPYING))
            val preview = merge.preview(prepared.content.rows, bringBackDeleted)
            val toCopy = planMedia(prepared.archive, prepared.content, preview).toCopy
            if (freeBytes() - RESERVE_BYTES < toCopy.sumOf { it.bytes }) throw ImportException(ImportProblem.NO_SPACE)
            prepared.reader.copy(
                files = toCopy,
                newFile = { entry -> newTemporary().also { copies += MediaCopy(it, entry.sha256) } },
                onProgress = { onProgress(ImportProgress(ImportProgress.Step.COPYING, it)) },
            )
            currentCoroutineContext().ensureActive()
            onProgress(ImportProgress(ImportProgress.Step.SAVING))
            withContext(NonCancellable) { onDone(save(prepared, bringBackDeleted, copies)) }
        } catch (e: SQLiteFullException) {
            throw ImportException(ImportProblem.NO_SPACE, e)
        } finally {
            // Those that have been moved to their places are not there any more.
            copies.forEach { it.file.delete() }
        }
    }

    /** A verified copy of a photo or video, not yet among the others. */
    private class MediaCopy(val file: File, val sha256: String)

    private fun newTemporary(): File = try {
        media.newTemporary()
    } catch (e: IOException) {
        throw ImportException(ImportProblem.NO_SPACE, e)
    }

    private class Saved(val report: ImportReport, val settings: ExportedSettings?, val isNewPhone: Boolean)

    private suspend fun save(
        prepared: PreparedImport,
        bringBackDeleted: Boolean,
        copies: List<MediaCopy>,
    ): ImportReport {
        val saved = try {
            placing.writeText(copies.filter { media.find(it.sha256) == null }.joinToString("\n") { it.sha256 })
            database.withTransaction { store(prepared, bringBackDeleted, copies).also { remember(it) } }
        } catch (e: Exception) {
            pendingSettings.delete()
            try {
                clearUp()
            } catch (_: Exception) {
                // The note is still there for the next time.
            }
            throw e
        }
        placing.delete()

        val settings = saved.settings ?: return saved.report
        return try {
            applySettings(settings, saved.isNewPhone)
            pendingSettings.delete()
            saved.report.copy(sizeReminders = settings.sizeReminderChildIds.isNotEmpty())
        } catch (_: Exception) {
            // The records are here all the same.
            pendingSettings.delete()
            saved.report.copy(isReminderLost = true)
        }
    }

    /** Before the records are stored for good, so that the settings are not lost if the app is ended just then. */
    private fun remember(saved: Saved) {
        val settings = saved.settings ?: return
        try {
            pendingSettings.writeText("${saved.isNewPhone}\n${settings.toJson()}")
        } catch (_: IOException) {
            // Then they are only taken over if the app is not ended.
            pendingSettings.delete()
        }
    }

    /** Takes over the settings of an import after which the app was ended, if its records were stored. */
    private suspend fun applyRemembered() {
        if (!pendingSettings.exists()) return
        try {
            val (wasNewPhone, text) = pendingSettings.readText().split('\n', limit = 2)
            val all = ExportedSettings.parse(text)
            val settings = all.copy(
                sizeReminderChildIds = all.sizeReminderChildIds
                    .filter { isStored(RowKey(Tables.CHILD, it)) }.toSet(),
                birthRemindersOff = all.birthRemindersOff
                    .filter { isStored(RowKey(Tables.PREGNANCY, it)) }.toSet(),
            )
            applySettings(settings, wasNewPhone.toBoolean() && !isNewPhone())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Not readable: the parents choose their reminders again.
        }
        pendingSettings.delete()
    }

    /** Called inside a transaction: if anything fails, the database is as before. */
    private suspend fun store(prepared: PreparedImport, bringBackDeleted: Boolean, copies: List<MediaCopy>): Saved {
        val content = prepared.content
        val settings = prepared.archive.settings
        val isNewPhone = isNewPhone()

        // What the file says about the rows that are not here yet counts.
        val keys = content.conflicts.map { it.rowKey } +
            content.photoReminders.map { RowKey(Tables.CHILD, it.childId) } +
            settings?.sizeReminderChildIds.orEmpty().map { RowKey(Tables.CHILD, it) } +
            settings?.birthRemindersOff.orEmpty().map { RowKey(Tables.PREGNANCY, it) }
        val missingBefore = keys.distinct().filterNot { isStored(it) }
        val report = merge.importRows(content.rows, bringBackDeleted)
        val newRows = missingBefore.filter { isStored(it) }.toSet()

        val newConflicts = conflictsToTake(content, newRows) { isStored(it) }
        newConflicts.forEach { conflicts.insert(it.copy(id = 0)) }
        val reminders = content.photoReminders.filter {
            RowKey(Tables.CHILD, it.childId) in newRows && photoReminders.findByChild(it.childId) == null
        }
        reminders.forEach { photoReminders.save(it) }
        if (isNewPhone) takeErased(content)

        // Last, since a file cannot be rolled back.
        var photos = 0
        for (copy in copies) {
            val asset = assets.findById(FixedIds.mediaAsset(copy.sha256)) ?: continue
            if (asset.sync.deletedAt != null) continue
            media.store(copy.file, copy.sha256, asset.mimeType)
            photos++
        }
        val left = planMedia(prepared.archive, content, report)
        val deletedHere = prepared.profiles.deletedHere(report)
        // While they were deleted here, the sync refused what the other phones had for them. Reading their logs from
        // the start again brings it now (work_plan.md B8 "Protocol"); reading something twice does no harm.
        if (bringBackDeleted && deletedHere.isNotEmpty()) database.syncPeerDao().readAllAgain()
        return Saved(
            report = ImportReport(
                counts = ImportCounts(
                    added = report.added.countRecords(),
                    changed = report.changed.countRecords(),
                    photos = photos,
                    conflicts = countOpen(report, newConflicts),
                    missingMedia = left.missing,
                    damagedMedia = left.damaged,
                ),
                broughtBack = if (bringBackDeleted) deletedHere else emptyList(),
                leftOut = if (bringBackDeleted) emptyList() else deletedHere,
                photoReminders = reminders.any { it.enabled },
            ),
            settings = settings?.let { all ->
                all.copy(
                    sizeReminderChildIds = all.sizeReminderChildIds
                        .filter { RowKey(Tables.CHILD, it) in newRows }.toSet(),
                    birthRemindersOff = all.birthRemindersOff
                        .filter { RowKey(Tables.PREGNANCY, it) in newRows }.toSet(),
                )
            },
            isNewPhone = isNewPhone,
        )
    }

    /** Nothing was ever recorded on this phone, and nothing deleted. */
    private suspend fun isNewPhone(): Boolean = changeLog.findAfterSeq(0, limit = 1).isEmpty()

    private suspend fun isStored(key: RowKey): Boolean = tableByName[key.table]?.findVersion(key.id) != null

    /**
     * A new phone takes the place of the one of the export, so it also remembers what was deleted there for good. It
     * does not come back by a sync then, and an older export asks about it. On a phone that has its own records
     * already this would be wrong: nothing was deleted on it.
     */
    private suspend fun takeErased(content: ImportContent) {
        content.erased.forEach { changeLog.insert(it.copy(seq = 0)) }
        content.erased.maxOfOrNull { it.hlc }?.let { clock.observe(it) }
    }

    /**
     * The notes about values that two phones had changed, and about deletions on another phone. With a row that is
     * new here all of them come along, also the answered ones, so that nobody is asked twice. For the other rows
     * only an open question about a value, which would be lost otherwise, unless the value was decided since the
     * export ([isDecidedSince]); whether to delete something is asked by the sync itself.
     *
     * @param newRows the rows that are new here.
     */
    private suspend fun conflictsToTake(
        content: ImportContent,
        newRows: Set<RowKey>,
        isHere: suspend (RowKey) -> Boolean,
    ): List<SyncConflictEntity> {
        if (content.conflicts.isEmpty()) return emptyList()
        val known = conflicts.findAll().map { it.question }.toSet()
        val inFile = content.rows.associateBy { it.key }
        return content.conflicts.distinctBy { it.question }.filter {
            it.question !in known &&
                (it.rowKey in newRows ||
                    (it.isOpenValue && isHere(it.rowKey) && !isDecidedSince(it, inFile[it.rowKey]?.row)))
        }
    }

    /**
     * Whether the value that [conflict] is about was changed or confirmed after the export [inFile], here or on
     * another phone: then a parent has decided, and an older file does not ask again (SYNC-14).
     */
    private suspend fun isDecidedSince(conflict: SyncConflictEntity, inFile: RowVersion?): Boolean {
        val here = tableByName[conflict.tableName]?.findVersion(conflict.rowId) ?: return false
        return MergeRules.of(conflict.tableName).fieldsOf(conflict.field).any { field ->
            val clock = here.clocks[field]
            val before = inFile?.clocks?.get(field)
            clock != null && before != null && clock > before
        }
    }

    /** Says which question it is, also on another phone. */
    private data class Question(val row: RowKey, val field: String, val otherHlc: Hlc)

    private val SyncConflictEntity.rowKey: RowKey get() = RowKey(tableName, rowId)

    private val SyncConflictEntity.question: Question get() = Question(rowKey, field, otherHlc)

    private val SyncConflictEntity.isOpenValue: Boolean
        get() = resolvedAt == null && field != SyncConflictEntity.ERASED

    private fun countOpen(report: MergeReport, taken: List<SyncConflictEntity>): Int {
        val ofMerge = report.conflicts.map { Question(it.key, it.conflict.field, it.conflict.otherHlc) }
        return (ofMerge + taken.filter { it.isOpenValue }.map { it.question }).distinct().size
    }

    private class MediaPlan(val toCopy: List<ExportedFile>, val missing: Int, val damaged: Int)

    /**
     * The photos and videos that are on this phone after the import, but whose files are not yet, or not as long as
     * they should be: then the file here is damaged, and the one in the export replaces it.
     */
    private suspend fun planMedia(archive: CheckedArchive, content: ImportContent, report: MergeReport): MediaPlan {
        val news = report.news
        val usedByNews = content.rows.filter { it.key in news && it.row.deletedAt == null }.mapNotNull { (table, row) ->
            when (table) {
                Tables.MEDIA_LINK -> row.text("assetId")
                Tables.CHILD -> row.text("photoAssetId")
                else -> null
            }
        }.toSet()
        val toCopy = mutableListOf<ExportedFile>()
        var missing = 0
        var damaged = 0
        for (asset in content.assets) {
            val isHereAfterwards = RowKey(Tables.MEDIA_ASSET, asset.id) in news || asset.id in usedByNews ||
                assets.findById(asset.id)?.let { it.sync.deletedAt == null } == true
            if (!isHereAfterwards) continue
            val here = media.find(asset.sha256)
            val exported = archive.media[asset.sha256]
            when {
                exported != null -> if (here?.length() != exported.bytes) toCopy += exported
                here != null -> {}
                asset.sha256 in archive.damagedMedia -> damaged++
                else -> missing++
            }
        }
        return MediaPlan(toCopy, missing, damaged)
    }

    /**
     * Deletes what an import has left during which the app was ended: the temporary files, and photos that no
     * record knows because the database never heard of them. To be called while no import is running.
     */
    suspend fun clearUp() {
        withContext(Dispatchers.IO) {
            folder.deleteRecursively()
            if (placing.exists()) {
                val placed = placing.readLines().filter { it.matches(Sha256) }
                // In a transaction like every other change of these files, see MediaStore.deleteUnused.
                database.withTransaction {
                    for (sha256 in placed) {
                        if (assets.findById(FixedIds.mediaAsset(sha256)) == null) media.find(sha256)?.delete()
                    }
                }
                placing.delete()
            }
            applyRemembered()
        }
    }
}
