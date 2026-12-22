package io.github.kebasaa.littlewardrobes.ui.pregnancy.wardrobe

import androidx.activity.compose.setContent
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineDetails
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import io.github.kebasaa.littlewardrobes.ui.inventory.InventoryLinks
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.inventory.essentials.addEssential
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import io.github.kebasaa.littlewardrobes.ui.theme.LittleWardrobesTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SLEEPSUIT = "Sleepsuit (footed)"
private const val TOWELS = "Hooded towels"

/** The wardrobe of an expected baby (PREG-13), from the page of the pregnancy and back. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
class BabyWardrobeTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    private val twins = PregnancyDetails(babyCount = 2, names = listOf(null, "Mia"))

    private fun text(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    private fun plural(@PluralsRes id: Int, count: Int): String = app.resources.getQuantityString(id, count, count)

    private fun button(@StringRes id: Int, vararg args: Any): SemanticsMatcher =
        hasText(text(id, *args)) and hasClickAction()

    /** The row on the page of the pregnancy, not the tab of the same name. */
    private val wardrobeRow = button(R.string.pregnancy_wardrobe) and !isSelectable()

    private fun item(name: String): SemanticsMatcher = hasText(name) and isToggleable()

    private fun needed(count: Int): String =
        app.resources.getQuantityString(R.plurals.pregnancy_wardrobe_needed, count, count)

    /** Waits: a list changes a moment after the message about it has appeared. */
    private fun assertNotShown(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }
    }

    private fun start(test: () -> Unit) {
        compose.launchApp().use { test() }
    }

    private fun goBack() {
        compose.waitForIdle()
        compose.onNode(hasContentDescription(text(R.string.navigate_back))).performClick()
        compose.waitForIdle()
    }

    private fun openAddItems() {
        compose.waitFor(button(R.string.inventory_add_items)).performClick()
        compose.waitFor(hasSetTextAction())
    }

    private fun baby(pregnancyId: String, index: Int = 1): String = FixedIds.expectedBaby(pregnancyId, index)

    private fun child(id: String): ChildEntity = runBlocking { checkNotNull(app.container.children.child(id).first()) }

    private fun lines(childId: String, kind: InventoryKind): List<InventoryLineDetails> =
        runBlocking { app.container.inventory.lines(childId, kind).first() }

    private fun wardrobes(pregnancyId: String): List<BabyWardrobe> = runBlocking {
        with(app.container) {
            babyWardrobes(pregnancyId, pregnancies, children, inventory, sizeSlots, shoeSizes)
        }.first()
    }

    /** Two pieces of clothing and two essentials are missing. */
    private fun fillWardrobe(childId: String) {
        app.addClothes(childId, "clothing.sleepsuit_footed", have = 4, want = 6, sizeKey = "eu56", note = "soft")
        app.addClothes(childId, "clothing.bodysuit_short", have = 5, want = 5, sizeKey = "eu50")
        app.addEssential(childId, "essential.hooded_towel", have = 0, want = 2)
    }

    /** "Done when" of WP-5.5. Nothing here needs a date of birth or a current child. */
    @Test
    fun anItemIsAddedForTheExpectedBaby() {
        val id = app.addPregnancy()
        start {
            compose.waitFor(button(R.string.pregnancy_wardrobe_prepare)).assertIsDisplayed()
            assertEquals(false, wardrobes(id).single().isStarted)

            compose.onNode(button(R.string.pregnancy_wardrobe_prepare)).performClick()
            compose.waitFor(hasText(text(R.string.inventory_empty_title)))
            compose.waitFor(hasText(text(R.string.pregnancy_wardrobe_of, "Baby"))).assertIsDisplayed()
            compose.onNode(hasText("56") and isSelectable()).assertIsSelected()
            compose.onNode(hasText("50") and isSelectable()).assertExists()

            openAddItems()
            compose.waitFor(hasText(text(R.string.add_items_size, "56")) and hasClickAction())
            compose.waitFor(hasText(text(R.string.inventory_season_year_round)) and hasClickAction())
            compose.scrollTo(item(SLEEPSUIT)).performClick()
            compose.waitFor(item(SLEEPSUIT) and isOn())
            goBack()
            compose.waitFor(hasText("0 of 6")).assertIsDisplayed()
            goBack()

            compose.waitFor(hasText(needed(6)) and hasClickAction()).performClick()
            compose.waitFor(hasContentDescription(text(R.string.inventory_have_more, SLEEPSUIT, 0))).performClick()
            compose.waitFor(hasText("1 of 6"))
            compose.waitFor(hasText("Baby")).assertIsDisplayed()
            goBack()
            compose.waitFor(hasText(needed(5)) and hasClickAction()).assertIsDisplayed()
            compose.onNode(wardrobeRow).assertIsDisplayed()

            assertEquals(listOf(1), lines(baby(id), InventoryKind.CLOTHING).map { it.line.haveCount })
            assertIsInNoListOfChildren()
        }
    }

    /** Shoes count like the rest (INV-12). */
    @Test
    fun aWardrobeWithOnlyShoesIsStarted() {
        val id = app.addPregnancy()
        app.addClothes(baby(id), "shoes.trainers", have = 1, want = 3, sizeKey = "shoe_eu16")

        val wardrobe = wardrobes(id).single()

        assertEquals(true, wardrobe.isStarted)
        assertEquals(2, wardrobe.neededCount)
    }

    private fun assertIsInNoListOfChildren() = runBlocking {
        with(app.container) {
            assertEquals(emptyList<ChildEntity>(), children.children.first())
            assertEquals(emptyList<ChildEntity>(), children.archivedChildren.first())
            assertTrue(profiles.state.first().profiles.single() is PregnancyProfile)
            assertNull(profiles.currentChild.first())
        }
    }

    /** Essentials, own items, removing and undo all stay with the baby. */
    @Test
    fun everythingInTheWardrobeBelongsToTheBaby() {
        val id = app.addPregnancy()
        start {
            compose.waitFor(button(R.string.pregnancy_wardrobe_prepare)).performClick()
            compose.waitFor(button(R.string.inventory_essentials)).performClick()
            openAddItems()
            compose.waitFor(button(R.string.inventory_essentials) and isSelected())
            compose.scrollTo(item(TOWELS)).performClick()
            compose.waitFor(item(TOWELS) and isOn())

            compose.onNode(hasSetTextAction()).performTextInput("Moon lamp")
            compose.waitFor(button(R.string.add_items_own_from_search)).performClick()
            compose.waitFor(hasText(text(R.string.own_item_title)))
            compose.waitForIdle()
            compose.onNode(hasText(text(R.string.own_item_category_choose))).performClick()
            compose.waitFor(hasText(text(R.string.own_item_category_new))).performClick()
            compose.waitFor(hasSetTextAction() and hasText(text(R.string.own_item_category_name)))
                .performTextInput("Lights")
            compose.onNode(hasText(text(R.string.own_item_add))).performScrollTo().performClick()
            compose.waitFor(item("Moon lamp") and isOn())
            goBack()

            compose.waitFor(hasText("Moon lamp")).assertIsDisplayed()
            compose.waitFor(hasText("0 of 2")).performClick()
            compose.waitFor(button(R.string.customise_remove)).performClick()
            compose.waitFor(hasText(text(R.string.customise_removed, TOWELS)))
            // Else the line below could be the one from before.
            assertNotShown(hasText("0 of 2"))
            assertEquals(1, lines(baby(id), InventoryKind.ESSENTIAL).size)
            compose.onNode(hasText(text(R.string.customise_undo))).performClick()
            compose.waitFor(hasText("0 of 2")).assertIsDisplayed()
            assertEquals(2, lines(baby(id), InventoryKind.ESSENTIAL).size)
        }
    }

    @Test
    fun eachTwinHasAWardrobeOfItsOwn() {
        val id = app.addPregnancy(twins)
        fillWardrobe(baby(id, 2))
        start {
            compose.waitFor(button(R.string.pregnancy_wardrobe_prepare_for, "Baby 1")).assertIsDisplayed()
            // Clothing and essentials together. TalkBack also says whose they are.
            compose.onNode(hasText(needed(4)) and hasClickAction()).assertIsDisplayed()
            compose.onNode(hasContentDescription("Mia: " + needed(4))).assertIsDisplayed()

            compose.onNode(button(R.string.pregnancy_wardrobe_of, "Mia")).performClick()
            compose.waitFor(hasText("4 of 6")).assertIsDisplayed()
            compose.scrollTo(hasText(plural(R.plurals.inventory_needed_button, 4))).assertIsDisplayed()
            goBack()

            compose.waitFor(button(R.string.pregnancy_wardrobe_prepare_for, "Baby 1")).performClick()
            compose.waitFor(hasText(text(R.string.inventory_empty_title))).assertIsDisplayed()
            compose.waitFor(hasText(text(R.string.pregnancy_wardrobe_of, "Baby 1"))).assertIsDisplayed()
        }
    }

    /** The shoes can be prepared, but a baby that is not born has no foot to measure (INV-14). */
    @Test
    fun theShoeSizeIsNotAskedForBeforeTheBirth() {
        val id = app.addPregnancy()
        app.addClothes(baby(id), "shoes.trainers", have = 1, want = 3, sizeKey = "shoe_eu16")
        start {
            compose.waitFor(wardrobeRow).performClick()
            compose.waitFor(button(R.string.shoes_kind)).performClick()
            compose.waitFor(hasText("1 of 3")).assertIsDisplayed()
            assertNotShown(hasText(text(R.string.shoes_size_none)))
            assertNotShown(button(R.string.shoes_size_new))
        }
    }

    @Test
    fun theOptionsAreKeptInTheProfileOfTheBaby() {
        val id = app.addPregnancy(twins)
        start {
            compose.waitFor(button(R.string.pregnancy_wardrobe_prepare_for, "Mia")).performClick()
            compose.waitFor(hasText(text(R.string.inventory_empty_title)))
            compose.onNode(hasContentDescription(text(R.string.pregnancy_wardrobe_options))).performClick()

            compose.waitFor(button(R.string.pregnancy_gender_unknown)).assertIsSelected()
            compose.onNode(button(R.string.child_label_girl)).performClick()
            compose.waitFor(button(R.string.child_label_girl) and isSelected())
            compose.onNode(button(R.string.child_form_sizes_age)).performScrollTo().performClick()
            compose.waitFor(button(R.string.child_form_sizes_age) and isSelected())
            compose.onNode(button(R.string.child_form_four_seasons)).performScrollTo().performClick()
            compose.waitFor(button(R.string.child_form_four_seasons) and isOn())
            goBack()
            compose.waitFor(hasText(text(R.string.inventory_empty_title)))
            // The seasons to choose from when something is added.
            openAddItems()
            compose.waitFor(button(R.string.inventory_season_year_round)).performClick()
            compose.waitFor(button(R.string.inventory_season_spring)).assertExists()

            val mia = child(baby(id, 2))
            assertEquals(listOf(Gender.GIRL, SizeSystem.AGE, true), listOf(mia.gender, mia.sizeSystem, mia.fourSeasons))
            val other = child(baby(id, 1))
            assertEquals(
                listOf(Gender.NEUTRAL, SizeSystem.EU, false),
                listOf(other.gender, other.sizeSystem, other.fourSeasons),
            )
        }
    }

    /**
     * PREG-11: hidden with the closed record, which does not invite to prepare one either. It can only be
     * copied or moved from there (ClosedWardrobeTest).
     */
    @Test
    fun aClosedRecordHidesTheWardrobeAndReopeningBringsItBack() {
        app.addChild("Anna")
        val id = app.addPregnancy()
        fillWardrobe(baby(id))
        runBlocking { app.container.pregnancies.close(id) }
        start {
            compose.waitForWardrobe()
            compose.onNode(hasContentDescription(text(R.string.more_options))).performClick()
            compose.waitFor(button(R.string.menu_settings)).performClick()
            compose.waitFor(button(R.string.pregnancy_settings_records)).performScrollTo().performClick()
            compose.waitFor(button(R.string.pregnancy_closed)).performClick()
            compose.waitFor(button(R.string.pregnancy_reopen))
            assertNotShown(wardrobeRow)
            assertNotShown(button(R.string.pregnancy_wardrobe_prepare))
            assertNotShown(hasText(needed(4)))

            compose.onNode(button(R.string.pregnancy_reopen)).performClick()
            compose.waitFor(hasText(needed(4)) and hasClickAction()).assertIsDisplayed()
            compose.onNode(wardrobeRow).performClick()
            compose.waitFor(hasText("4 of 6")).assertIsDisplayed()
        }
    }

    /** As if the other parent had closed it while this phone shows the wardrobe. */
    @Test
    fun anOpenWardrobeIsLeftWhenTheRecordIsClosed() {
        app.addChild("Anna")
        val id = app.addPregnancy()
        fillWardrobe(baby(id))
        start {
            compose.waitFor(hasText("Baby") and hasClickAction()).performClick()
            compose.waitFor(wardrobeRow).performClick()
            compose.waitFor(hasText("4 of 6"))

            runBlocking { app.container.pregnancies.close(id) }
            // Of Anna: the tab of the pregnancy, whose page was below the wardrobe, is not selected.
            compose.waitFor(hasText(text(R.string.nav_wardrobe)) and isSelectable() and isSelected())
            assertNotShown(hasText("4 of 6"))
            assertEquals(2, lines(baby(id), InventoryKind.CLOTHING).size)
        }
    }

    @Test
    fun closingAndReopeningKeepEveryLineOfTwins() {
        val id = app.addPregnancy(twins)
        fillWardrobe(baby(id, 1))
        fillWardrobe(baby(id, 2))
        val before = InventoryKind.entries.flatMap { lines(baby(id, 1), it) + lines(baby(id, 2), it) }
        assertEquals(6, before.size)
        assertEquals(listOf(4, 4), wardrobes(id).map { it.neededCount })

        runBlocking { app.container.pregnancies.close(id) }
        assertEquals(emptyList<BabyWardrobe>(), wardrobes(id))

        runBlocking { app.container.pregnancies.reopen(id) }
        assertEquals(listOf(4, 4), wardrobes(id).map { it.neededCount })
        // Not even their timestamps have changed.
        assertEquals(before, InventoryKind.entries.flatMap { lines(baby(id, 1), it) + lines(baby(id, 2), it) })
    }

    @Test
    fun aBabyThatIsNoLongerCountedKeepsItsWardrobe() {
        val id = app.addPregnancy(twins)
        fillWardrobe(baby(id, 2))
        val before = InventoryKind.entries.flatMap { lines(baby(id, 2), it) }
        val one = twins.copy(babyCount = 1, names = listOf(null))

        runBlocking { app.container.pregnancies.update(id, twins, one) }
        assertEquals(listOf(1), wardrobes(id).map { it.baby.babyIndex })
        assertEquals(before, InventoryKind.entries.flatMap { lines(baby(id, 2), it) })

        runBlocking { app.container.pregnancies.update(id, one, one.copy(babyCount = 2)) }
        assertEquals(listOf(false, true), wardrobes(id).map { it.isStarted })
        assertEquals(listOf(0, 4), wardrobes(id).map { it.neededCount })
    }

    /** Which babies count comes from `archivedAt`, not from their numbers (B11). */
    @Test
    fun theBabyThatRemainsNeedNotBeTheFirst() {
        val id = app.addPregnancy(twins)
        fillWardrobe(baby(id, 1))
        fillWardrobe(baby(id, 2))

        runBlocking { app.container.children.archive(baby(id, 1)) }
        assertEquals(listOf("Mia"), wardrobes(id).map { it.baby.name })

        runBlocking { app.container.children.unarchive(baby(id, 1)) }
        assertEquals(listOf(null, "Mia"), wardrobes(id).map { it.baby.name })
        assertEquals(listOf(4, 4), wardrobes(id).map { it.neededCount })
    }

    /** The card alone: the rest of the page does not matter here. */
    @Test
    fun theCardLeadsToTheWardrobeOfBabyTwoIfBabyOneIsSetAside() {
        app.addChild("Anna") // The app then starts with the selection, not on the page of the pregnancy.
        val id = app.addPregnancy(twins)
        app.addClothes(baby(id, 1), "clothing.sleepsuit_footed", have = 1, want = 3, sizeKey = "eu56")
        fillWardrobe(baby(id, 2))
        runBlocking { app.container.children.archive(baby(id, 1)) }
        val opened = mutableStateOf<Any?>(null)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    LittleWardrobesTheme {
                        when (val route = opened.value) {
                            is BabyWardrobeRoute -> BabyWardrobeScreen(
                                childId = route.childId,
                                links = InventoryLinks(onStillNeeded = {}),
                                onOptions = {},
                                onBack = {},
                            )
                            else -> WardrobeCard(id, onOpen = { opened.value = it })
                        }
                    }
                }
            }
            // One row, so it needs no name.
            compose.waitFor(hasText(needed(4)) and hasClickAction()).assertIsDisplayed()
            compose.onNode(wardrobeRow).performClick()

            compose.waitFor(hasText("4 of 6")).assertIsDisplayed()
            compose.onNode(hasText(text(R.string.pregnancy_wardrobe_of, "Mia"))).assertIsDisplayed()
            assertEquals(BabyWardrobeRoute(baby(id, 2)), opened.value)
        }
    }
}
