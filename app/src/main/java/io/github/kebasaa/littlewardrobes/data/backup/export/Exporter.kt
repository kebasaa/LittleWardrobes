package io.github.kebasaa.littlewardrobes.data.backup.export

import android.content.Context
import android.database.SQLException
import android.database.sqlite.SQLiteDatabase
import io.github.kebasaa.littlewardrobes.BuildConfig
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.media.MediaFiles
import io.github.kebasaa.littlewardrobes.reference.CatalogueNames
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** How far an export is. [fraction] is null while that is not known. */
data class ExportProgress(val step: Step, val fraction: Float? = null) {
    enum class Step { READING, WRITING, CHECKING }
}

/**
 * A finished export, which was read again and is whole.
 *
 * @property missingMedia photos and videos that this phone does not have, so they are not in the file.
 * @property damagedMedia those whose file on this phone is not the one that was added once. They are in it.
 */
data class ExportReport(val fileName: String?, val missingMedia: Int, val damagedMedia: Int)

enum class ExportProblem {
    /** Something on this phone could not be read. */
    READING,

    /** The chosen place does not take the file, or not all of it. */
    WRITING,

    /** What is in the chosen place is not what was written. */
    CHECKING,
}

class ExportException(val problem: ExportProblem, cause: Throwable? = null) : Exception(cause)

