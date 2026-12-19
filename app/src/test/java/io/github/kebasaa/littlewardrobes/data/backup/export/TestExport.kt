package io.github.kebasaa.littlewardrobes.data.backup.export

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipInputStream

/**
 * A place to export to, in memory.
 *
 * @param room in bytes; writing more fails, as on a full drive.
 * @param keeps how many of the bytes are there afterwards: a place that loses some without saying so.
 * @param onWrite called before each block.
 */
internal class MemoryTarget(
    private val room: Int = Int.MAX_VALUE,
    private val keeps: Int = Int.MAX_VALUE,
    private val canDelete: Boolean = true,
    private val name: String? = "export.zip",
    override val address: String = "memory",
    private val onWrite: () -> Unit = {},
) : ExportTarget {
    private val written = ByteArrayOutputStream()

    /** Also after [delete]. */
    val content: ByteArray get() = written.toByteArray()

    var isDeleted = false
        private set

    override fun fileName(): String? = name

    override fun openOutput(): OutputStream = object : OutputStream() {
        override fun write(byte: Int) = write(byteArrayOf(byte.toByte()), 0, 1)

        override fun write(source: ByteArray, offset: Int, length: Int) {
            onWrite()
            if (length > room - written.size()) throw IOException("Full")
            written.write(source, offset, length)
        }
    }

    override fun openInput(): InputStream {
        if (isDeleted) throw FileNotFoundException("Deleted")
        return ByteArrayInputStream(content.copyOf(minOf(content.size, keeps)))
    }

    override fun delete(): Boolean {
        isDeleted = canDelete
        return canDelete
    }

    /** Whether [keepAccess] was called, and [releaseAccess] not yet. */
    var isAccessKept = false
        private set

    override fun keepAccess() {
        isAccessKept = true
    }

    override fun releaseAccess() {
        isAccessKept = false
    }

    /** Whether the file could pass for a whole ZIP: it has the list of its content, which comes at the end. */
    fun looksComplete(): Boolean = content.contains(byteArrayOf(0x50, 0x4B, 0x05, 0x06))
}

/** The files in a ZIP, in order. */
internal fun unzip(content: ByteArray): Map<String, ByteArray> {
    val files = linkedMapOf<String, ByteArray>()
    ZipInputStream(ByteArrayInputStream(content)).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            check(files.put(entry.name, zip.readBytes()) == null) { "Twice in the ZIP: ${entry.name}" }
        }
    }
    return files
}

internal fun ByteArray.contains(other: ByteArray): Boolean =
    (0..size - other.size).any { start -> other.indices.all { this[start + it] == other[it] } }

/** Reads RFC 4180 and nothing else, with an empty field as null and `""` as an empty text. */
internal fun parseCsv(text: String): List<List<String?>> {
    val lines = mutableListOf<List<String?>>()
    var line = mutableListOf<String?>()
    var position = 0
    while (position < text.length) {
        if (text[position] == '"') {
            val value = StringBuilder()
            position++
            while (true) {
                if (text[position] != '"') {
                    value.append(text[position])
                    position++
                } else if (text.getOrNull(position + 1) == '"') {
                    value.append('"')
                    position += 2
                } else {
                    position++
                    break
                }
            }
            line.add(value.toString())
        } else {
            val end = text.indexOfAny(charArrayOf(',', '\r', '\n', '"'), position)
            check(end >= 0) { "The last line has no end" }
            line.add(text.substring(position, end).ifEmpty { null })
            position = end
        }
        if (text[position] == ',') {
            position++
        } else {
            check(text.startsWith("\r\n", position)) { "No field ends at $position" }
            position += 2
            lines.add(line)
            line = mutableListOf()
        }
    }
    check(line.isEmpty()) { "The last line has no end" }
    return lines
}
