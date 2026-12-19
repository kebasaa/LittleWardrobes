package io.github.kebasaa.littlewardrobes.data.backup.restore

import io.github.kebasaa.littlewardrobes.data.backup.export.ExportManifest
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportPaths
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportedFile
import io.github.kebasaa.littlewardrobes.data.backup.export.ExportedSettings
import io.github.kebasaa.littlewardrobes.data.backup.export.HashingOutput
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** Why there is no import. Nothing was changed then. */
enum class ImportProblem {
    NOT_AN_EXPORT,

    /** Cut off, damaged, or changed after the export. */
    DAMAGED,

    /** Made by a newer version of the app. */
    NEWER,

    /** The place where the file is does not give it. */
    UNREADABLE,

    /** This phone has too little free storage. */
    NO_SPACE,

    /** Something on this phone went wrong. */
    FAILED,
}

class ImportException(val problem: ImportProblem, cause: Throwable? = null) : Exception(cause)

/** Room that is left free on the phone, also for the database to grow. */
internal const val RESERVE_BYTES = 20L * 1_024 * 1_024

/** An export in which every file is as the manifest says. */
internal class CheckedArchive(val manifest: ExportManifest, val settings: ExportedSettings?) {
    /** The photos and videos by the SHA-256 of what is really in the ZIP, so a damaged one is under another name. */
    val media: Map<String, ExportedFile> =
        manifest.files.filter { it.path.startsWith(ExportPaths.MEDIA) }.associateBy { it.sha256 }

    /** The SHA-256 of the photos and videos that the file has, but not as they once were. */
    val damagedMedia: Set<String> = manifest.media.map { it.sha256 }.filter { it !in media }.toSet()
}

/**
 * Reads an export file (work_plan.md B9). It can come from anywhere, so nothing in it is trusted: no path from the
 * ZIP is ever used as a path on this phone, and nothing may be larger than is plausible.
 *
 * `ZipInputStream` and not `ZipFile`: above 4 GB the file is in a format that the latter need not know.
 *
 * All functions throw [ImportException], or `CancellationException`.
 *
 * @param freeBytes on this phone.
 */
internal class ArchiveReader(private val source: ImportSource, private val freeBytes: () -> Long) {
    /**
     * Goes through the whole file and compares it with its manifest, which comes last.
     *
     * @param databaseFile gets the copy of the database.
     * @param schemaVersion the version of this app's database.
     */
    suspend fun check(databaseFile: File, schemaVersion: Int, onProgress: (Float?) -> Unit): CheckedArchive {
        val paths = mutableSetOf<String>()
        try {
            return reading {
                ZipFiles(source, onProgress).use { zip -> check(zip, paths, databaseFile, schemaVersion) }
            }
        } catch (e: ImportException) {
            // A damaged export is one only if there is anything of an export in it.
            val isExport = paths.any { it == ExportPaths.SCHEMA || it == ExportPaths.DATABASE || it.startsWith(JSON) }
            if (e.problem == ImportProblem.DAMAGED && !isExport) {
                throw ImportException(ImportProblem.NOT_AN_EXPORT, e)
            }
            throw e
        }
    }

    private suspend fun check(
        zip: ZipFiles,
        paths: MutableSet<String>,
        databaseFile: File,
        schemaVersion: Int,
    ): CheckedArchive {
        val found = mutableMapOf<String, ExportedFile>()
        val manifestText = ByteArrayOutputStream()
        val settingsText = ByteArrayOutputStream()
        while (true) {
            val path = zip.next() ?: break
            // Else a ZIP of something else would be read to its end first.
            if (paths.isEmpty() && !isFirstOfExport(path)) throw damaged()
            if (!paths.add(path)) throw damaged()
            found[path] = when (path) {
                ExportPaths.MANIFEST -> zip.read(path, manifestText, MAX_TEXT_BYTES)
                ExportPaths.SETTINGS -> zip.read(path, settingsText, MAX_TEXT_BYTES)
                ExportPaths.DATABASE -> zip.readDatabase(databaseFile)
                else -> zip.read(path, Nowhere)
            }
        }
        val manifest = parseManifest(manifestText.toByteArray().decodeToString(), schemaVersion)
        val listed = manifest.files.associateBy { it.path }
        if (listed.size != manifest.files.size || listed != found - ExportPaths.MANIFEST) throw damaged()
        if (ExportPaths.DATABASE !in listed) throw damaged()
        val settings = if (ExportPaths.SETTINGS in listed) {
            ExportedSettings.parse(settingsText.toByteArray().decodeToString())
        } else {
            null
        }
        return CheckedArchive(manifest, settings)
    }

