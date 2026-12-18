package io.github.kebasaa.littlewardrobes.data.media

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetDao
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaLinkEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import io.github.kebasaa.littlewardrobes.domain.hlc.WallClock
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** The chosen file is neither an image nor a video. */
class UnsupportedMediaException : IOException("Neither an image nor a video")

/**
 * Photos and videos (work_plan.md B4): the original files ([MediaFiles]) and their rows.
 *
 * Adding one is two steps, so that a form can show a photo before it is saved: an `import...`
 * function stores the file and its `MediaAsset`, then [attach] links it to a record. An asset that
 * is never linked is cleaned up after [KEEP_DAYS] days.
 *
 * The same content is stored once, however often it is added, under whatever name.
 *
 * One per app (AppContainer.mediaStore).
 */
class MediaStore(
    private val context: Context,
    private val files: MediaFiles,
    private val assets: MediaAssetDao,
    private val tables: SyncedTables,
    private val writer: SyncedWriter,
    private val wallClock: WallClock = WallClock.System,
) {
    private val resolver: ContentResolver get() = context.contentResolver

    /**
     * Copies the photo or video at [uri], e.g. from the Photo Picker, byte for byte. Throws
     * [IOException] if it cannot be read or is neither; nothing is left behind then.
     */
    suspend fun importFrom(uri: Uri): MediaAssetEntity = withContext(Dispatchers.IO) {
        importFrom(declaredType = typeOf(uri), fileName = nameOf(uri)) { openStream(uri) }
    }

    /**
     * The same for any source, e.g. an export file. [newStream] is called once, on a background thread;
     * the stream is closed here.
     */
    suspend fun importFrom(
        declaredType: String?,
        fileName: String?,
        newStream: () -> InputStream,
    ): MediaAssetEntity = withContext(Dispatchers.IO) {
        val temporary = files.newTemporary()
        try {
            val sha256 = newStream().use { input ->
                FileOutputStream(temporary).use { output ->
                    val hash = copyAndHash(input, output)
                    // On disk before it gets its final name, also if the phone loses power.
                    output.fd.sync()
                    hash
                }
            }
            add(temporary, sha256, declaredType, fileName)
        } finally {
            temporary.delete() // Does nothing once the file has been moved to its place.
        }
    }

    /**
     * Prepares a new file for the camera app and returns its name. Keep the name in saved state:
     * Android may end this app while the camera is open, and [importCapture] then still finds it.
     */
    fun newCapture(video: Boolean): String = files.newCapture(video)

    /** The address at which the camera app may write the [capture]. */
    fun captureUri(capture: String): Uri =
        FileProvider.getUriForFile(context, context.packageName + FILE_PROVIDER_SUFFIX, files.captureFile(capture))

    /** Takes over the file the camera app has written. Throws [IOException] if there is none. */
    suspend fun importCapture(capture: String): MediaAssetEntity = withContext(Dispatchers.IO) {
        val file = files.captureFile(capture)
        val type = if (capture.endsWith(MediaFiles.CAPTURED_VIDEO)) "video/mp4" else "image/jpeg"
        try {
            val sha256 = FileInputStream(file).use { copyAndHash(it, output = null) }
            add(file, sha256, type, fileName = null)
        } finally {
            file.delete()
        }
    }

    /**
     * Attaches an asset to the record [ownerId] of [ownerTable] (one of [Tables]). The role
     * `REPORT` is for photographed papers: they are shown with the record but never as a profile
     * picture (CHD-08).
     */
    suspend fun attach(
        assetId: String,
        ownerTable: String,
        ownerId: String,
        role: MediaRole = MediaRole.PICTURE,
        caption: String? = null,
        sortOrder: Int = 0,
    ): MediaLinkEntity = writer.transaction {
        // Normally live already. The cleanup may have taken it if a form was open for a month.
        checkNotNull(writer.restore(tables.mediaAssets, assetId)) { "No such media asset" }
        writer.add(
            tables.mediaLinks,
            MediaLinkEntity(uuidV7(), assetId, ownerTable, ownerId, role, caption, sortOrder),
        )
    }

    /** Removes a photo or video from its record. The file stays for [KEEP_DAYS] days. */
    suspend fun detach(linkId: String): Boolean = writer.remove(tables.mediaLinks, linkId)

    /** Undoes [detach]. */
    suspend fun attachAgain(linkId: String): MediaLinkEntity? = writer.restore(tables.mediaLinks, linkId)

    /** The original, or null if this phone does not have it: not synced or not restored yet. */
    suspend fun fileOf(asset: MediaAssetEntity): File? = withContext(Dispatchers.IO) { files.find(asset.sha256) }

    /**
     * The cleanup (B4): removes the assets that nothing has used for [KEEP_DAYS] days, with their
     * files, and returns how many. A file is deleted only if
     *
     * - the database says that it is unused: no link, no removed link younger than that, and not
     *   the chosen photo of a child, and
     * - it was added on this phone longer ago than that, also if it was added for a second time.
     *   This spares a photo in a form not saved yet, and one whose links are still being synced.
     *
     * Each import puts its file in place within a database transaction, and so does this: they
     * cannot run at the same time. A row whose file is not here is left alone, because another
     * phone may have the file and links that this one does not know yet.
     */
    suspend fun deleteUnused(): Int = withContext(Dispatchers.IO) {
        val now = wallClock.millis()
        files.deleteAbandoned(olderThan = now - ABANDONED_MILLIS)
        val limit = now - KEEP_DAYS * DAY_MILLIS
        if (limit <= 0) return@withContext 0
        writer.transaction {
            assets.findUnused(before = Hlc(limit, 0, "cleanup")).count { asset ->
                val file = files.find(asset.sha256)
                if (file != null && file.lastModified() < limit && file.delete()) {
                    writer.remove(tables.mediaAssets, asset.id)
                } else {
                    false
                }
            }
        }
    }

    /**
     * Deletes those of the [assetIds] that nothing uses any more, rows and files, at once and for good. Only for
     * `ErasureRepository`, as the last step of the transaction that has deleted what used them: the files
     * cannot be brought back if that fails.
     */
    suspend fun eraseUnused(assetIds: Set<String>) {
        writer.transaction {
            val unused = assetIds.filterNot { assets.isUsed(it) }.mapNotNull { assets.findById(it) }
            unused.forEach { writer.erase(tables.mediaAssets, it.id) }
            unused.forEach { files.find(it.sha256)?.delete() }
        }
    }

    private suspend fun add(
        complete: File,
        sha256: String,
        declaredType: String?,
        fileName: String?,
    ): MediaAssetEntity {
        if (complete.length() == 0L) throw IOException("The file is empty")
        val details = readMediaDetails(complete, declaredType) ?: throw UnsupportedMediaException()
        val asset = MediaAssetEntity(
            id = FixedIds.mediaAsset(sha256),
            sha256 = sha256,
            mimeType = details.mimeType,
            originalFileName = fileName,
            byteSize = complete.length(),
            takenAt = details.takenAt,
            width = details.width,
            height = details.height,
            durationMs = details.durationMs,
        )
        return writer.transaction {
            files.store(complete, sha256, details.mimeType)
            // If the same file was added before, this returns the row it already has.
            writer.add(tables.mediaAssets, asset)
        }
    }

    /** Copies [input] to [output], if any, and returns the SHA-256 in lower-case hex. */
    private suspend fun copyAndHash(input: InputStream, output: OutputStream?): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_BYTES)
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
            output?.write(buffer, 0, count)
        }
        return digest.digest().toHexString()
    }

    // The app behind a content URI may fail in any way; here that is just a file that cannot be read.

    private fun openStream(uri: Uri): InputStream = try {
        resolver.openInputStream(uri)
    } catch (e: RuntimeException) {
        throw IOException("The file cannot be opened", e)
    } ?: throw FileNotFoundException("The file cannot be opened")

    private fun typeOf(uri: Uri): String? = try {
        resolver.getType(uri)
    } catch (e: RuntimeException) {
        null
    }

    private fun nameOf(uri: Uri): String? = try {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
        }
    } catch (e: RuntimeException) {
        null
    }

    companion object {
        /** How long a file stays after its last use. */
        const val KEEP_DAYS = 30

        /** The authority of the FileProvider in the manifest, after the package name. */
        const val FILE_PROVIDER_SUFFIX = ".files"

        private const val DAY_MILLIS = 24 * 60 * 60 * 1_000L
        private const val ABANDONED_MILLIS = DAY_MILLIS
        private const val BUFFER_BYTES = 64 * 1_024

        fun create(context: Context, assets: MediaAssetDao, tables: SyncedTables, writer: SyncedWriter): MediaStore =
            MediaStore(context, MediaFiles(File(context.filesDir, "media")), assets, tables, writer)
    }
}
