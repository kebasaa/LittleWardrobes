package io.github.kebasaa.littlewardrobes.ui.about

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class ReleaseDateTest {
    @Test
    fun isoDateIsShownInTheUsersLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.UK)
            assertEquals("17 December 2026", formatReleaseDate("2026-12-17"))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun anythingElseIsShownAsItIs() {
        assertEquals("unknown", formatReleaseDate("unknown"))
    }
}