    private suspend fun ZipFiles.readDatabase(file: File): ExportedFile {
        val room = freeBytes() - RESERVE_BYTES
        return storing { FileOutputStream(file) }.use { output ->
            if (room < MAX_DATABASE_BYTES) {
                read(ExportPaths.DATABASE, StoredOutput(output), room, ImportProblem.NO_SPACE)
            } else {
                read(ExportPaths.DATABASE, StoredOutput(output), MAX_DATABASE_BYTES)
            }
        }
    }

    /**
     * Copies some [files] of an archive that was checked, and compares them again: the file may have changed
     * since.
     *
     * @param newFile makes the file to write to. It is the caller's to delete, also after an error.
     */
    suspend fun copy(files: Collection<ExportedFile>, newFile: (ExportedFile) -> File, onProgress: (Float?) -> Unit) {
        val wanted = files.associateBy { it.path }.toMutableMap()
        val total = files.sumOf { it.bytes }
        var done = 0L
        reading {
            ZipFiles(source).use { zip ->
                while (wanted.isNotEmpty()) {
                    val path = zip.next() ?: throw damaged()
                    val expected = wanted.remove(path)
                    if (expected == null) {
                        zip.read(path, Nowhere)
                    } else {
                        storing { FileOutputStream(newFile(expected)) }.use { output ->
                            val copied = zip.read(path, StoredOutput(output), expected.bytes)
                            if (copied != expected) throw damaged()
                            // On disk before it gets its final name, also if the phone loses power.
                            storing { output.fd.sync() }
                        }
                        done += expected.bytes
                        onProgress(if (total == 0L) null else (done.toDouble() / total).toFloat())
                    }
                }
            }
        }
    }

    /** The versions are read first: what a newer app writes may look different in any way. */
    private fun parseManifest(text: String, schemaVersion: Int): ExportManifest {
        val header = try {
            Json.parseToJsonElement(text) as? JsonObject
        } catch (_: SerializationException) {
            null
        } ?: throw damaged()
        val format = (header["format"] as? JsonPrimitive)?.contentOrNull
        val formatVersion = (header["formatVersion"] as? JsonPrimitive)?.intOrNull ?: 0
        val itsSchemaVersion = (header["schemaVersion"] as? JsonPrimitive)?.intOrNull ?: 0
        if (format != ExportManifest.FORMAT) throw ImportException(ImportProblem.NOT_AN_EXPORT)
        if (formatVersion > ExportManifest.FORMAT_VERSION || itsSchemaVersion > schemaVersion) {
            throw ImportException(ImportProblem.NEWER)
        }
        if (formatVersion < 1 || itsSchemaVersion < 1) throw damaged()
        return ExportManifest.parse(text)
    }

    private fun isFirstOfExport(path: String): Boolean =
        path == ExportPaths.README || path == ExportPaths.SCHEMA || path == ExportPaths.MANIFEST ||
            path.startsWith("data/") || path.startsWith(ExportPaths.MEDIA)

    private companion object {
        const val JSON = "data/json/"

        /** Tens of thousands of photos fit into a manifest of this size. It is held in memory. */
        const val MAX_TEXT_BYTES = 32L * 1_024 * 1_024
        const val MAX_DATABASE_BYTES = 1_024L * 1_024 * 1_024
    }
}

/** The files in a ZIP, one after the other. */
private class ZipFiles(source: ImportSource, private val onProgress: (Float?) -> Unit = {}) : Closeable {
    private val size = source.size()
    private val input = SourceInput(readingSource { source.openInput() })
    private val zip = ZipInputStream(BufferedInputStream(input, BLOCK_BYTES))
    private val block = ByteArray(BLOCK_BYTES)
    private var unpackedBytes = 0L
    private var entries = 0
    private var percent = -1

