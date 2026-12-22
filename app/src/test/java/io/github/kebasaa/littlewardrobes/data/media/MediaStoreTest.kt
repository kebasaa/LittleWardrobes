package io.github.kebasaa.littlewardrobes.data.media

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.OpenableColumns
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate
import java.util.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/** Importing, finding and cleaning up photos and videos (work_plan.md B4). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // The real BitmapFactory, which does not recognise these files.
class MediaStoreTest {
    @get:Rule
    val phone = AppDatabaseRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val assets get() = phone.db.mediaAssetDao()
    private val root: File get() = folder.root

    private lateinit var store: MediaStore

    @Before
    fun setUp() {
        // The time of real files, whose dates the cleanup compares with this clock.
        phone.wall.now = System.currentTimeMillis()
        store = newStore()
    }

    /** A second one on the same files is an app restart. */
    private fun newStore(root: File = this.root) =
        MediaStore(context, MediaFiles(root, phone.wall), assets, phone.tables, phone.writer, phone.wall)

    private suspend fun importing(content: ByteArray, name: String? = "photo.jpg", type: String? = "image/jpeg") =
        store.importFrom(type, name) { ByteArrayInputStream(content) }

    private suspend fun importing(content: String) = importing(content.toByteArray())

    private fun passDays(days: Int) {
        phone.wall.now += days * DAY
    }

    private fun filesOnDisk(): List<File> = root.walk().filter { it.isFile }.toList()

    private suspend fun isLive(asset: MediaAssetEntity): Boolean =
        checkNotNull(assets.findById(asset.id)).sync.deletedAt == null

    // Importing

    @Test
    fun aFileIsStoredByteForByteUnderItsHash() = runTest {
        val asset = importing("abc")

        assertEquals(SHA256_OF_ABC, asset.sha256)
        assertEquals(FixedIds.mediaAsset(SHA256_OF_ABC), asset.id)
        assertEquals("image/jpeg", asset.mimeType)
        assertEquals("photo.jpg", asset.originalFileName)
        assertEquals(3L, asset.byteSize)
        assertNull(asset.takenAt)
        assertEquals(asset, assets.findById(asset.id))

        val file = checkNotNull(store.fileOf(asset))
        assertEquals("$SHA256_OF_ABC.jpg", file.name)
        assertTrue(file.parentFile!!.name.matches(Regex("[0-9]{4}")))
        assertEquals("abc", file.readText())
        assertEquals(listOf(file), filesOnDisk())
    }

    @Test
    fun aFileLargerThanTheBufferIsCopiedWhole() = runTest {
        val content = ByteArray(300_001).also { Random(1).nextBytes(it) }
        val asset = importing(content, type = "video/mp4")

        assertEquals(content.size.toLong(), asset.byteSize)
        assertTrue(asset.isVideo)
        assertArrayEquals(content, checkNotNull(store.fileOf(asset)).readBytes())
    }

    @Test
    fun theSameContentIsStoredOnce() = runTest {
        val first = importing("abc".toByteArray(), name = "first.jpg")
        passDays(400) // Another year folder.
        val second = importing("abc".toByteArray(), name = "second.jpg")

        assertEquals(first, second)
        assertEquals(1, assets.findAll().size)
        assertEquals(1, filesOnDisk().size)

        importing("other")
        assertEquals(2, filesOnDisk().size)
    }

    /** After a sync, the row can be older than the file and come from a phone with another year. */
    @Test
    fun aFileIsFoundInAnyYear() = runTest {
        val asset = importing("abc")
        val file = checkNotNull(store.fileOf(asset))
        val elsewhere = File(root, "2019/${asset.sha256}.jpeg")
        elsewhere.parentFile!!.mkdirs()
        assertTrue(file.renameTo(elsewhere))

        assertEquals(elsewhere, store.fileOf(asset))
        assertEquals(elsewhere, newStore().fileOf(asset))

        assertTrue(elsewhere.delete())
        assertNull(store.fileOf(asset))
    }

    @Test
    fun aFailedImportLeavesNothing() = runTest {
        assertFails<IOException> {
            store.importFrom("image/jpeg", "photo.jpg") { FailingStream() }
        }
        assertFails<UnsupportedMediaException> { importing("a letter".toByteArray(), "letter.txt", "text/plain") }
        assertFails<IOException> { importing("") }

        assertEquals(emptyList<File>(), filesOnDisk())
        assertEquals(emptyList<MediaAssetEntity>(), assets.findAll())
    }

    @Test
    fun aPickedFileKeepsItsNameAndType() = runTest {
        Robolectric.setupContentProvider(FakeGallery::class.java, "gallery")
        val uri = Uri.parse("content://gallery/7")
        shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { "abc".byteInputStream() }

        val asset = store.importFrom(uri)

        assertEquals("image/webp", asset.mimeType)
        assertEquals("IMG_7.webp", asset.originalFileName)
        assertEquals("$SHA256_OF_ABC.webp", store.fileOf(asset)?.name)
    }

    // The camera

    @Test
    fun aCaptureSurvivesARestart() = runTest {
        val capture = store.newCapture(video = true)
        MediaFiles(root).captureFile(capture).writeText("abc")

        val asset = newStore().importCapture(capture)

        assertEquals("video/mp4", asset.mimeType)
        assertEquals(SHA256_OF_ABC, asset.sha256)
        assertEquals(listOf(store.fileOf(asset)), filesOnDisk())
    }

    @Test
    fun aCaptureWithoutAPhotoIsNotAdded() = runTest {
        val capture = store.newCapture(video = false)
        assertFails<IOException> { store.importCapture(capture) }
        assertEquals(emptyList<MediaAssetEntity>(), assets.findAll())
    }

    /**
     * The provider in the manifest, file_paths.xml and MediaFiles have to agree. Only one test may
     * ask for an address: FileProvider remembers the files directory of the first one, and
     * Robolectric gives each test a new one.
     */
    @Test
    fun theCameraGetsAnAddressForItsFile() {
        val inFilesDir = newStore(root = File(context.filesDir, "media"))
        val capture = inFilesDir.newCapture(video = false)

        assertEquals(
            Uri.parse("content://${context.packageName}.files/capture/$capture"),
            inFilesDir.captureUri(capture),
        )
    }

    // Records

    @Test
    fun mediaAreAttachedAndDetached() = runTest {
        val picture = importing("abc")
        val report = importing("report")
        val link = store.attach(picture.id, Tables.MEASUREMENT, "m", caption = "Standing", sortOrder = 1)
        store.attach(report.id, Tables.MEASUREMENT, "m", MediaRole.REPORT, sortOrder = 2)

        val links = phone.db.mediaLinkDao()
        val attached = links.observeByOwner(Tables.MEASUREMENT, "m").first()
        assertEquals(listOf(picture, report), attached.map { it.asset })
        assertEquals(listOf(MediaRole.PICTURE, MediaRole.REPORT), attached.map { it.role })
        assertEquals("Standing", attached.first().caption)

        assertTrue(store.detach(link.id))
        assertEquals(listOf(report), links.observeByOwner(Tables.MEASUREMENT, "m").first().map { it.asset })
        assertNotNull(store.fileOf(picture))

        // As when the removal of a record is undone.
        assertEquals(link.id, phone.writer.restore(phone.tables.mediaLinks, link.id)?.id)
        assertEquals(2, links.observeByOwner(Tables.MEASUREMENT, "m").first().size)
    }

    // The cleanup

    @Test
    fun onlyUnusedMediaAreDeleted() = runTest {
        val unused = importing("unused")
        val detachedLongAgo = importing("detached long ago")
        val linked = importing("linked")
        val detachedRecently = importing("detached recently")
        val chosen = importing("chosen")
        store.attach(linked.id, Tables.TIMELINE_EVENT, "event")
        store.detach(store.attach(detachedLongAgo.id, Tables.TIMELINE_EVENT, "event").id)
        val link = store.attach(detachedRecently.id, Tables.TIMELINE_EVENT, "event")
        phone.writer.add(
            phone.tables.children,
            ChildEntity("child", birthDate = LocalDate.of(2026, 1, 10), photoAssetId = chosen.id),
        )
        passDays(25)
        store.detach(link.id)
        assertEquals(0, store.deleteUnused())
        assertEquals(5, filesOnDisk().size)

        passDays(6)
        val new = importing("new")
        assertEquals(2, store.deleteUnused())

        for (gone in listOf(unused, detachedLongAgo)) {
            assertNull(store.fileOf(gone))
            assertFalse(isLive(gone))
        }
        for (kept in listOf(linked, detachedRecently, chosen, new)) {
            assertNotNull(store.fileOf(kept))
            assertTrue(isLive(kept))
        }
        assertEquals(4, filesOnDisk().size)

        passDays(365)
        assertEquals(2, store.deleteUnused())
        assertNotNull(store.fileOf(linked))
        assertNotNull(store.fileOf(chosen))
    }

    /** The row is old and has no link yet, but a form not saved yet shows the photo. */
    @Test
    fun aPhotoAddedAgainIsKeptLikeANewOne() = runTest {
        val asset = importing("abc")
        passDays(40)
        assertEquals(asset, importing("abc"))

        assertEquals(0, store.deleteUnused())
        assertNotNull(store.fileOf(asset))
        assertTrue(isLive(asset))

        passDays(31)
        assertEquals(1, store.deleteUnused())
        assertEquals(emptyList<File>(), filesOnDisk())
    }

    @Test
    fun aPhotoDeletedByTheCleanupCanBeAddedAgain() = runTest {
        val asset = importing("abc")
        passDays(31)
        assertEquals(1, store.deleteUnused())

        assertEquals(asset.id, importing("abc").id)
        assertTrue(isLive(asset))
        assertEquals("abc", store.fileOf(asset)?.readText())
    }

    /** Another phone may have the file, and links that have not been synced to this one yet. */
    @Test
    fun aRowWithoutItsFileIsLeftAlone() = runTest {
        val asset = importing("abc")
        assertTrue(checkNotNull(store.fileOf(asset)).delete())
        passDays(31)

        assertEquals(0, store.deleteUnused())
        assertTrue(isLive(asset))
    }

    /** The cleanup runs in the middle of an import, of a photo whose old copy is due for removal. */
    @Test
    fun aRunningImportIsNotTouched() = runTest {
        // The file being written has the real date, so the old one is added in the past.
        passDays(-40)
        importing("abc")
        passDays(40)
        var cleaned: Int? = null
        val cleaningUp = object : ByteArrayInputStream("abc".toByteArray()) {
            override fun read(target: ByteArray, offset: Int, length: Int): Int {
                if (cleaned == null) cleaned = runBlocking { store.deleteUnused() }
                return super.read(target, offset, length)
            }
        }

        val asset = store.importFrom("image/jpeg", "photo.jpg") { cleaningUp }

        assertEquals(1, cleaned)
        assertEquals("abc", store.fileOf(asset)?.readText())
        assertTrue(isLive(asset))
    }

    @Test
    fun abandonedFilesAreDeletedAfterADay() = runTest {
        val files = MediaFiles(root, phone.wall)
        val fresh = files.newTemporary()
        val abandoned = files.newTemporary().apply { setLastModified(phone.wall.now - 2 * DAY) }
        val captured = files.captureFile(files.newCapture(video = false)).apply {
            writeText("abc")
            setLastModified(phone.wall.now - 2 * DAY)
        }

        store.deleteUnused()

        assertTrue(fresh.exists())
        assertFalse(abandoned.exists())
        assertFalse(captured.exists())
    }

    private suspend inline fun <reified E : Exception> assertFails(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            assertTrue("$e", e is E)
            return
        }
        fail("Expected ${E::class.java.simpleName}")
    }

    /** Breaks off after some bytes, like a photo in the cloud when the connection is lost. */
    private class FailingStream : InputStream() {
        private var left = 100

        override fun read(): Int = if (left-- > 0) 1 else throw IOException("Connection lost")

        override fun read(target: ByteArray, offset: Int, length: Int): Int {
            target[offset] = read().toByte()
            return 1
        }
    }

    /** The app behind the picker's addresses, as far as name and type go. */
    class FakeGallery : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun getType(uri: Uri): String = "image/webp"

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply {
            addRow(arrayOf("IMG_${uri.lastPathSegment}.webp"))
        }

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }

    private companion object {
        const val DAY = 24 * 60 * 60 * 1_000L
        const val SHA256_OF_ABC = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    }
}
