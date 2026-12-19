package io.github.kebasaa.littlewardrobes.data.backup.export

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ExportFormatTest {
    private fun nameFor(kind: ExportScope.Kind, name: String): String =
        exportFileName(kind, name, LocalDate.of(2026, 12, 18))

    @Test
    fun theFileNameSaysWhatIsInIt() {
        assertEquals("littlewardrobes-export-household-2026-12-18.zip", nameFor(ExportScope.Kind.HOUSEHOLD, ""))
        assertEquals("littlewardrobes-export-anna-2026-12-18.zip", nameFor(ExportScope.Kind.CHILD, "Anna"))
        assertEquals("littlewardrobes-export-child-2026-12-18.zip", nameFor(ExportScope.Kind.CHILD, ""))
        assertEquals("littlewardrobes-export-pregnancy-2026-12-18.zip", nameFor(ExportScope.Kind.PREGNANCY, " "))
    }

    /** Some places do not take every character, and a slash would even be a folder. */
    @Test
    fun theFileNameHasOnlyLettersAndDigitsOfTheName() {
        assertEquals(
            "littlewardrobes-export-zoé-anne-marie-2026-12-18.zip",
            nameFor(ExportScope.Kind.CHILD, " Zoé/Anne-Marie: \"?\" "),
        )
        assertEquals(
            "littlewardrobes-export-${"a".repeat(40)}-2026-12-18.zip",
            nameFor(ExportScope.Kind.CHILD, "a".repeat(200)),
        )
    }

    @Test
    fun csvQuotesOnlyWhatNeedsIt() {
        val values = listOf("plain", "a,b", "say \"hi\"", "two\nlines", "", null, "Zoé 日本", " spaces ")

        val line = csvLine(values)

        assertEquals("plain,\"a,b\",\"say \"\"hi\"\"\",\"two\nlines\",\"\",,Zoé 日本, spaces \r\n", line)
        assertEquals(listOf(values), parseCsv(line))
    }

    @Test
    fun onlyTheHouseholdHasNoId() {
        assertThrows(IllegalArgumentException::class.java) { ExportScope(ExportScope.Kind.CHILD) }
        assertThrows(IllegalArgumentException::class.java) { ExportScope(ExportScope.Kind.HOUSEHOLD, "id") }
    }

    /** A newer version of the app may write more into the manifest. */
    @Test
    fun theManifestCanBeReadAgain() {
        val manifest = ExportManifest(
            appVersion = "0.1",
            appVersionCode = 1,
            schemaVersion = 2,
            exportedAt = "2026-12-18T09:30:00Z",
            scope = ExportScope(ExportScope.Kind.CHILD, "anna", withPregnancy = true),
            tables = listOf(ExportedTable("Child", 1)),
            leftOutTables = listOf(LeftOutTable("Device", "reason")),
            files = listOf(ExportedFile("README.md", 3, "abc")),
            media = emptyList(),
            missingMedia = listOf(
                ExportedMedia("asset", "abc", "image/jpeg", records = listOf(MediaUse("Child", "anna", "PICTURE"))),
            ),
        )
        val text = manifest.toJson()

        assertEquals(manifest, ExportManifest.parse(text))
        assertEquals(manifest, ExportManifest.parse(text.replaceFirst("{", "{ \"new\": true,")))
    }
}
