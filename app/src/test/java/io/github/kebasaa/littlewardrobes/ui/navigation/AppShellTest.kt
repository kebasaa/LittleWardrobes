package io.github.kebasaa.littlewardrobes.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.kebasaa.littlewardrobes.BuildConfig
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The shell as the user sees it: bottom bar, overflow menu, About and Settings. */
@RunWith(RobolectricTestRunner::class)
class AppShellTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun text(@StringRes id: Int): String = compose.activity.getString(id)

    /** A bottom bar item (the top bar shows the same label as plain, unclickable text). */
    private fun tab(@StringRes label: Int): SemanticsNodeInteraction =
        compose.onNode(hasText(text(label)) and hasClickAction())

    private fun openFromOverflow(@StringRes item: Int) {
        compose.onNodeWithContentDescription(text(R.string.more_options)).performClick()
        compose.onNodeWithText(text(item)).performClick()
    }

    @Test
    fun bottomBarShowsTheFourMainSectionsWithWardrobeFirst() {
        listOf(R.string.nav_wardrobe, R.string.nav_timeline, R.string.nav_growth, R.string.nav_milestones)
            .forEach { tab(it).assertIsDisplayed() }
        tab(R.string.nav_wardrobe).assertIsSelected()
    }

    @Test
    fun tappingATabSelectsIt() {
        tab(R.string.nav_growth).performClick()

        tab(R.string.nav_growth).assertIsSelected()
        tab(R.string.nav_wardrobe).assertIsNotSelected()
    }

    @Test
    fun overflowMenuListsTheOtherScreens() {
        compose.onNodeWithContentDescription(text(R.string.more_options)).performClick()

        listOf(R.string.menu_storage, R.string.menu_household, R.string.menu_backup, R.string.menu_settings, R.string.menu_about)
            .forEach { compose.onNodeWithText(text(it)).assertIsDisplayed() }
    }

    @Test
    fun aboutShowsVersionAndLicenceAndGoesBack() {
        openFromOverflow(R.string.menu_about)

        compose.onNodeWithText(compose.activity.getString(R.string.about_version, BuildConfig.VERSION_NAME)).assertExists()
        compose.onNodeWithText(text(R.string.about_privacy)).assertExists()
        compose.onNodeWithText(text(R.string.about_license)).assertExists()

        compose.onNodeWithContentDescription(text(R.string.navigate_back)).performClick()
        tab(R.string.nav_wardrobe).assertIsDisplayed()
    }

    @Test
    fun choosingDarkInSettingsIsStored() {
        openFromOverflow(R.string.menu_settings)
        compose.onNode(hasText(text(R.string.theme_system)) and isSelectable()).assertIsSelected()

        compose.onNode(hasText(text(R.string.theme_dark)) and isSelectable()).performClick()

        val store = (compose.activity.application as LittleWardrobesApp).container.appearanceStore
        compose.waitUntil(timeoutMillis = 5_000) {
            runBlocking { store.settings.first().themeMode == ThemeMode.DARK }
        }
        compose.onNode(hasText(text(R.string.theme_dark)) and isSelectable()).assertIsSelected()
        compose.onNode(hasText(text(R.string.theme_system)) and isSelectable()).assertIsNotSelected()
    }
}
