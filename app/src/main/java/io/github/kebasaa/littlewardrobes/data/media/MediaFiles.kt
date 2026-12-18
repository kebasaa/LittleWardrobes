package io.github.kebasaa.littlewardrobes.data.media

import io.github.kebasaa.littlewardrobes.domain.hlc.WallClock
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/**
 * The media files on disk (work_plan.md B4), without the database:
 *
 * - `<yyyy>/<sha256>.<ext>`: the originals, in the folder of the year in which they were added on
 *   this phone. Another phone may have another year or extension, so a file is always looked up by
 *   its hash ([find]), never by a path computed from its row.
 * - `incoming/`: files still being written. They move into a year folder only when complete.
 * - `capture/`: where the camera app writes (res/xml/file_paths.xml).
 *
 * All functions access the disk.
 */
class MediaFiles(
    private val root: File,
    private val wallClock: WallClock = WallClock.System,
) {
    private val incoming = File(root, "incoming")
    private val captures = File(root, "capture")

    /** Hash to file, as last seen. Every use checks that the file is still there. */
    private val known = ConcurrentHashMap<String, File>()

    /** The original with this hash, or null if this phone does not have it (yet). */
    fun find(sha256: String): File? {
        known[sha256]?.let { if (it.isFile) return it }
        known.remove(sha256)
        for (file in originals()) known[file.name.substringBefore('.')] = file
        return known[sha256]
    }

    /** An empty file to write to, in the same file system as the originals. */
    fun newTemporary(): File {
        incoming.mkdirs()
        return File.createTempFile("import", null, incoming)
    }

    /**
     * Makes the [complete] file the original with the hash [sha256], which the caller has computed
     * or verified. It is moved in one step: there is never half a file under the final name.
     *
     * A file that is there already is replaced by this equal one. That gives it a new date, which
     * protects it from the cleanup like a newly added one (see `MediaStore.deleteUnused`).
     */
    fun store(complete: File, sha256: String, mimeType: String): File {
        require(sha256.length == 64 && sha256.all { it in '0'..'9' || it in 'a'..'f' }) { "Not a SHA-256" }
        val now = wallClock.millis()
        val target = find(sha256) ?: File(yearFolder(now), "$sha256.${extensionFor(mimeType)}")
        target.parentFile?.mkdirs()
        complete.setLastModified(now)
        Files.move(complete.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        known[sha256] = target
        return target
    }

    /** The name of a new file for the camera app to write to. */
    fun newCapture(video: Boolean): String {
        captures.mkdirs()
        return uuidV7() + if (video) CAPTURED_VIDEO else CAPTURED_PHOTO
    }

    /** The file of a [newCapture]; it does not exist before the camera app has written it. */
    fun captureFile(name: String): File = File(captures, name)

    /** Deletes what an interrupted import or a cancelled capture left before [olderThan]. */
    fun deleteAbandoned(olderThan: Long) {
        for (folder in listOf(incoming, captures)) {
            folder.listFiles().orEmpty().filter { it.lastModified() < olderThan }.forEach { it.delete() }
        }
    }

    private fun originals(): List<File> =
        root.listFiles().orEmpty()
            .filter { folder -> folder.name.length == 4 && folder.name.all { it in '0'..'9' } }
            .flatMap { it.listFiles().orEmpty().asList() }

    private fun yearFolder(now: Long): File {
        val year = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).year
        return File(root, year.toString().padStart(4, '0'))
    }

    companion object {
        const val CAPTURED_PHOTO = ".jpg"
        const val CAPTURED_VIDEO = ".mp4"
    }
}
