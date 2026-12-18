package io.github.kebasaa.littlewardrobes.ui.children

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.repo.ChildDetails
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.rules.ExternalResource

/** Adds a child to the app's database, e.g. before the activity starts. */
fun LittleWardrobesApp.addChild(name: String?): ChildEntity = runBlocking {
    container.children.create(ChildDetails(birthDate = LocalDate.of(2025, 1, 10), gender = Gender.GIRL, name = name))
}

/**
 * One child, so that the app starts in the wardrobe. For tests of the main sections with
 * `createAndroidComposeRule`, which starts the activity: give this rule a lower `order`.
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

/** Waits for the main sections: the bottom bar with the Wardrobe tab. */
fun ComposeTestRule.waitForWardrobe(): SemanticsNodeInteraction {
    val app = ApplicationProvider.getApplicationContext<LittleWardrobesApp>()
    return waitFor(hasText(app.getString(R.string.nav_wardrobe)) and hasClickAction())
}
