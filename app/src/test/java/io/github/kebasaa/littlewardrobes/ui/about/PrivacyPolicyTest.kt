package io.github.kebasaa.littlewardrobes.ui.about

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The privacy documents stay true to the app (WP-11.7): the policy that About and Google Play link to exists, and
 * every permission in the manifest is explained for the Play Console. Gradle runs the unit tests in the module's
 * folder, so the repository is one level up.
 */
class PrivacyPolicyTest {
    private val repository = File("..")

    @Test
    fun theLinkedPolicyIsInTheRepository() {
        assertTrue(PRIVACY_POLICY_URL.endsWith("/blob/main/PRIVACY.md"))
        assertTrue(File(repository, "PRIVACY.md").isFile)
    }

    @Test
    fun everyPermissionIsInThePlayStoreDocument() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val permissions = Regex("""<uses-permission\s+android:name="android\.permission\.(\w+)"""")
            .findAll(manifest)
            .map { it.groupValues[1] }
            .toList()
        assertTrue(permissions.isNotEmpty())
        val document = File(repository, "docs/play-store.md").readText()
        val missing = permissions.filter { "`$it`" !in document }
        assertTrue("Not in docs/play-store.md: $missing", missing.isEmpty())
    }
}
