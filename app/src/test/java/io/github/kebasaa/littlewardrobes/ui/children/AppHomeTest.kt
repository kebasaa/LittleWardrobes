package io.github.kebasaa.littlewardrobes.ui.children

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The start of the app without a child, with one and with several, and what follows from there. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class AppHomeTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun button(@StringRes id: Int): SemanticsMatcher = hasText(text(id)) and hasClickAction()

    private fun avatarOf(label: String): SemanticsMatcher =
        hasContentDescription(text(R.string.child_switcher_description, label))

    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodes(matcher).fetchSemanticsNodes().size)
    }

    private fun start(test: (ActivityScenario<MainActivity>) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use(test)
    }

    @Test
    fun withoutAChildTheWelcomeLeadsToCreatingOne() = start {
        compose.waitFor(hasText(text(R.string.children_welcome_title))).assertIsDisplayed()
        assertNotShown(button(R.string.nav_wardrobe))

        // Neither a name nor a photo, a weight or a length: only the date of birth and the gender.
        compose.onNode(button(R.string.children_add)).performClick()
        compose.waitFor(button(R.string.child_form_birth_date)).performClick()
        compose.waitFor(hasText("Today, ", substring = true)).performClick()
        compose.onNode(button(R.string.child_form_ok)).performClick()
        compose.waitFor(hasText(text(R.string.child_label_girl)) and isSelectable()).performScrollTo().performClick()
        compose.onNode(button(R.string.child_form_save)).performScrollTo().performClick()

        compose.waitForWardrobe().assertIsSelected()
        compose.waitFor(avatarOf("Girl, born today")).assertIsDisplayed()
        val child = runBlocking { app.container.children.children.first() }.single()
        assertNull(child.name)
        assertNull(child.photoAssetId)
        assertNull(child.birthWeightG)
        assertNull(child.birthLengthCm)
        assertEquals(LocalDate.now(), child.birthDate)
    }

    @Test
    fun theFormSaysWhatIsMissing() = start {
        compose.waitFor(button(R.string.children_add)).performClick()
        compose.waitFor(button(R.string.child_form_save)).performScrollTo().performClick()

        compose.waitFor(hasText(text(R.string.child_form_birth_date_missing)))
        compose.waitFor(hasText(text(R.string.child_form_gender_missing)))
        assertEquals(0, runBlocking { app.container.children.children.first() }.size)
    }

    @Test
    fun unsavedInputSurvivesARotation() = start { scenario ->
        compose.waitFor(button(R.string.children_add)).performClick()
        compose.waitFor(button(R.string.child_form_more)).performScrollTo().performClick()
        compose.waitFor(hasText(text(R.string.child_form_name)) and hasSetTextAction())
            .performScrollTo()
            .performTextInput("Anna")
        compose.onNode(hasText(text(R.string.child_label_girl)) and isSelectable()).performScrollTo().performClick()

        scenario.recreate()

        compose.waitFor(hasSetTextAction() and hasText("Anna"))
        compose.onNode(hasText(text(R.string.child_label_girl)) and isSelectable()).assertIsSelected()
    }

    @Test
    fun oneChildOpensTheWardrobe() {
        app.addChild("Anna")
        start {
            compose.waitForWardrobe().assertIsSelected()
            compose.onNode(avatarOf("Anna")).assertIsDisplayed()
            assertNotShown(hasText(text(R.string.children_welcome_title)))
        }
    }

    @Test
    fun severalChildrenOpenTheSelection() {
        app.addChild("Anna")
        val ben = app.addChild("Ben")
        // Also if one of them was open the last time.
        runBlocking { app.container.profiles.select(ProfileKey(ProfileKind.CHILD, ben.id)) }
        start {
            compose.waitFor(hasText(text(R.string.children_select_title))).assertIsDisplayed()
            assertNotShown(button(R.string.nav_wardrobe))

            compose.onNode(hasText("Anna") and hasClickAction()).performClick()

            compose.waitForWardrobe().assertIsSelected()
            compose.waitFor(avatarOf("Anna")).assertIsDisplayed()
        }
    }

    @Test
    fun theSwitcherChangesTheChildAndStaysOnTheSection() {
        app.addChild("Anna")
        app.addChild("Ben")
        start {
            compose.waitFor(hasText("Anna") and hasClickAction()).performClick()
            compose.waitForWardrobe()
            compose.onNode(button(R.string.nav_growth)).performClick()

            compose.waitFor(avatarOf("Anna")).performClick()
            compose.waitFor(hasText("Anna") and isSelectable()).assertIsSelected()
            compose.onNode(hasText("Ben") and isSelectable()).performClick()

            compose.waitFor(avatarOf("Ben")).assertIsDisplayed()
            compose.onNode(button(R.string.nav_growth)).assertIsSelected()
        }
    }

    /** PREG-01: nothing has to be filled in, and the app is then at home on the pregnancy (B11). */
    @Test
    fun theWelcomeLeadsToAPregnancyToo() = start {
        compose.waitFor(button(R.string.pregnancy_add)).performScrollTo().performClick()
        compose.waitFor(button(R.string.pregnancy_save)).performScrollTo().performClick()

        compose.waitFor(hasText(text(R.string.pregnancy_empty_title))).assertIsDisplayed()
        compose.waitFor(avatarOf("Baby")).assertIsDisplayed()
        assertNotShown(button(R.string.nav_wardrobe))
    }

    @Test
    fun oneOngoingPregnancyOpensItsPage() {
        app.addPregnancy()
        start {
            compose.waitFor(hasText(text(R.string.pregnancy_empty_title))).assertIsDisplayed()
            compose.onNode(avatarOf("Baby")).assertIsDisplayed()
            assertNotShown(button(R.string.nav_wardrobe))
        }
    }

    @Test
    fun aChildAndAPregnancyOpenTheSelection() {
        app.addChild("Anna")
        app.addPregnancy(PregnancyDetails(babyCount = 2))
        start {
            compose.waitFor(hasText(text(R.string.pregnancy_select_title))).assertIsDisplayed()
            compose.onNode(hasText("Anna") and hasClickAction()).assertIsDisplayed()

            compose.onNode(hasText("Baby 1 and Baby 2") and hasClickAction()).performClick()

            compose.waitFor(avatarOf("Baby 1 and Baby 2")).assertIsDisplayed()
            compose.onNode(hasText(text(R.string.pregnancy_empty_title))).assertIsDisplayed()
        }
    }

    /** With one child the selection is never shown, so this is the only way to a second profile. */
    @Test
    fun aFamilyWithOneChildAddsAPregnancyInTheSwitcher() {
        app.addChild("Anna")
        start {
            compose.waitForWardrobe()
            compose.waitFor(avatarOf("Anna")).performClick()
            compose.waitFor(button(R.string.pregnancy_add)).performClick()
            compose.waitFor(button(R.string.pregnancy_save)).performScrollTo().performClick()

            compose.waitFor(hasText(text(R.string.pregnancy_empty_title))).assertIsDisplayed()
            compose.waitFor(avatarOf("Baby")).assertIsDisplayed()
        }
    }

    /** Growth and the other sections belong to a child, so a pregnancy leaves them. */
    @Test
    fun theSwitcherLeadsFromAChildToAPregnancyAndBack() {
        app.addChild("Anna")
        app.addPregnancy()
        start {
            compose.waitFor(hasText("Anna") and hasClickAction()).performClick()
            compose.waitForWardrobe()
            compose.onNode(button(R.string.nav_growth)).performClick()

            compose.waitFor(avatarOf("Anna")).performClick()
            compose.waitFor(hasText("Baby") and isSelectable()).performClick()
            compose.waitFor(hasText(text(R.string.pregnancy_empty_title))).assertIsDisplayed()
            assertNotShown(button(R.string.nav_growth))

            compose.waitFor(avatarOf("Baby")).performClick()
            compose.waitFor(hasText("Anna") and isSelectable()).performClick()
            compose.waitForWardrobe().assertIsSelected()
            compose.waitFor(avatarOf("Anna")).assertIsDisplayed()
        }
    }

    /** E.g. the other parent archives the child, and the sync brings the change. */
    @Test
    fun ifTheCurrentChildDisappearsTheStartScreensTakeOver() {
        val anna = app.addChild("Anna")
        start {
            compose.waitForWardrobe()
            runBlocking { app.container.children.archive(anna.id) }
            compose.waitFor(hasText(text(R.string.children_welcome_title)))
            compose.waitFor(button(R.string.children_manage)).assertIsDisplayed()

            runBlocking { app.container.children.unarchive(anna.id) }
            compose.waitForWardrobe()
        }
    }

    @Test
    fun aChildCanBeArchivedAndRestored() {
        app.addChild("Anna")
        start {
            compose.waitForWardrobe()
            compose.waitFor(avatarOf("Anna")).performClick()
            compose.waitFor(button(R.string.children_manage)).performClick()
            compose.waitFor(hasText("Anna") and hasClickAction()).performClick()
            compose.waitFor(button(R.string.child_archive)).performScrollTo().performClick()
            compose.waitFor(button(R.string.child_archive_confirm)).performClick()

            val restore = hasContentDescription(text(R.string.children_restore_description, "Anna"))
            compose.waitFor(restore).performClick()
            compose.waitFor(hasText("Anna") and hasClickAction()).assertIsDisplayed()
            assertNotShown(restore)
        }
    }
}
