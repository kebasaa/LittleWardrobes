package io.github.kebasaa.littlewardrobes.data.backup.export

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The file that the user chose with Android's file picker. */
@RunWith(RobolectricTestRunner::class)
class DocumentTargetTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun newTarget() = DocumentTarget(context, FakeDocuments.Address)

    @Test
    fun itIsWrittenReadAndDeleted() {
        val documents = FakeDocuments.install()
        val target = newTarget()
        documents.file.writeText("A longer text that was there before")

        target.openOutput().use { it.write("export".toByteArray()) }

        assertEquals("export", documents.file.readText())
        assertEquals("export", target.openInput().use { it.readBytes() }.decodeToString())
        assertEquals("Chosen name.zip", target.fileName())
        assertTrue(target.delete())
        assertFalse(documents.file.exists())
    }

    @Test
    fun anAppThatDoesNotKnowHowToEmptyAFileStillTakesIt() {
        val documents = FakeDocuments.install()
        documents.canTruncate = false

        newTarget().openOutput().use { it.write("export".toByteArray()) }

        assertEquals("export", documents.file.readText())
    }

    @Test
    fun itSaysIfTheFileCannotBeDeleted() {
        FakeDocuments.install().canDelete = false
        assertFalse(newTarget().delete())
    }

    /** The drive was taken out, for example. */
    @Test
    fun aPlaceThatIsGoneIsAnErrorAndNoCrash() {
        val target = DocumentTarget(context, Uri.parse("content://gone/1"))

        assertThrows(IOException::class.java) { target.openOutput() }
        assertNull(target.fileName())
    }
}
