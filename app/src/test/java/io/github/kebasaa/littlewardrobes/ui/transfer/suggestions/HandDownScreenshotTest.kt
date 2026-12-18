package io.github.kebasaa.littlewardrobes.ui.transfer.suggestions

import android.graphics.Bitmap
import android.graphics.Canvas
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
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntryDetails
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.ui.children.launchApp
import io.github.kebasaa.littlewardrobes.ui.children.waitFor
import io.github.kebasaa.littlewardrobes.ui.children.waitForWardrobe
import io.github.kebasaa.littlewardrobes.ui.growth.scrollTo
import io.github.kebasaa.littlewardrobes.ui.growth.scrollToAndClick
import io.github.kebasaa.littlewardrobes.ui.inventory.addClothes
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancy
import io.github.kebasaa.littlewardrobes.ui.pregnancy.addPregnancyEntry
import io.github.kebasaa.littlewardrobes.ui.theme.ThemeMode
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The suggestion to hand clothes down, lines marked as neutral, and the end of a closed pregnancy
 * record with the way to its wardrobe, in both themes and with the largest text, in
 * app/build/outputs/screenshots/ (the CI's "screenshots" artifact), as in ui/theme/ThemeScreenshotTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-notnight-xhdpi")
class HandDownScreenshotTest {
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
        val anna = app.addSibling("Anna", ageMonths = 40, sizeKey = "eu104")
        val ben = app.addSibling("Ben", ageMonths = 5, sizeKey = "eu68", gender = Gender.BOY)
        app.addClothes(anna, "clothing.sleepsuit_footed", have = 4, want = 6)
        app.addClothes(anna, "clothing.bodysuit_short", have = 8, want = 8)
        app.addClothes(ben, "clothing.sleepsuit_footed", have = 2, want = 6)
        val neutral = app.addClothes(ben, "clothing.bodysuit_short", have = 3, want = 7)
        runBlocking { app.container.catalogue.setNeutral(listOf(neutral.id), true) }
        val closed = app.addPregnancy()
        app.addPregnancyEntry(
            closed,
            PregnancyEntryDetails(LocalDate.of(2024, 5, 6), PregnancyEntryKind.ULTRASOUND, title = "First scan"),
        )
        app.addClothes(FixedIds.expectedBaby(closed, 1), "clothing.sleepsuit_footed", 2, 6, sizeKey = "eu56")
        runBlocking { app.container.pregnancies.close(closed) }

        compose.launchApp().use { scenario ->
            // With several children the app starts with the question which one.
            compose.waitFor(hasText("Ben") and hasClickAction()).performClick()
            compose.waitFor(hasText(app.getString(R.string.suggestion_title, "68")))
            scenario.save("hand-down-$name")

            compose.scrollToAndClick(hasText("2/6"))
            compose.scrollToAndClick(hasText(app.getString(R.string.suggestion_neutral_mark)))
            compose.waitFor(hasContentDescription(app.getString(R.string.suggestion_neutral_less, 2))).performClick()
            compose.waitFor(hasContentDescription(app.getString(R.string.suggestion_neutral_more, 1)))
            compose.onNode(hasText(app.getString(R.string.customise_save)) and hasClickAction()).performClick()
            compose.waitFor(hasText(app.getString(R.string.suggestion_neutral_marked)))
            scenario.save("neutral-mark-$name")

            compose.waitForWardrobe()
            compose.onNode(hasContentDescription(app.getString(R.string.more_options))).performClick()
            compose.waitFor(hasText(app.getString(R.string.menu_settings)) and hasClickAction()).performClick()
            compose.waitFor(hasText(app.getString(R.string.pregnancy_settings_records)) and hasClickAction())
                .performScrollTo()
                .performClick()
            compose.waitFor(hasText(app.getString(R.string.pregnancy_closed)) and hasClickAction()).performClick()
            compose.waitFor(hasText(app.getString(R.string.pregnancy_reopen)))
            compose.scrollTo(hasText(app.getString(R.string.suggestion_closed_wardrobe)))
            scenario.save("closed-record-wardrobe-$name")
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