/** Writes the export files of work_plan.md B9. */
class Exporter(
    private val context: Context,
    private val database: AppDatabase,
    private val media: MediaFiles,
    private val sizeSlots: suspend () -> SizeSlots,
    private val shoeSizes: suspend () -> ShoeSizes,
    private val settings: suspend () -> ExportedSettings,
    private val now: () -> Instant = Instant::now,
) {
    /**
     * Writes [scope] to [target] and reads the file again to make sure that it is whole. Throws
     * [ExportException], or `CancellationException` if it is cancelled; the caller then deletes the file.
     */
    suspend fun export(
        scope: ExportScope,
        target: ExportTarget,
        onProgress: (ExportProgress) -> Unit = {},
    ): ExportReport = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, "export")
        // Of an export during which the app was ended.
        folder.deleteRecursively()
        try {
            onProgress(ExportProgress(ExportProgress.Step.READING))
            if (!folder.mkdirs()) throw IOException("No room for the temporary files")
            val output = HashingOutput(TargetOutput(writing { target.openOutput() }))
            // Closing the stream does not complete the ZIP, see ExportZip.
            val manifest = output.use { write(scope, folder, it, onProgress) }
            check(target, output, onProgress)
            ExportReport(
                fileName = target.fileName(),
                missingMedia = manifest.missingMedia.size,
                damagedMedia = manifest.media.count { it.isDamaged },
            )
        } catch (e: IOException) {
            throw ExportException(ExportProblem.READING, e)
        } catch (e: SQLException) {
            throw ExportException(ExportProblem.READING, e)
        } finally {
            folder.deleteRecursively()
        }
    }

    private suspend fun write(
        scope: ExportScope,
        folder: File,
        output: OutputStream,
        onProgress: (ExportProgress) -> Unit,
    ): ExportManifest {
        val exportedAt = now().toString()
        // Before the database: after an erasure in between, they name a child that is gone, which does no harm.
        val phoneSettings = if (scope.kind == ExportScope.Kind.HOUSEHOLD) settings() else null
        val sizes = sizeSlots()
        val zip = ExportZip(output)

        val copy = DatabaseCopy.create(database, scope, File(folder, "copy.sqlite"))
        val media = copy.use {
            zip.add(ExportPaths.README, readme(copy, scope, exportedAt))
            zip.add(ExportPaths.SCHEMA, context.rawText(R.raw.export_schema) + "\n" + schemaOf(copy))
            writeTables(zip, copy, sizes)
            mediaOf(copy.db)
        }
        zip.add(ExportPaths.DATABASE) { target -> FileInputStream(copy.file).use { pass(it, target) } }
        if (phoneSettings != null) zip.add(ExportPaths.SETTINGS, phoneSettings.toJson())

        val (exported, missing) = writeMedia(zip, media, onProgress)
        val manifest = ExportManifest(
            appVersion = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
            schemaVersion = copy.version,
            exportedAt = exportedAt,
            scope = scope,
            tables = copy.tables,
            leftOutTables = copy.leftOut,
            files = zip.files.toList(),
            media = exported,
            missingMedia = missing,
        )
        // Last, so that a file that was cut off has none.
        zip.add(ExportPaths.MANIFEST, manifest.toJson())
        zip.finish()
        return manifest
    }

    private suspend fun writeTables(zip: ExportZip, copy: DatabaseCopy, sizes: SizeSlots) {
        val names = CatalogueNames(context)
        for (table in copy.tables.map { it.name }) {
            currentCoroutineContext().ensureActive()
            zip.add(ExportPaths.json(table)) { copy.db.writeJson(table, it) }
            val extra = if (table == Tables.INVENTORY_LINE) {
                copy.db.inventoryLineNames(names, sizes, shoeSizes())
            } else {
                null
            }
            zip.add(ExportPaths.csv(table)) { copy.db.writeCsv(table, extra, it) }
        }
    }

    /** Writes the files this phone has. Returns their entries for the manifest, and those of the missing ones. */
    private suspend fun writeMedia(
        zip: ExportZip,
        media: List<MediaToExport>,
        onProgress: (ExportProgress) -> Unit,
    ): Pair<List<ExportedMedia>, List<ExportedMedia>> {
        val total = media.sumOf { asset -> this.media.find(asset.entry.sha256)?.length() ?: 0L }
        val progress = ProgressCounter(ExportProgress.Step.WRITING, total, onProgress)
        val exported = mutableListOf<ExportedMedia>()
        val missing = mutableListOf<ExportedMedia>()
        for (asset in media) {
            val entry = asset.entry
            // Opened only now: since the rows were read, the user may have deleted the child.
            val file = this.media.find(entry.sha256)
            val input = try {
                file?.let { FileInputStream(it) }
            } catch (_: FileNotFoundException) {
                null
            }
            if (file == null || input == null) {
                // The file of a removed one is deleted after a while, nothing is missing then.
                if (!asset.isRemoved) missing += entry
                continue
            }
            val path = ExportPaths.MEDIA + file.parentFile?.name + "/" + file.name
            val written = input.use { zip.add(path, compress = false) { target -> pass(it, target, progress) } }
            exported += entry.copy(path = path, isDamaged = written.sha256 != entry.sha256)
        }
        return exported to missing
    }

    /** Some places take a moment until a new file can be read, so there is more than one attempt. */
    private suspend fun check(target: ExportTarget, written: HashingOutput, onProgress: (ExportProgress) -> Unit) {
        val sha256 = written.sha256()
        repeat(CHECK_ATTEMPTS) { attempt ->
            if (attempt > 0) delay(CHECK_PAUSE_MILLIS)
            val progress = ProgressCounter(ExportProgress.Step.CHECKING, written.bytes, onProgress)
            val found = try {
                val content = HashingOutput(Nowhere)
                target.openInput().use { pass(it, content, progress) }
                content
            } catch (_: IOException) {
                null
            }
            if (found != null && found.bytes == written.bytes && found.sha256() == sha256) return
        }
        throw ExportException(ExportProblem.CHECKING)
    }

    private fun readme(copy: DatabaseCopy, scope: ExportScope, exportedAt: String): String {
        val what = when (scope.kind) {
            ExportScope.Kind.HOUSEHOLD -> R.string.backup_readme_household
            ExportScope.Kind.PREGNANCY -> R.string.backup_readme_pregnancy
            ExportScope.Kind.CHILD ->
                if (scope.withPregnancy) R.string.backup_readme_child_pregnancy else R.string.backup_readme_child
        }
        return context.rawText(R.raw.export_readme)
            .replace("{scope}", context.getString(what))
            .replace("{time}", exportedAt)
            .replace("{app}", BuildConfig.VERSION_NAME)
            .replace("{schema}", copy.version.toString())
    }

    private companion object {
        const val CHECK_ATTEMPTS = 3
        const val CHECK_PAUSE_MILLIS = 1_000L
    }
}

