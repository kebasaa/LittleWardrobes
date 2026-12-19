package io.github.kebasaa.littlewardrobes.ui.common.media

import android.content.Context
import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.ui.theme.LittleWardrobesTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The shared media components, with photos whose files are not on this phone. */
@RunWith(RobolectricTestRunner::class)
class MediaComponentsTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg values: Any): String = context.getString(id, *values)

    private fun show(content: @Composable () -> Unit, check: () -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent { LittleWardrobesTheme(content = content) } }
            check()
        }
    }

    private fun asset(id: String, mimeType: String = "image/jpeg") =
        MediaAssetEntity(id, sha256 = id, mimeType = mimeType, byteSize = 1)

    @Test
    fun aPictureCanComeFromTheCameraOrTheGallery() = show({ MediaPickerButton(onAdded = {}) }) {
        compose.onNodeWithText(text(R.string.media_add_picture)).performClick()

        listOf(R.string.media_take_photo, R.string.media_record_video, R.string.media_choose)
            .forEach { compose.onNodeWithText(text(it)).assertIsDisplayed() }
    }

    @Test
    fun aReportIsNoVideo() = show({ MediaPickerButton(onAdded = {}, role = MediaRole.REPORT) }) {
        compose.onNodeWithText(text(R.string.media_add_report)).performClick()

        compose.onNodeWithText(text(R.string.media_take_photo)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.media_record_video)).assertDoesNotExist()
    }

    @Test
    fun aTapOpensThePictureFullScreen() {
        var removed: GalleryItem? = null
        val items = listOf(GalleryItem(asset("a")), GalleryItem(asset("b"), caption = "First steps"))
        show({ MediaGallery(items, onRemove = { removed = it }) }) {
            val second = text(R.string.media_picture_position, 2, 2)
            compose.onNodeWithContentDescription(text(R.string.media_caption_position, "First steps", second))
                .performClick()

            compose.onNodeWithText(second).assertIsDisplayed()
            compose.onNodeWithText("First steps").assertIsDisplayed()
            // Not saved with a record yet, so it cannot be made the profile picture.
            compose.onNodeWithContentDescription(text(R.string.media_picture_options)).assertDoesNotExist()
            compose.onNodeWithContentDescription(text(R.string.media_remove)).performClick()
            compose.runOnIdle { assertEquals("b", removed?.key) }

            compose.onNodeWithContentDescription(text(R.string.media_close)).performClick()
            compose.onNode(isDialog()).assertDoesNotExist()
        }
    }

    /** Playing needs the codecs of a real phone; this is the way to it, and what it says without the file. */
    @Test
    fun aVideoThatIsNotOnThisPhoneSaysSo() =
        show({ MediaGallery(listOf(GalleryItem(asset("v", "video/mp4")), GalleryItem(asset("a")))) }) {
            val position = text(R.string.media_video_position, 1, 2)
            compose.onNodeWithContentDescription(position).performClick()
            compose.onNodeWithText(position).assertIsDisplayed()
            compose.onNodeWithText(text(R.string.media_not_here)).assertDoesNotExist()

            compose.onNodeWithContentDescription(text(R.string.media_play)).performClick()
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithText(text(R.string.media_not_here)).fetchSemanticsNodes().isNotEmpty()
            }
        }
}
