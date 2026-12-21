package io.github.kebasaa.littlewardrobes.ui.common.media

import android.Manifest
import android.content.pm.PackageManager
import android.provider.MediaStore
import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.theme.LittleWardrobesTheme
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * The CAMERA permission: declared for scanning the pairing code, so Android also wants it before the system camera
 * takes a picture for the app. The camera itself is never opened here: `MediaStore.captureUri` may be used by one
 * test per process only (see `MediaStoreTest`).
 */
@RunWith(RobolectricTestRunner::class)
class CameraAccessTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()
    private var opened = 0

    private fun text(@StringRes id: Int): String = app.getString(id)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun show(content: @Composable () -> Unit, test: (ActivityScenario<MainActivity>) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent { LittleWardrobesTheme(content = content) } }
            test(scenario)
        }
    }

    @Composable
    private fun Camera() {
        val access = rememberCameraAccess(onGranted = { opened++ })
        Column {
            Button(onClick = access.request) { Text(OPEN) }
            if (access.isGranted) Text(GRANTED)
            if (access.wasRefused) CameraRefusedHint()
        }
    }

    /** Answers the permission request that the activity made last; null if it made none. */
    private fun ActivityScenario<MainActivity>.answer(granted: Boolean): Array<String>? {
        compose.waitForIdle()
        var requested: Array<String>? = null
        onActivity { activity ->
            val request = shadowOf(activity).lastRequestedPermission ?: return@onActivity
            requested = request.requestedPermissions
            if (granted) shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
            val result = if (granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
            @Suppress("DEPRECATION")
            activity.onRequestPermissionsResult(request.requestCode, request.requestedPermissions, intArrayOf(result))
        }
        compose.waitForIdle()
        return requested
    }

    @Test
    fun aGrantedPermissionOpensAtOnce() {
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        show({ Camera() }) { scenario ->
            compose.waitFor(hasText(GRANTED))
            compose.onNodeWithText(OPEN).performClick()
            compose.waitForIdle()

            assertEquals(1, opened)
            scenario.onActivity { assertNull(shadowOf(it).lastRequestedPermission) }
        }
    }

    @Test
    fun thePermissionIsAskedForFirst() = show({ Camera() }) { scenario ->
        compose.onNodeWithText(OPEN).performClick()
        assertEquals(0, opened)

        assertArrayEquals(arrayOf(Manifest.permission.CAMERA), scenario.answer(granted = true))

        assertEquals(1, opened)
        compose.waitFor(hasText(GRANTED))
        compose.onNodeWithText(text(R.string.camera_permission_refused)).assertDoesNotExist()
    }

    @Test
    fun aRefusalIsExplained() = show({ Camera() }) { scenario ->
        compose.onNodeWithText(OPEN).performClick()

        assertArrayEquals(arrayOf(Manifest.permission.CAMERA), scenario.answer(granted = false))

        assertEquals(0, opened)
        compose.waitFor(hasText(text(R.string.camera_permission_refused)))
        compose.waitFor(button(R.string.camera_permission_settings))
    }

    @Test
    fun takingAPhotoAsksForTheCamera() = show({ MediaPickerButton(onAdded = {}) }) { scenario ->
        compose.onNodeWithText(text(R.string.media_add_picture)).performClick()
        compose.waitFor(hasText(text(R.string.media_take_photo))).performClick()

        // Refused, so the camera does not open.
        assertArrayEquals(arrayOf(Manifest.permission.CAMERA), scenario.answer(granted = false))

        scenario.onActivity {
            assertNotEquals(MediaStore.ACTION_IMAGE_CAPTURE, shadowOf(it).nextStartedActivityForResult?.intent?.action)
        }
        compose.waitFor(hasText(text(R.string.camera_permission_refused)))
    }

    private companion object {
        const val OPEN = "Open the camera"
        const val GRANTED = "Camera allowed"
    }
}
