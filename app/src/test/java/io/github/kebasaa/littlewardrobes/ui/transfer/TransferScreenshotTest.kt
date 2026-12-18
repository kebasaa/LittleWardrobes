package io.github.kebasaa.littlewardrobes.ui.transfer

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.repo.InventoryPlace
import io.github.kebasaa.littlewardrobes.data.repo.ItemCategory
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.inventory.TransferRoute
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.inventory.essentials.addEssential
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import io.github.kebasaa.littlewardrobes.ui.theme.LittleWardrobesTheme
import io.github.kebasaa.littlewardrobes.ui.theme.ThemeMode
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The selection, the choice between copying and moving, the preview and the end, in both themes and with
 * the largest text, in app/build/outputs/screenshots/ (the CI's "screenshots" artifact).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-notnight-xhdpi")
class TransferScreenshotTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: LittleWardrobesApp = ApplicationProvider.getApplicationContext()

    @Test
    fun light() = capture(ThemeMode.LIGHT, "light")

    @Test
    fun dark() = capture(ThemeMode.DARK, "dark")

    @Test
    fun largeText() {
        RuntimeEnvironment.setFontScale(2f)
        capture(ThemeMode.LIGHT, "large-text")
    }

    /** Returns Anna's and Ben's IDs. */
    private fun addFamily(): Pair<String, String> {
        val anna = app.addChild("Anna").id
        val ben = app.addChild("Ben").id
        app.addPregnancy(PregnancyDetails(names = listOf("Mia")))
        app.addClothes(anna, "clothing.bodysuit_short", have = 7, want = 7)
        app.addClothes(anna, "clothing.sleepsuit_footed", have = 4, want = 6, note = "With grips, please")
        app.addClothes(anna, "clothing.pramsuit", have = 1, want = 1, season = Season.WINTER)
        app.addClothes(
            anna,
            "clothing.cardigan",
            have = 1,
            want = 3,
            sizeKey = "eu74",
            customName = "Grandma's cardigan",
        )
        runBlocking {
            app.container.catalogue.createItem(
                childId = anna,
                name = "Cape",
                category = ItemCategory.New("Dressing up"),
                illustration = "ill_custom",
                place = InventoryPlace("eu68", Season.YEAR_ROUND),
            )
        }
        app.addEssential(anna, "essential.hooded_towel", have = 2, want = 4)
        app.addClothes(ben, "clothing.sleepsuit_footed", have = 1, want = 4)
        return anna to ben
    }

    private fun capture(mode: ThemeMode, name: String) {
        val (anna, ben) = addFamily()
        val route = TransferRoute(anna, sizeKey = "eu68", season = Season.YEAR_ROUND.name, toChildId = ben)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    LittleWardrobesTheme(themeMode = mode) { TransferScreen(route, onAddChild = {}, onBack = {}) }
                }
            }
            compose.waitFor(hasText(app.getString(R.string.transfer_next)))
            scenario.save("transfer-select-$name")

            compose.onNode(hasText(app.getString(R.string.transfer_next))).performClick()
            val copy = compose.waitFor(hasText(app.getString(R.string.transfer_copy_text, "Ben")))
            scenario.save("transfer-choose-$name")

            copy.performScrollTo().performClick()
            compose.waitFor(hasText(app.resources.getQuantityString(R.plurals.transfer_copy_confirm, 3, 3)))
            scenario.save("transfer-preview-$name")

            compose.onNode(hasText(app.resources.getQuantityString(R.plurals.transfer_copy_confirm, 3, 3)))
                .performClick()
            compose.waitFor(hasText(app.getString(R.string.transfer_undo)))
            scenario.save("transfer-done-$name")
        }
    }

    private fun ActivityScenario<MainActivity>.save(name: String) {
        compose.waitForIdle()
        onActivity { activity ->
            val view = activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val dir = File("build/outputs/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
