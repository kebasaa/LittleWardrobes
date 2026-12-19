package io.github.kebasaa.littlewardrobes.data.backup.restore

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import io.github.kebasaa.littlewardrobes.data.backup.export.DocumentTarget
import java.io.IOException
import java.io.InputStream

/** The file to import. All functions access the disk, or even the network. */
interface ImportSource {
    /** In bytes, null if unknown. Only for showing the progress. */
    fun size(): Long?

    /** Called twice: to check the file, and to copy the photos. Throws [IOException]. */
    fun openInput(): InputStream
}

/** The file that the user has chosen with Android's file picker (ACTION_OPEN_DOCUMENT). */
class DocumentSource(context: Context, private val uri: Uri) : ImportSource {
    private val resolver = context.contentResolver
    private val document = DocumentTarget(context, uri)

    override fun size(): Long? = try {
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            // Some apps behind the picker answer with other columns than asked for.
            val column = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (column >= 0 && cursor.moveToFirst() && !cursor.isNull(column)) cursor.getLong(column) else null
        }?.takeIf { it > 0 }
    } catch (_: RuntimeException) {
        null
    }

    override fun openInput(): InputStream = document.openInput()
}
