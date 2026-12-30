package io.github.kebasaa.littlewardrobes.ui.support

import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.BuildConfig
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** "Support this app": the ways to it and back, and the pages its buttons open. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class SupportScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    /** Only on the screen itself: its title is also the name of the menu entry and of the button in About. */
    private val content: SemanticsMatcher get() = hasText(text(R.string.support_voluntary))

    private fun openFromMenu(@StringRes item: Int) {
        compose.waitFor(hasContentDescription(text(R.string.more_options))).performClick()
        compose.waitFor(button(item)).performClick()
    }

    private fun goBack() {
        compose.waitFor(hasContentDescription(text(R.string.navigate_back))).performClick()
        waitUntilGone(content)
    }

    private fun waitUntilGone(matcher: SemanticsMatcher) {
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun theMenuOfTheStartScreenOpensItAndBackReturns() {
        app.addChild("Anna")
        app.addChild("Ben")
        compose.launchApp().use {
            compose.waitFor(hasText("Ben") and hasClickAction())
            openFromMenu(R.string.menu_support)
            compose.waitFor(content).assertIsDisplayed()

            goBack()
            compose.waitFor(hasText("Ben") and hasClickAction())
        }
    }

    @Test
    fun theMenuOfATabOpensItAndBackReturns() {
        app.addChild("Anna")
        compose.launchApp().use {
            openFromMenu(R.string.menu_support)
            compose.waitFor(content).assertIsDisplayed()

            goBack()
            compose.waitForWardrobe().assertIsDisplayed()
        }
    }

    @Test
    fun theButtonInAboutOpensItAndBackReturnsToAbout() {
        val version = hasText(text(R.string.about_version, BuildConfig.VERSION_NAME))
        app.addChild("Anna")
        compose.launchApp().use {
            openFromMenu(R.string.menu_about)
            compose.waitFor(version)
            // The menu has an entry of the same name as the button.
            waitUntilGone(button(R.string.menu_settings))
            compose.waitFor(button(R.string.menu_support)).performScrollTo().performClick()
            compose.waitFor(content).assertIsDisplayed()

            goBack()
            compose.waitFor(version)
        }
    }

    @Test
    fun eachButtonOpensItsOwnPage() {
        app.addChild("Anna")
        compose.launchApp().use {
            openFromMenu(R.string.menu_support)
            compose.waitFor(content)
            val pages = listOf(
                R.string.support_github_sponsors to "https://github.com/sponsors/kebasaa",
                R.string.support_buy_me_a_coffee to "https://buymeacoffee.com/kebasaa",
                R.string.support_paypal to "https://paypal.me/kebasaa",
            )
            pages.forEach { (label, url) ->
                shadowOf(app).clearNextStartedActivities()
                compose.waitFor(button(label)).performScrollTo().performClick()
                compose.waitForIdle()
                val started: Intent? = shadowOf(app).nextStartedActivity
                assertNotNull("Nothing opened for $url", started)
                assertEquals(Intent.ACTION_VIEW, started?.action)
                assertEquals(url, started?.dataString)
                assertNull(shadowOf(app).nextStartedActivity)
            }
        }
    }

    @Test
    fun withoutABrowserAButtonDoesNothing() {
        app.addChild("Anna")
        compose.launchApp().use {
            openFromMenu(R.string.menu_support)
            compose.waitFor(content)
            // Robolectric then reports a missing app as Android does, and there is no browser.
            shadowOf(app).checkActivities(true)
            shadowOf(app).clearNextStartedActivities()
            compose.waitFor(button(R.string.support_paypal)).performScrollTo().performClick()
            compose.waitFor(content)
            assertNull(shadowOf(app).nextStartedActivity)
        }
    }
}