/** An asset of the export. [entry] has no path yet. */
private class MediaToExport(val entry: ExportedMedia, val isRemoved: Boolean)

/** The photos and videos of the copied rows, with the records that show them. */
private fun mediaOf(db: SQLiteDatabase): List<MediaToExport> {
    val uses = mutableMapOf<String, MutableList<MediaUse>>()
    db.rawQuery(
        "SELECT assetId, ownerTable, ownerId, role, caption FROM MediaLink WHERE deletedAt IS NULL " +
            "ORDER BY ownerTable, ownerId, sortOrder",
        null,
    ).use { rows ->
        while (rows.moveToNext()) {
            uses.getOrPut(rows.getString(0)) { mutableListOf() } +=
                MediaUse(rows.getString(1), rows.getString(2), rows.getString(3), rows.getString(4))
        }
    }
    db.rawQuery("SELECT photoAssetId, id FROM Child WHERE photoAssetId IS NOT NULL AND deletedAt IS NULL", null)
        .use { rows ->
            while (rows.moveToNext()) {
                uses.getOrPut(rows.getString(0)) { mutableListOf() } +=
                    MediaUse(Tables.CHILD, rows.getString(1), MediaUse.PROFILE_PICTURE)
            }
        }
    return db.rawQuery(
        "SELECT id, sha256, mimeType, originalFileName, takenAt, deletedAt FROM MediaAsset ORDER BY rowid",
        null,
    ).use { rows ->
        buildList {
            while (rows.moveToNext()) {
                val id = rows.getString(0)
                val entry = ExportedMedia(
                    assetId = id,
                    sha256 = rows.getString(1),
                    mimeType = rows.getString(2),
                    originalFileName = rows.getString(3),
                    takenAt = rows.getString(4),
                    records = uses[id].orEmpty(),
                )
                add(MediaToExport(entry, isRemoved = !rows.isNull(5)))
            }
        }
    }
}

private fun Context.rawText(id: Int): String =
    resources.openRawResource(id).bufferedReader().use { it.readText() }.replace("\r\n", "\n")

/** Reports only whole percent: a video has thousands of blocks. */
private class ProgressCounter(
    private val step: ExportProgress.Step,
    private val total: Long,
    private val onProgress: (ExportProgress) -> Unit,
) {
    private var done = 0L
    private var percent = -1

    init {
        add(0)
    }

    fun add(bytes: Int) {
        done += bytes
        val now = if (total == 0L) 0 else (done * 100 / total).toInt().coerceAtMost(100)
        if (now != percent) {
            percent = now
            onProgress(ExportProgress(step, now / 100f))
        }
    }
}

/** Copies everything in small blocks and can be cancelled between them. */
private suspend fun pass(input: InputStream, output: OutputStream, progress: ProgressCounter? = null) {
    val buffer = ByteArray(BLOCK_BYTES)
    while (true) {
        currentCoroutineContext().ensureActive()
        val count = input.read(buffer)
        if (count < 0) return
        output.write(buffer, 0, count)
        progress?.add(count)
    }
}

private const val BLOCK_BYTES = 64 * 1_024

/** Tells errors of the chosen place from those of this phone. */
private inline fun <T> writing(block: () -> T): T = try {
    block()
} catch (e: IOException) {
    throw ExportException(ExportProblem.WRITING, e)
}

private class TargetOutput(private val output: OutputStream) : OutputStream() {
    override fun write(byte: Int) = writing { output.write(byte) }

    override fun write(source: ByteArray, offset: Int, length: Int) =
        writing { output.write(source, offset, length) }

    override fun flush() = writing { output.flush() }

    override fun close() = writing { output.close() }
}

private object Nowhere : OutputStream() {
    override fun write(byte: Int) = Unit

    override fun write(source: ByteArray, offset: Int, length: Int) = Unit
}
