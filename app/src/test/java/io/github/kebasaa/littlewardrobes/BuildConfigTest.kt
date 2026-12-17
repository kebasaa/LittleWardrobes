package io.github.kebasaa.littlewardrobes

import org.junit.Assert.assertTrue
import org.junit.Test

class BuildConfigTest {
    @Test
    fun applicationIdIsTheAppsPackage() {
        assertTrue(BuildConfig.APPLICATION_ID.startsWith("io.github.kebasaa.littlewardrobes"))
    }

    @Test
    fun releaseDateIsAnIsoDate() {
        assertTrue(BuildConfig.RELEASE_DATE, Regex("""\d{4}-\d{2}-\d{2}""").matches(BuildConfig.RELEASE_DATE))
    }
}
