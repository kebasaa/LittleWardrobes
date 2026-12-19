package io.github.kebasaa.littlewardrobes.data.backup.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Where an export is written to. All functions access the disk, or even the network. */
interface ExportTarget {
    /** Finds the same file again after a restart of the app. */
    val address: String

    /** What the file is called there, null if unknown. */
    fun fileName(): String?

    /** Empties the file first. Throws [IOException]. */
    fun openOutput(): OutputStream

    /** Throws [IOException]. */
    fun openInput(): InputStream

    /** Returns whether the file is gone. */
    fun delete(): Boolean

    /** Asks to be allowed to delete the file after a restart too, until [releaseAccess]. Does its best. */
    fun keepAccess()

    fun releaseAccess()
}

/** The file that the user has chosen with Android's file picker (ACTION_CREATE_DOCUMENT). */
class DocumentTarget(context: Context, private val uri: Uri) : ExportTarget {
    private val resolver = context.contentResolver

    override val address: String = uri.toString()

    override fun fileName(): String? = try {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
        }
    } catch (_: RuntimeException) {
        null
    }

    /**
     * "w" alone need not empty a file that the user chose to replace, but not every app behind the picker knows
     * "wt". If an old end stays behind for that reason, the check after writing finds it.
     */
    override fun openOutput(): OutputStream = try {
        opened { resolver.openOutputStream(uri, "wt") }
    } catch (_: IOException) {
        opened { resolver.openOutputStream(uri, "w") }
    }

    override fun openInput(): InputStream = opened { resolver.openInputStream(uri) }

    override fun delete(): Boolean = try {
        DocumentsContract.deleteDocument(resolver, uri)
    } catch (_: FileNotFoundException) {
        false
    } catch (_: RuntimeException) {
        false
    }

    override fun keepAccess() = ignoringRefusal { resolver.takePersistableUriPermission(uri, ACCESS) }

    override fun releaseAccess() = ignoringRefusal { resolver.releasePersistableUriPermission(uri, ACCESS) }

    /** Not every app behind the picker gives an access that lasts. */
    private fun ignoringRefusal(change: () -> Unit) {
        try {
            change()
        } catch (_: RuntimeException) {
            // Then the user is told about a file that is left.
        }
    }

    /** The app behind the address may fail in any way; here that is just a file that cannot be opened. */
    private fun <T : Any> opened(open: () -> T?): T = try {
        open()
    } catch (e: RuntimeException) {
        throw IOException("The file cannot be opened", e)
    } ?: throw FileNotFoundException("The file cannot be opened")

    private companion object {
        const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