    /** The path of the next file, null after the last one. The one before has to be [read] completely. */
    fun next(): String? {
        while (true) {
            val entry = zip.nextEntry ?: return null
            entries++
            if (entries > MAX_ENTRIES || !isSafe(entry.name)) throw damaged()
            if (!entry.isDirectory) return entry.name
            // Another program may have packed the files again, with their folders.
            if (zip.read() >= 0) throw damaged()
        }
    }

    /** @param tooLarge the problem if there is more than [limit]. */
    suspend fun read(
        path: String,
        output: OutputStream,
        limit: Long = Long.MAX_VALUE,
        tooLarge: ImportProblem = ImportProblem.DAMAGED,
    ): ExportedFile {
        val content = HashingOutput(output)
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = zip.read(block)
            if (count < 0) return ExportedFile(path, content.bytes, content.sha256())
            unpackedBytes += count
            // A small file that becomes huge when it is unpacked.
            if (unpackedBytes > PLAUSIBLE_BYTES && unpackedBytes / MAX_RATIO > input.bytes) throw damaged()
            if (content.bytes + count > limit) throw ImportException(tooLarge)
            content.write(block, 0, count)
            reportProgress()
        }
    }

    /** Only whole percent: a video has thousands of blocks. */
    private fun reportProgress() {
        if (size == null) return
        val now = (input.bytes * 100 / size).toInt().coerceIn(0, 100)
        if (now != percent) {
            percent = now
            onProgress(now / 100f)
        }
    }

    private fun isSafe(path: String): Boolean =
        path.length <= MAX_PATH && path.none { it == '\\' || it == ':' || it.isISOControl() } &&
            path.removeSuffix("/").split('/').none { it.isEmpty() || it == "." || it == ".." }

    override fun close() = zip.close()

    private companion object {
        const val BLOCK_BYTES = 64 * 1_024
        const val MAX_ENTRIES = 100_000
        const val MAX_PATH = 255
        const val PLAUSIBLE_BYTES = 256L * 1_024 * 1_024
        const val MAX_RATIO = 100
    }
}

/** Counts what is read, and tells errors of the place where the file is from a damaged ZIP. */
private class SourceInput(private val input: InputStream) : InputStream() {
    var bytes = 0L
        private set

    override fun read(): Int = readingSource { input.read() }.also { if (it >= 0) bytes++ }

    override fun read(target: ByteArray, offset: Int, length: Int): Int =
        readingSource { input.read(target, offset, length) }.also { if (it > 0) bytes += it }

    override fun close() {
        try {
            input.close()
        } catch (_: IOException) {
            // Everything that was needed has been read.
        }
    }
}

/** Writes to the storage of this phone, where an error nearly always means that it is full. */
private class StoredOutput(private val output: OutputStream) : OutputStream() {
    override fun write(byte: Int) = storing { output.write(byte) }

    override fun write(source: ByteArray, offset: Int, length: Int) = storing { output.write(source, offset, length) }
}

private object Nowhere : OutputStream() {
    override fun write(byte: Int) = Unit

    override fun write(source: ByteArray, offset: Int, length: Int) = Unit
}

internal fun damaged(cause: Throwable? = null) = ImportException(ImportProblem.DAMAGED, cause)

/** What is left when the errors of the source and of the storage have their own names is the fault of the file. */
private inline fun <T> reading(block: () -> T): T = try {
    block()
} catch (e: IOException) {
    throw damaged(e)
} catch (e: IllegalArgumentException) {
    // Also SerializationException.
    throw damaged(e)
}

/** The app behind the file may fail in any way. */
private inline fun <T> readingSource(block: () -> T): T = try {
    block()
} catch (e: IOException) {
    throw ImportException(ImportProblem.UNREADABLE, e)
} catch (e: RuntimeException) {
    throw ImportException(ImportProblem.UNREADABLE, e)
}

private inline fun <T> storing(block: () -> T): T = try {
    block()
} catch (e: IOException) {
    throw ImportException(ImportProblem.NO_SPACE, e)
}
