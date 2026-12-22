package io.github.kebasaa.littlewardrobes.ui.children

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.MainActivity
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.repo.ChildDetails
import io.github.kebasaa.littlewardrobes.data.repo.ChildProfile
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.ui.pregnancy.pregnancyLabel
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.rules.ExternalResource

/** Adds a child to the app's database, e.g. before the activity starts. */
fun LittleWardrobesApp.addChild(name: String?): ChildEntity = runBlocking {
    container.children.create(ChildDetails(birthDate = LocalDate.of(2025, 1, 10), gender = Gender.GIRL, name = name))
}

/**
 * One child, for tests of the main sections with `createAndroidComposeRule`, which starts the activity: give
 * this rule a lower `order`, and call [openOnlyProfile] first.
 */
class OneChildRule : ExternalResource() {
    override fun before() {
        ApplicationProvider.getApplicationContext<LittleWardrobesApp>().addChild("Anna")
    }
}

/** Waits for something that appears once the database has been read. */
fun ComposeTestRule.waitFor(matcher: SemanticsMatcher): SemanticsNodeInteraction {
    waitUntil(timeoutMillis = 10_000) { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    return onNode(matcher)
}

/**
 * Waits for the main sections: the bottom bar with the Wardrobe tab. A pregnancy has it too, besides a row of
 * the same name on its page, which is why this asks for a tab.
 */
fun ComposeTestRule.waitForWardrobe(): SemanticsNodeInteraction {
    val app = ApplicationProvider.getApplicationContext<LittleWardrobesApp>()
    return waitFor(hasText(app.getString(R.string.nav_wardrobe)) and isSelectable())
}

/** Starts the app and, if it has one profile only, opens it as the parents do. */
fun ComposeTestRule.launchApp(): ActivityScenario<MainActivity> {
    val scenario = ActivityScenario.launch(MainActivity::class.java)
    try {
        openOnlyProfile()
    } catch (e: Throwable) {
        // Else the next test of the class would find two activities.
        scenario.close()
        throw e
    }
    return scenario
}

/**
 * On the start screen with its cards: taps the button that adds a profile, and then [what] in the sheet that asks
 * whether it is a child (`R.string.children_add`) or a pregnancy (`R.string.pregnancy_add`).
 */
fun ComposeTestRule.addOnStart(@StringRes what: Int) {
    val app = ApplicationProvider.getApplicationContext<LittleWardrobesApp>()
    waitFor(hasText(app.getString(R.string.start_add)) and hasClickAction()).performClick()
    waitFor(hasText(app.getString(what)) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
}

/** Taps the only profile in the list, where the app starts. Does nothing if there are several or none. */
fun ComposeTestRule.openOnlyProfile() {
    val app = ApplicationProvider.getApplicationContext<LittleWardrobesApp>()
    val label = when (val profile = runBlocking { app.container.profiles.state.first() }.profiles.singleOrNull()) {
        null -> return
        is ChildProfile -> childLabel(app.resources, profile.child, profile.number, LocalDate.now())
        is PregnancyProfile -> pregnancyLabel(app.resources, profile)
    }
    // Also if the question about the birth is on top of the list.
    waitFor(hasText(label) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
    waitForWardrobe()
}
