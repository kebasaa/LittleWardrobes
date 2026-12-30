package io.github.kebasaa.littlewardrobes.ui.support

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The app and GitHub's "Sponsor" button lead to the same pages. Gradle runs the unit tests in the module's folder,
 * so the repository is one level up.
 */
class DonationPageTest {
    @Test
    fun thePagesAreThoseOfTheSponsorButton() {
        val funding = File("..", ".github/FUNDING.yml").readLines()
            .filter { it.isNotBlank() }
            .associate { it.substringBefore(": ") to it.substringAfter(": ").trim() }
        assertEquals(setOf("github", "buy_me_a_coffee", "custom"), funding.keys)
        assertEquals(
            listOf(
                "https://github.com/sponsors/${funding["github"]}",
                "https://buymeacoffee.com/${funding["buy_me_a_coffee"]}",
                funding["custom"]?.removeSurrounding("[\"", "\"]"),
            ),
            DonationPage.entries.map { it.url },
        )
    }
}
