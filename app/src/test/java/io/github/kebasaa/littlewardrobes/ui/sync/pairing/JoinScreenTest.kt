package io.github.kebasaa.littlewardrobes.ui.sync.pairing

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.merge.SyncPhones
import io.github.kebasaa.littlewardrobes.data.sync.pairing.PairingCode
import io.github.kebasaa.littlewardrobes.data.sync.pairing.PairingPhone
import io.github.kebasaa.littlewardrobes.data.sync.pairing.PairingResult
import io.github.kebasaa.littlewardrobes.data.sync.pairing.pairingPhone
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.theme.LittleWardrobesTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * "Join a household" with a scanner that the test controls (there is no camera under Robolectric), against
 * another phone that shows its code on the loopback address.
 */
@RunWith(RobolectricTestRunner::class)
class JoinScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    @get:Rule
    val phones = SyncPhones()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()
    private val scanner = FakeScanner()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun grantCamera() = shadowOf(app).grantPermissions(Manifest.permission.CAMERA)

    private fun show(test: (ActivityScenario<MainActivity>) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                it.setContent {
                    CompositionLocalProvider(LocalQrScanner provides scanner) {
                        LittleWardrobesTheme { JoinScreen(onBack = {}, onExport = {}) }
                    }
                }
            }
            compose.waitFor(hasText(text(R.string.sync_join_instructions)))
            test(scenario)
        }
    }

    private fun scan(text: String) {
        compose.waitFor(hasText(VIEWFINDER))
        compose.runOnIdle { scanner.scan(text) }
    }

    /** [inviter] shows a code and waits for a phone. */
    private class Shown(val code: PairingCode, val result: Deferred<PairingResult>)

    private fun showCode(inviter: PairingPhone): Shown = runBlocking {
        val invitation = inviter.pairing.invite()
        Shown(invitation.code, CoroutineScope(Dispatchers.IO).async { invitation.awaitJoiner() })
    }

    private fun Shown.await(): PairingResult = runBlocking { withTimeout(TIMEOUT_MILLIS) { result.await() } }

    @Test
    fun aNewPhoneJoinsTheHousehold() {
        grantCamera()
        val anna = phones.pairingPhone("Anna's phone")
        val shown = showCode(anna)
        show {
            scan(shown.code.text())

            compose.waitFor(hasText(text(R.string.sync_paired_with, "Anna's phone")))
            val hosted = shown.await()
            assertEquals(app.container.localDevice.id(), (hosted as PairingResult.Paired).device.id)
            runBlocking {
                assertEquals(listOf(anna.id), app.container.peers.trusted.first().map { it.id })
                assertEquals(anna.household()?.id, app.container.database.householdDao().findCurrent()?.id)
                assertNotNull(anna.device(app.container.localDevice.id()))
            }
        }
    }

    @Test
    fun aPhoneWithRecordsAsksFirstAndKeepsThem() {
        grantCamera()
        val mia = app.addChild("Mia")
        val anna = phones.pairingPhone("Anna's phone")
        val shown = showCode(anna)
        show {
            scan(shown.code.text())

            compose.waitFor(hasText(text(R.string.sync_join_confirm_title)))
            compose.waitFor(button(R.string.sync_join_confirm)).performClick()

            compose.waitFor(hasText(text(R.string.sync_paired_with, "Anna's phone")))
            assertTrue(shown.await() is PairingResult.Paired)
            runBlocking {
                assertNotNull(app.container.database.childDao().findById(mia.id))
                assertEquals(anna.household()?.id, app.container.database.householdDao().findCurrent()?.id)
            }
        }
    }

    @Test
    fun otherCodesAreNotJoined() {
        grantCamera()
        show {
            scan("https://example.org/")
            compose.waitFor(hasText(text(R.string.sync_join_other_code)))

            scan("littlewardrobes:pair?v=99&h=x")
            compose.waitFor(hasText(text(R.string.sync_problem_version)))
            compose.waitFor(button(R.string.sync_scan_again)).performClick()
            compose.waitFor(hasText(VIEWFINDER))
        }
    }

    @Test
    fun theCameraIsAskedForAndCanBeRefused() = show { scenario ->
        compose.waitForIdle()
        scenario.onActivity { activity ->
            val request = checkNotNull(shadowOf(activity).lastRequestedPermission)
            assertArrayEquals(arrayOf(Manifest.permission.CAMERA), request.requestedPermissions)
            @Suppress("DEPRECATION")
            activity.onRequestPermissionsResult(
                request.requestCode,
                request.requestedPermissions,
                intArrayOf(PackageManager.PERMISSION_DENIED),
            )
        }

        compose.waitFor(hasText(text(R.string.camera_permission_refused)))
        compose.waitFor(button(R.string.camera_permission_settings))
        compose.waitFor(button(R.string.camera_permission_ask))
        compose.onNode(hasText(VIEWFINDER)).assertDoesNotExist()
    }

    /** Hands the codes of the test to the screen. */
    private class FakeScanner : QrScanner {
        var scan: (String) -> Unit = {}

        @Composable
        override fun Viewfinder(onScanned: (String) -> Unit, onUnavailable: () -> Unit, modifier: Modifier) {
            SideEffect { scan = onScanned }
            Text(VIEWFINDER, modifier)
        }
    }

    private companion object {
        const val VIEWFINDER = "Viewfinder of the test"
        const val TIMEOUT_MILLIS = 10_000L
    }
}
