package io.github.kebasaa.littlewardrobes.data.backup.export

import java.io.BufferedOutputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Passes on what is written, counts it and computes its SHA-256. [close] closes [output] too. */
internal class HashingOutput(private val output: OutputStream) : OutputStream() {
    private val digest = MessageDigest.getInstance("SHA-256")

    var bytes = 0L
        private set

    override fun write(byte: Int) = write(byteArrayOf(byte.toByte()), 0, 1)

    override fun write(source: ByteArray, offset: Int, length: Int) {
        output.write(source, offset, length)
        digest.update(source, offset, length)
        bytes += length
    }

    override fun flush() = output.flush()

    override fun close() = output.close()

    /** In lower-case hex. Only once, at the end. */
    fun sha256(): String = digest.digest().toHexString()
}

/**
 * Writes the files of an export into a ZIP one after the other, without holding any of them in memory, and
 * notes size and checksum of each in [files].
 *
 * There is no `close` on purpose: closing a `ZipOutputStream` completes it, also after an error or if the user
 * cancelled, and the file would then look whole. [finish] is called only when everything is in it.
 */
internal class ExportZip(output: OutputStream) {
    private val zip = ZipOutputStream(BufferedOutputStream(output, BUFFER_BYTES))
    private val added = mutableListOf<ExportedFile>()

    val files: List<ExportedFile> get() = added

    /** @param compress false for photos and videos, which would only take longer and not get smaller. */
    inline fun add(path: String, compress: Boolean = true, write: (OutputStream) -> Unit): ExportedFile {
        val content = begin(path, compress)
        write(content)
        return end(path, content)
    }

    fun add(path: String, text: String) {
        add(path) { it.write(text.encodeToByteArray()) }
    }

    fun begin(path: String, compress: Boolean): HashingOutput {
        zip.setLevel(if (compress) Deflater.DEFAULT_COMPRESSION else Deflater.NO_COMPRESSION)
        zip.putNextEntry(ZipEntry(path))
        return HashingOutput(zip)
    }

    fun end(path: String, content: HashingOutput): ExportedFile {
        zip.closeEntry()
        return ExportedFile(path, content.bytes, content.sha256()).also { added += it }
    }

    fun finish() {
        zip.finish()
        zip.flush()
    }

    private companion object {
        const val BUFFER_BYTES = 64 * 1_024
    }
}
