package io.github.kebasaa.littlewardrobes.ui.inventory.catalogue

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.children.addChild
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.inventory.recordSize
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
 * "Add items", its search and the form for an own item, in app/build/outputs/screenshots/ as in
 * ui/inventory/InventoryScreenshotTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-notnight-xhdpi")
class AddItemsScreenshotTest {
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

    private fun capture(mode: ThemeMode, name: String) {
        runBlocking { app.container.appearanceStore.setThemeMode(mode) }
        val child = app.addChild("Anna").id
        app.recordSize(child, "eu68")
        app.addClothes(child, "clothing.bodysuit_short", have = 7, want = 7)
        app.addClothes(child, "clothing.vest", have = 1, want = 3, customName = "Grandma's vest")

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitFor(hasText("7/7"))
            compose.waitFor(hasText(app.getString(R.string.inventory_add_items)) and hasClickAction()).performClick()
            compose.waitFor(hasSetTextAction())
            scenario.save("add-items-$name")

            // With the message to undo.
            compose.waitFor(hasText("Bodysuit (short-sleeved)") and isToggleable()).performClick()
            compose.waitFor(hasText("Bodysuit (short-sleeved)") and isOff())
            scenario.save("add-items-removed-$name")

            compose.onNode(hasSetTextAction()).performTextInput("onesie")
            scenario.save("add-items-search-$name")

            compose.onNode(hasText(app.getString(R.string.add_items_own)) and hasClickAction()).performClick()
            compose.waitFor(hasText(app.getString(R.string.own_item_title)))
            scenario.save("own-item-$name")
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
