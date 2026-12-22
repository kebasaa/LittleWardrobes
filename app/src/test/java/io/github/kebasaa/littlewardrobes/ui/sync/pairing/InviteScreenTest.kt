package io.github.kebasaa.littlewardrobes.ui.sync.pairing

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.sync.pairing.LanAddressSource
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import java.net.InetAddress
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** "Add a phone": the code, and what happens without Wi-Fi. Pairing itself is in `PairingTest` and `JoinScreenTest`. */
@RunWith(RobolectricTestRunner::class)
class InviteScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    /** Opens the screen through the Household screen, with [addresses] as this phone's in the Wi-Fi. */
    private fun start(addresses: List<InetAddress>, test: () -> Unit) {
        app.container.pairing.lanAddresses = LanAddressSource { addresses }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitFor(hasContentDescription(text(R.string.more_options))).performClick()
            compose.waitFor(button(R.string.menu_household)).performClick()
            compose.waitFor(button(R.string.sync_invite_button)).performScrollTo().performClick()
            compose.waitFor(button(R.string.sync_role_full)).performClick()
            test()
        }
    }

    @Test
    fun aCodeIsShownUntilItIsCancelled() = start(listOf(InetAddress.getByName("127.0.0.1"))) {
        compose.waitFor(hasContentDescription(text(R.string.sync_invite_qr_description)))
        compose.waitFor(hasText(text(R.string.sync_invite_valid_for, ""), substring = true))
        compose.waitFor(hasText(text(R.string.sync_invite_private)))

        compose.waitFor(button(R.string.sync_cancel)).performScrollTo().performClick()

        compose.waitFor(button(R.string.sync_invite_button))
    }

    @Test
    fun withoutWifiThereIsNoCode() = start(emptyList()) {
        compose.waitFor(hasText(text(R.string.sync_no_wifi)))
        compose.waitFor(button(R.string.sync_try_again)).performClick()

        compose.waitFor(hasText(text(R.string.sync_no_wifi)))
        compose.onNode(hasContentDescription(text(R.string.sync_invite_qr_description))).assertDoesNotExist()
    }
}
