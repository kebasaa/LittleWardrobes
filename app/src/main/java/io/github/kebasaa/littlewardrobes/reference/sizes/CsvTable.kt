package io.github.kebasaa.littlewardrobes.reference.sizes

/**
 * A CSV file from assets/reference: comma-separated, with a header line, fields quoted where
 * needed (RFC 4180). Broken content throws [IllegalArgumentException] naming the file and line,
 * so a mistake in the data fails the tests instead of showing up in the app.
 */
class CsvTable private constructor(val rows: List<CsvRow>) {
    companion object {
        /** Parses [text], whose header must be exactly [columns]. [file] is for error messages. */
        fun parse(file: String, text: String, columns: List<String>): CsvTable {
            val records = records(file, text)
            require(records.isNotEmpty()) { "$file: empty file" }
            val header = records.first().fields
            require(header == columns) { "$file: the header is $header, expected $columns" }
            val rows = records.drop(1).map { record ->
                require(record.fields.size == columns.size) {
                    "$file line ${record.line}: ${record.fields.size} fields, expected ${columns.size}"
                }
                CsvRow(file, record.line, columns.zip(record.fields).toMap())
            }
            require(rows.isNotEmpty()) { "$file: no rows" }
            return CsvTable(rows)
        }

        private class Record(val line: Int, val fields: List<String>)

        private fun records(file: String, text: String): List<Record> {
            val records = mutableListOf<Record>()
            var fields = mutableListOf<String>()
            val field = StringBuilder()
            var quoted = false
            var line = 1
            var recordLine = 1

            fun endRecord() {
                fields.add(field.toString())
                field.clear()
                // A blank line has one empty field.
                if (fields.size > 1 || fields.first().isNotEmpty()) records.add(Record(recordLine, fields))
                fields = mutableListOf()
            }

            var i = 0
            while (i < text.length) {
                val char = text[i]
                when {
                    quoted && char == '"' && text.getOrNull(i + 1) == '"' -> {
                        field.append('"')
                        i++
                    }
                    char == '"' -> quoted = !quoted
                    quoted -> {
                        if (char == '\n') line++
                        field.append(char)
                    }
                    char == ',' -> {
                        fields.add(field.toString())
                        field.clear()
                    }
                    char == '\n' -> {
                        endRecord()
                        line++
                        recordLine = line
                    }
                    // Git may check the files out with Windows line ends.
                    char == '\r' -> Unit
                    else -> field.append(char)
                }
                i++
            }
            require(!quoted) { "$file line $recordLine: a quote is not closed" }
            if (field.isNotEmpty() || fields.isNotEmpty()) endRecord()
            return records
        }
    }
}

/** One line of a [CsvTable]. The accessors throw [IllegalArgumentException] for a wrong value. */
class CsvRow internal constructor(
    private val file: String,
    private val line: Int,
    private val values: Map<String, String>,
) {
    /** The value of [column], null if empty. */
    fun textOrNull(column: String): String? = values.getValue(column).trim().ifEmpty { null }

    fun text(column: String): String = textOrNull(column) ?: fail("$column is empty")

    /** A whole number of at least 0, null if empty. */
    fun intOrNull(column: String): Int? {
        val text = textOrNull(column) ?: return null
        val number = text.toIntOrNull() ?: fail("$column is not a whole number: $text")
        if (number < 0) fail("$column is negative: $text")
        return number
    }

    fun int(column: String): Int = intOrNull(column) ?: fail("$column is empty")

    /** A list separated by semicolons; an empty value is an empty list. */
    fun list(column: String): List<String> {
        val text = textOrNull(column) ?: return emptyList()
        val parts = text.split(';').map { it.trim() }
        if (parts.any { it.isEmpty() }) fail("$column has an empty entry: $text")
        if (parts.distinct().size != parts.size) fail("$column names something twice: $text")
        return parts
    }

    fun fail(message: String): Nothing = throw IllegalArgumentException("$file line $line: $message")
}
