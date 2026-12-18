package io.github.kebasaa.littlewardrobes.reference.sizes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvTableTest {
    private val columns = listOf("a", "b")

    private fun parse(text: String) = CsvTable.parse("test.csv", text, columns).rows

    private fun assertFails(message: String, block: () -> Unit) {
        val error = assertThrows(IllegalArgumentException::class.java) { block() }
        assertTrue("Unexpected message: ${error.message}", error.message.orEmpty().contains(message))
    }

    @Test
    fun readsQuotedFieldsAndWindowsLineEnds() {
        val rows = parse("a,b\r\n\"one, \"\"two\"\"\",2\r\n\r\nthree,\r\n")

        assertEquals(2, rows.size)
        assertEquals("one, \"two\"", rows[0].text("a"))
        assertEquals(2, rows[0].int("b"))
        assertEquals("three", rows[1].text("a"))
        assertNull(rows[1].textOrNull("b"))
    }

    @Test
    fun readsTheLastLineWithoutALineEnd() {
        assertEquals("2", parse("a,b\n1,2").single().text("b"))
    }

    @Test
    fun readsLists() {
        val row = parse("a,b\nx; y;z,\n").single()

        assertEquals(listOf("x", "y", "z"), row.list("a"))
        assertEquals(emptyList<String>(), row.list("b"))
    }

    @Test
    fun rejectsBrokenFiles() {
        assertFails("empty file") { parse("") }
        assertFails("no rows") { parse("a,b\n") }
        assertFails("the header is") { parse("a,c\n1,2\n") }
        assertFails("line 3: 3 fields") { parse("a,b\n1,2\n1,2,3\n") }
        assertFails("a quote is not closed") { parse("a,b\n\"1,2\n") }
    }

    @Test
    fun rejectsWrongValues() {
        val row = parse("a,b\nx;;y,-1\n").single()

        assertFails("line 2: a has an empty entry") { row.list("a") }
        assertFails("a is not a whole number") { row.int("a") }
        assertFails("b is negative") { row.int("b") }
        assertFails("b is empty") { parse("a,b\n1,\n").single().int("b") }
        assertFails("twice") { parse("a,b\nx;x,\n").single().list("a") }
    }
}
