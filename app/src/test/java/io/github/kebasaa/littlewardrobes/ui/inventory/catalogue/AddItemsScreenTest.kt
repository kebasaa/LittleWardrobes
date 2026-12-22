package io.github.kebasaa.littlewardrobes.ui.inventory.catalogue

import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.repo.InventoryPlace
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.inventory.recordSize
import io.github.kebasaa.littlewardrobes.ui.theme.LittleWardrobesTheme
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val SLEEPSUIT = "Sleepsuit (footed)"
private const val BODYSUIT = "Bodysuit (short-sleeved)"

/** Choosing items from the catalogue as the parents do it, from the wardrobe and back. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class AddItemsScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun item(name: String): SemanticsMatcher = hasText(name) and isToggleable()

    /** Scrolls the list to the item and returns it. */
    private fun scrollTo(name: String): SemanticsNodeInteraction {
        compose.waitForIdle()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(item(name))
        return compose.onNode(item(name))
    }

    private fun addAnna(): String = app.addChild("Anna").id.also { app.recordSize(it, "eu68") }

    private fun start(test: (ActivityScenario<MainActivity>) -> Unit) {
        compose.launchApp().use(test)
    }

    /** With the "+" in the bottom bar, which leads to the size in use now. */
    private fun openAddItems() {
        compose.waitFor(hasContentDescription(text(R.string.add_description, "Anna"))).performClick()
        val clothes = hasText(text(R.string.inventory_clothing)) and hasClickAction() and !isSelectable()
        compose.waitFor(clothes).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitFor(hasSetTextAction())
    }

    private fun chip(label: String): SemanticsMatcher = hasText(label) and hasClickAction()

    private fun goBack() {
        compose.waitForIdle()
        compose.onNode(hasContentDescription(text(R.string.navigate_back))).performClick()
    }

    @Test
    fun severalItemsAreAddedWithATapEach() {
        addAnna()
        start {
            openAddItems()
            compose.waitFor(chip(text(R.string.add_items_size, "68"))).assertIsDisplayed()
            compose.onNode(chip(text(R.string.inventory_season_year_round))).assertIsDisplayed()

            scrollTo(BODYSUIT).assertIsOff().performClick()
            compose.waitFor(item(BODYSUIT) and isOn())
            scrollTo(SLEEPSUIT).performClick()
            compose.waitFor(item(SLEEPSUIT) and isOn())
            scrollTo("Bodysuit (long-sleeved)").assertIsOff()

            goBack()
            // Size 68 has a suggested number of short-sleeved bodysuits, but none of sleepsuits.
            compose.waitFor(hasText("0 of 7")).assertIsDisplayed()
            compose.onNode(hasText("0 of 0")).assertIsDisplayed()
        }
    }

    /** The "+" is one place for everything, so that size, season and kind are chosen here. */
    @Test
    fun whereTheItemsGoIsChosenHere() {
        val anna = addAnna()
        start {
            openAddItems()
            compose.waitFor(chip(text(R.string.inventory_season_year_round))).performClick()
            compose.waitFor(chip(text(R.string.inventory_season_winter))).performClick()
            compose.waitFor(chip(text(R.string.add_items_size, "68"))).performClick()
            // The menu does not have room for every size at once.
            compose.waitFor(chip(text(R.string.add_items_size, "74"))).performScrollTo().performClick()
            compose.waitFor(chip(text(R.string.add_items_size, "74")))
            compose.waitFor(chip(text(R.string.inventory_season_winter)))
            compose.waitForIdle()

            scrollTo(SLEEPSUIT).performClick()
            compose.waitFor(item(SLEEPSUIT) and isOn())
            val line = runBlocking {
                app.container.inventory.lines(anna, InventoryKind.CLOTHING).first().single().line
            }
            assertEquals("eu74" to Season.WINTER, line.sizeKey to line.season)

            compose.onNode(hasText(text(R.string.inventory_essentials)) and isSelectable()).performClick()
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodes(item(SLEEPSUIT)).fetchSemanticsNodes().isEmpty()
            }
            scrollTo("Hooded towels").assertIsOff()
            assertEquals(
                0,
                compose.onAllNodes(chip(text(R.string.add_items_size, "74"))).fetchSemanticsNodes().size,
            )
        }
    }

    @Test
    fun whatIsThereIsTickedAndCanBeTakenAwayWithUndo() {
        app.addClothes(addAnna(), "clothing.sleepsuit_footed", have = 4, want = 6)
        start {
            compose.waitFor(hasText("4 of 6"))
            openAddItems()
            scrollTo(SLEEPSUIT).assertIsOn().performClick()
            compose.waitFor(item(SLEEPSUIT) and isOff())
            compose.waitFor(hasText(text(R.string.customise_removed, SLEEPSUIT))).assertIsDisplayed()

            compose.onNode(hasText(text(R.string.customise_undo))).performClick()
            compose.waitFor(item(SLEEPSUIT) and isOn())
            goBack()
            compose.waitFor(hasText("4 of 6")).assertIsDisplayed()
        }
    }

    @Test
    fun showAllAlsoOffersWhatIsForOtherSizes() {
        addAnna()
        start {
            openAddItems()
            // Suggested from size 74 on.
            assertThrows(AssertionError::class.java) { scrollTo("Cardigan") }

            compose.onNode(hasScrollToNodeAction())
                .performScrollToNode(hasText(text(R.string.add_items_show_all)))
            compose.onNode(hasText(text(R.string.add_items_show_all))).performClick()
            scrollTo("Cardigan").performClick()
            compose.waitFor(item("Cardigan") and isOn())
        }
    }

    @Test
    fun theSearchLeadsToAnOwnItemInANewCategory() {
        addAnna()
        start {
            openAddItems()
            compose.onNode(hasSetTextAction()).performTextInput("babygro")
            compose.waitFor(item(SLEEPSUIT)).assertIsDisplayed()
            compose.onNode(hasText(text(R.string.add_items_other_name, "Babygro"))).assertExists()
            compose.onNode(hasContentDescription(text(R.string.common_search_clear))).performClick()

            compose.onNode(hasSetTextAction()).performTextInput("Unicorn suit")
            compose.waitFor(hasText(text(R.string.add_items_own_from_search))).performClick()

            compose.waitFor(hasText(text(R.string.own_item_title)))
            compose.waitForIdle()
            compose.onNode(hasSetTextAction() and hasText("Unicorn suit")).assertIsDisplayed()
            compose.onNode(hasText(text(R.string.own_item_add))).performScrollTo().performClick()
            compose.waitFor(hasText(text(R.string.own_item_category_missing)))

            compose.onNode(hasText(text(R.string.own_item_category_choose))).performClick()
            compose.waitFor(hasText(text(R.string.own_item_category_new))).performClick()
            compose.waitFor(hasSetTextAction() and hasText(text(R.string.own_item_category_name)))
                .performTextInput("Dressing up")
            compose.onNode(hasText(text(R.string.own_item_add))).performScrollTo().performClick()

            // Back in the search, with the new item in it.
            compose.waitFor(item("Unicorn suit") and isOn()).assertIsDisplayed()
            goBack()
            compose.waitFor(hasText("Dressing up")).assertIsDisplayed()
            compose.onNode(hasText("Unicorn suit")).assertIsDisplayed()
        }
    }

    /** As WP-2.5 opens it, for an expected baby without a date of birth (WP-5.5). */
    @Test
    fun essentialsHaveNoSizeAndFollowTheAge() {
        val baby = runBlocking {
            app.container.writer.add(
                app.container.tables.children,
                ChildEntity(FixedIds.expectedBaby("p", 1), pregnancyId = "p", babyIndex = 1),
            )
        }
        start { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    LittleWardrobesTheme {
                        AddItemsScreen(
                            childId = baby.id,
                            place = InventoryPlace(),
                            onOwnItem = { _, _ -> },
                            onEditItem = { _, _ -> },
                            onBack = {},
                        )
                    }
                }
            }
            compose.waitFor(hasSetTextAction())
            // Without a size and a season to choose.
            val essentials = hasText(text(R.string.inventory_essentials)) and isSelectable()
            compose.waitFor(essentials and isSelected()).assertIsDisplayed()
            assertEquals(
                0,
                compose.onAllNodes(hasText(text(R.string.inventory_season_year_round))).fetchSemanticsNodes().size,
            )
            assertThrows(AssertionError::class.java) { scrollTo("Step stool") }

            scrollTo("Hooded towels").performClick()
            compose.waitFor(item("Hooded towels") and isOn())
            val line = runBlocking {
                app.container.inventory.lines(baby.id, InventoryKind.ESSENTIAL).first().single().line
            }
            assertEquals(listOf(null, null, 2), listOf(line.sizeKey, line.season, line.wantCount))
        }
    }

    /** Eight months old, but not yet six by the corrected age (GRO-07). */
    @Test
    fun essentialsFollowTheCorrectedAgeOfAChildBornEarly() {
        val birthDate = LocalDate.now().minusMonths(8)
        val baby = runBlocking {
            app.container.writer.add(
                app.container.tables.children,
                ChildEntity("ben", name = "Ben", birthDate = birthDate, dueDate = birthDate.plusWeeks(10)),
            )
        }
        start { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    LittleWardrobesTheme {
                        AddItemsScreen(
                            childId = baby.id,
                            place = InventoryPlace(),
                            onOwnItem = { _, _ -> },
                            onEditItem = { _, _ -> },
                            onBack = {},
                        )
                    }
                }
            }
            compose.waitFor(hasSetTextAction())
            // For the first six months, and from then on.
            scrollTo("Bath support").assertIsDisplayed()
            assertThrows(AssertionError::class.java) { scrollTo("Bath toys") }
        }
    }

    @Test
    fun withLargeTextEveryItemIsStillALargeTarget() {
        RuntimeEnvironment.setFontScale(2f)
        addAnna()
        start {
            openAddItems()
            val bounds = scrollTo(BODYSUIT).assertIsDisplayed().fetchSemanticsNode().touchBoundsInRoot
            val minimum = with(Density(app)) { 48.dp.toPx() }
            assertTrue("${bounds.width} x ${bounds.height}", minOf(bounds.width, bounds.height) >= minimum - 1)
            compose.onNode(item(BODYSUIT)).performClick()
            compose.waitFor(item(BODYSUIT) and isOn())
        }
    }
}
