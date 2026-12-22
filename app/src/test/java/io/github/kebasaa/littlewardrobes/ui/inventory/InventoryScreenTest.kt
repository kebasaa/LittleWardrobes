package io.github.kebasaa.littlewardrobes.ui.inventory

import androidx.activity.compose.setContent
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import io.github.kebasaa.littlewardrobes.ui.theme.LittleWardrobesTheme
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val SLEEPSUIT = "clothing.sleepsuit_footed"
private const val BODYSUIT = "clothing.bodysuit_short"

/** The wardrobe as the parents use it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class InventoryScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private val sleepsuit = "Sleepsuit (footed)"

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun plural(@PluralsRes id: Int, count: Int): String = app.resources.getQuantityString(id, count, count)

    private fun described(@StringRes id: Int, vararg args: Any): SemanticsMatcher =
        hasContentDescription(text(id, *args))

    private fun tab(@StringRes kind: Int): SemanticsMatcher = hasText(text(kind)) and isSelectable()

    /** What TalkBack says about a row with everything that is wanted; the others see that it is green. */
    private val complete = hasContentDescription(", " + text(R.string.inventory_complete), substring = true)

    /** Waits: a list changes a moment after the message about it has appeared. */
    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun addAnna(): ChildEntity = app.addChild("Anna").also { app.recordSize(it.id, "eu68") }

    private fun start(test: (ActivityScenario<MainActivity>) -> Unit) {
        compose.launchApp().use(test)
    }

    @Test
    fun oneTapChangesTheCount() {
        app.addClothes(addAnna().id, SLEEPSUIT, have = 4, want = 6)
        start {
            compose.waitFor(hasText("4 of 6")).assertIsDisplayed()
            compose.onNode(hasContentDescription("$sleepsuit, 4 of 6, 2 still needed")).assertIsDisplayed()

            compose.onNode(described(R.string.inventory_have_more, sleepsuit, 4)).performClick()
            compose.waitFor(hasText("5 of 6")).assertIsDisplayed()

            compose.onNode(described(R.string.inventory_have_more, sleepsuit, 5)).performClick()
            compose.waitFor(hasText("6 of 6"))
            compose.waitFor(complete).assertIsDisplayed()

            compose.onNode(described(R.string.inventory_have_less, sleepsuit, 6)).performClick()
            compose.waitFor(hasText("5 of 6"))
        }
    }

    @Test
    fun aTapOnTheLineOpensASheetWithTheWantedNumberAndTheNote() {
        app.addClothes(addAnna().id, SLEEPSUIT, have = 4, want = 6, note = "with grips")
        start {
            assertNotShown(hasText("with grips"))
            compose.waitFor(hasText("4 of 6")).performClick()
            compose.waitFor(hasText("with grips")).assertIsDisplayed()
            val place = text(R.string.inventory_place, "68", text(R.string.inventory_for_year_round))
            compose.waitFor(hasText(place)).assertIsDisplayed()

            compose.onNode(described(R.string.inventory_want_more, sleepsuit, 6)).performClick()
            compose.waitFor(hasText("4 of 7"))
            compose.closeSheet()
            assertNotShown(hasText("with grips"))
        }
    }

    @Test
    fun nothingCanBeTakenAwayFromZero() {
        app.addClothes(addAnna().id, SLEEPSUIT, have = 0, want = 0, customName = "Night suit")
        start {
            compose.waitFor(hasText("0 of 0")).assertIsDisplayed()
            compose.onNode(described(R.string.inventory_have_less, "Night suit", 0)).assertIsNotEnabled()
            // With no number wanted there is nothing to get.
            compose.waitFor(complete).assertIsDisplayed()
            assertNotShown(hasText(plural(R.plurals.inventory_needed_button, 0)))
            assertNotShown(hasText(plural(R.plurals.inventory_to_get, 0)))
        }
    }

    @Test
    fun allSeasonsAreOnOnePageAndAnotherSizeIsOneTapAway() {
        val anna = addAnna().id
        app.addClothes(anna, SLEEPSUIT, have = 1, want = 1)
        app.addClothes(anna, SLEEPSUIT, have = 2, want = 4, season = Season.SUMMER)
        app.addClothes(anna, BODYSUIT, have = 3, want = 5, sizeKey = "eu74", season = Season.SUMMER)
        start {
            compose.waitFor(hasText("1 of 1"))
            compose.onNode(hasText("68") and isSelectable()).assertIsSelected()
            compose.waitFor(hasText("2 of 4")).assertIsDisplayed()
            compose.onNode(hasText(text(R.string.inventory_for_year_round))).assertIsDisplayed()
            compose.onNode(hasText(text(R.string.inventory_for_summer))).assertIsDisplayed()
            // A season without clothes has no heading.
            assertNotShown(hasText(text(R.string.inventory_for_winter)))

            val next = hasContentDescription("Size 74, 6–9 months, 2 still needed", substring = true)
            compose.onNode(next).performClick()
            compose.waitFor(hasText("3 of 5"))
            assertNotShown(hasText("1 of 1"))
            assertNotShown(hasText(text(R.string.inventory_for_year_round)))
        }
    }

    /** "2 to get" leaves only what is missing in this size, also once it is there; "Show all" brings the rest back. */
    @Test
    fun onlyWhatIsMissingIsShownOnRequest() {
        val anna = addAnna().id
        app.addClothes(anna, SLEEPSUIT, have = 4, want = 5)
        app.addClothes(anna, BODYSUIT, have = 3, want = 3)
        app.addClothes(anna, BODYSUIT, have = 0, want = 1, season = Season.WINTER)
        app.addClothes(anna, BODYSUIT, have = 0, want = 7, sizeKey = "eu74")
        start {
            compose.waitFor(hasText("3 of 3")).assertIsDisplayed()
            compose.waitFor(hasText(plural(R.plurals.inventory_to_get, 2)) and hasClickAction()).performClick()
            compose.waitFor(hasText(text(R.string.inventory_show_all)) and hasClickAction())
            assertNotShown(hasText("3 of 3"))
            compose.onNode(hasText("0 of 1")).assertIsDisplayed()

            compose.onNode(described(R.string.inventory_have_more, sleepsuit, 4)).performClick()
            compose.waitFor(hasText("5 of 5")).assertIsDisplayed()

            compose.onNode(hasText(text(R.string.inventory_show_all)) and hasClickAction()).performClick()
            compose.waitFor(hasText("3 of 3")).assertIsDisplayed()
            compose.waitFor(hasText(plural(R.plurals.inventory_to_get, 1)) and hasClickAction()).performClick()

            // From there to all sizes.
            compose.scrollTo(hasText(plural(R.plurals.inventory_needed_button, 8))).performClick()
            compose.waitFor(hasText(text(R.string.inventory_needed_title))).assertIsDisplayed()
            compose.waitFor(hasText("0 of 7")).assertIsDisplayed()
        }
    }

    @Test
    fun theChildsSizeSystemComesFirst() {
        val anna = addAnna().id
        runBlocking {
            app.container.writer.update(app.container.tables.children, anna) {
                it.copy(sizeSystem = SizeSystem.AGE)
            }
        }
        start {
            compose.waitFor(hasContentDescription("Size 3–6 months, 68", substring = true)).assertIsSelected()
            // Both systems, below the sizes (SIZE-03).
            compose.onNode(hasText(text(R.string.inventory_size_heading, "3–6 months", "68"))).assertIsDisplayed()
        }
    }

    @Test
    fun stillNeededListsEverySizeAndKeepsWhatWasCompleted() {
        val anna = addAnna().id
        app.addClothes(anna, SLEEPSUIT, have = 5, want = 6)
        app.addClothes(anna, BODYSUIT, have = 2, want = 2)
        app.addClothes(anna, BODYSUIT, have = 0, want = 3, sizeKey = "eu74", season = Season.WINTER)
        start {
            compose.scrollTo(hasText(plural(R.plurals.inventory_needed_button, 4))).performClick()

            compose.waitFor(hasText(text(R.string.inventory_needed_title))).assertIsDisplayed()
            compose.waitFor(hasText("5 of 6")).assertIsDisplayed()
            compose.waitFor(hasText("0 of 3")).assertIsDisplayed()
            assertNotShown(hasText("2 of 2"))

            compose.onNode(described(R.string.inventory_have_more, sleepsuit, 5)).performClick()
            compose.waitFor(hasText("6 of 6")).assertIsDisplayed()

            compose.onNode(described(R.string.navigate_back)).performClick()
            compose.scrollTo(hasText(plural(R.plurals.inventory_needed_button, 3))).assertIsDisplayed()
        }
    }

    @Test
    fun anEmptyWardrobeSaysWhatBelongsThereAndOffersToAddIt() {
        addAnna()
        start {
            compose.waitFor(hasText(text(R.string.inventory_empty_title))).assertIsDisplayed()
            // Once, not also as the floating button.
            compose.onNode(hasText(text(R.string.inventory_add_items))).assertIsDisplayed()
            listOf(
                hasText(plural(R.plurals.inventory_needed_button, 0)),
                hasText("still needed", substring = true),
            ).forEach(::assertNotShown)
        }
    }

    @Test
    fun essentialsAreBehindTheSwitch() {
        addAnna()
        start {
            compose.waitFor(tab(R.string.inventory_essentials)).performClick()
            compose.waitFor(hasText(text(R.string.essentials_empty_text))).assertIsDisplayed()

            compose.onNode(tab(R.string.inventory_clothing)).performClick()
            compose.waitFor(hasText(text(R.string.inventory_empty_title)))
        }
    }

    @Test
    fun theWardrobeChangesWithTheChild() {
        val anna = addAnna()
        val ben = app.addChild("Ben").also { app.recordSize(it.id, "eu68") }
        app.addClothes(anna.id, SLEEPSUIT, have = 4, want = 6)
        app.addClothes(ben.id, SLEEPSUIT, have = 1, want = 2)
        start {
            compose.waitFor(hasText("Anna") and hasClickAction()).performClick()
            compose.waitForWardrobe()
            compose.waitFor(hasText("4 of 6"))

            runBlocking { app.container.profiles.select(ProfileKey(ProfileKind.CHILD, ben.id)) }
            compose.waitFor(hasText("1 of 2")).assertIsDisplayed()
            assertNotShown(hasText("4 of 6"))
        }
    }

    /** As WP-5.5 opens it, with the screen of WP-7.1 in place. */
    @Test
    fun anExpectedBabyHasAWardrobeAndTheEntryPointsCarryTheSelection() {
        val baby = runBlocking {
            app.container.writer.add(
                app.container.tables.children,
                ChildEntity("baby", pregnancyId = "p", babyIndex = 1),
            )
        }
        val line = app.addClothes(baby.id, SLEEPSUIT, have = 0, want = 5, sizeKey = "eu56")
        val added = mutableListOf<AddItemsRoute>()
        val transferred = mutableListOf<TransferRoute>()
        val links = InventoryLinks(
            onStillNeeded = {},
            onAddItems = { added += it },
            onTransfer = { transferred += it },
        )
        start { scenario ->
            scenario.onActivity { activity ->
                // Without the bottom bar and its "+", the page has a button to add items.
                activity.setContent {
                    LittleWardrobesTheme { InventoryScreen(baby.id, links, hasAddButton = true) }
                }
            }
            compose.waitFor(hasText("0 of 5"))
            compose.onNode(hasText("56") and isSelectable()).assertIsSelected()
            compose.onNode(hasText(text(R.string.inventory_add_items))).performClick()

            compose.onNode(hasText("0 of 5")).performClick()
            compose.waitFor(hasText(text(R.string.inventory_transfer))).performClick()
            compose.waitUntil(timeoutMillis = 10_000) { transferred.size == 1 }

            val menu = described(R.string.inventory_season_actions, text(R.string.inventory_season_year_round))
            compose.onNode(menu).performClick()
            compose.waitFor(hasText(text(R.string.inventory_transfer_season))).performClick()
            compose.onNode(hasText("56") and isSelectable()).performTouchInput { longClick() }
            compose.waitFor(hasText(text(R.string.inventory_transfer_size))).performClick()

            compose.waitForIdle()
            assertEquals(listOf(AddItemsRoute("baby", "eu56", "YEAR_ROUND")), added)
            assertEquals(
                listOf(
                    TransferRoute("baby", lineId = line.id),
                    TransferRoute("baby", "eu56", "YEAR_ROUND"),
                    TransferRoute("baby", "eu56"),
                ),
                transferred,
            )
        }
    }

    @Test
    fun withLargeTextTheStepperIsStillThere() {
        RuntimeEnvironment.setFontScale(2f)
        app.addClothes(addAnna().id, SLEEPSUIT, have = 4, want = 6)
        start {
            val more = compose.scrollTo(described(R.string.inventory_have_more, sleepsuit, 4)).assertIsDisplayed()
            val bounds = more.fetchSemanticsNode().touchBoundsInRoot
            val minimum = with(Density(app)) { 48.dp.toPx() }
            assertTrue("${bounds.width} x ${bounds.height}", minOf(bounds.width, bounds.height) >= minimum - 1)

            // Not a tap, since the tabs can cover the line after scrolling.
            more.performSemanticsAction(SemanticsActions.OnClick)
            compose.waitFor(hasText("5 of 6"))
        }
    }

    /** INV-12, INV-14: shoes have a view of their own, by shoe size, opened on the size the foot length gives. */
    @Test
    fun theShoesOpenOnTheSizeOfTheFoot() {
        val anna = addAnna().id
        runBlocking {
            app.container.writer.add(
                app.container.tables.measurements,
                MeasurementEntity(uuidV7(), anna, LocalDate.now(), footCm = 14.8),
            )
        }
        app.addClothes(anna, "shoes.trainers", have = 0, want = 1, sizeKey = "shoe_eu24")
        app.addClothes(anna, "shoes.wellies", have = 1, want = 2, sizeKey = "shoe_eu24", season = Season.WINTER)
        start {
            // Shoes count for what is still needed, also in the clothing view.
            compose.scrollTo(hasText(plural(R.plurals.inventory_needed_button, 2))).assertIsDisplayed()
            compose.waitFor(tab(R.string.shoes_kind)).performClick()

            compose.waitFor(hasText("0 of 1")).assertIsDisplayed()
            compose.waitFor(hasText("1 of 2")).assertIsDisplayed()
            // 148 mm and 12 mm to grow: EU 24, an estimate.
            val now = text(R.string.common_estimate, text(R.string.prediction_now, "EU 24"))
            val size = text(R.string.shoes_size_description, "EU 24", "UK 7 · US 7.5C")
            compose.onNode(hasContentDescription(size, substring = true) and isSelected()).assertIsDisplayed()

            // What it comes from, and the way to the other sizes and to a new one.
            compose.waitFor(hasText(now)).performClick()
            compose.waitFor(hasText(text(R.string.common_estimate, "EU 24 · UK 7 · US 7.5C"))).assertIsDisplayed()
            compose.waitFor(hasText(text(R.string.shoes_sizes_all)) and hasClickAction())
            compose.waitFor(hasText(text(R.string.shoes_size_new)) and hasClickAction())
        }
    }
}
