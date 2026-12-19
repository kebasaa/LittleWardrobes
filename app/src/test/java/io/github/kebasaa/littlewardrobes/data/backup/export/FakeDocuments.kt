package io.github.kebasaa.littlewardrobes.data.backup.export

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import java.io.File
import java.io.FileNotFoundException
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/** The app behind Android's file picker, with one document. */
class FakeDocuments : ContentProvider() {
    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    val file = File(app.filesDir, "chosen.zip")

    /** Whether it knows "wt", which says that a file that is there already is emptied. */
    var canTruncate = true
    var canDelete = true

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = when (mode) {
        "w" -> ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_CREATE)
        "wt" -> {
            if (!canTruncate) throw FileNotFoundException("Unknown mode")
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
        }
        else -> ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    /** `DocumentsContract.deleteDocument` comes here. */
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (!canDelete) throw UnsupportedOperationException("Cannot delete")
        file.delete()
        return Bundle()
    }

    override fun getType(uri: Uri): String = "application/zip"

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf("Chosen name.zip")) }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        val Address: Uri get() = Uri.parse("content://documents/document/1")

        /**
         * Robolectric cannot do everything that Android's own stream for reading does, so it gets one here. The
         * stream for writing goes through [openFile], unless [withOutput].
         */
        fun install(withOutput: Boolean = false): FakeDocuments {
            val provider = Robolectric.setupContentProvider(FakeDocuments::class.java, "documents")
            val resolver = shadowOf(ApplicationProvider.getApplicationContext<LittleWardrobesApp>().contentResolver)
            resolver.registerInputStreamSupplier(Address) { provider.file.inputStream() }
            if (withOutput) resolver.registerOutputStreamSupplier(Address) { provider.file.outputStream() }
            return provider
        }
    }
}
