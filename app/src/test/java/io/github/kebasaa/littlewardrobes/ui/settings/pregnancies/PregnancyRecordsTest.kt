package io.github.kebasaa.littlewardrobes.ui.settings.pregnancies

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
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The list of closed and earlier pregnancy records in Settings. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class PregnancyRecordsTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int): String = app.getString(id)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    /** The last record can be reopened, e.g. on another phone, while the list is open. */
    @Test
    fun anEmptyListSaysSo() {
        app.addChild("Anna")
        val id = app.addPregnancy()
        runBlocking { app.container.pregnancies.close(id) }
        compose.launchApp().use {
            compose.waitFor(hasContentDescription(text(R.string.more_options))).performClick()
            compose.waitFor(button(R.string.menu_settings)).performClick()
            compose.waitFor(button(R.string.pregnancy_settings_records)).performScrollTo().performClick()
            compose.waitFor(button(R.string.pregnancy_closed)).assertIsDisplayed()

            runBlocking { app.container.pregnancies.reopen(id) }
            compose.waitFor(hasText(text(R.string.pregnancy_settings_records_none))).assertIsDisplayed()
        }
    }
}
