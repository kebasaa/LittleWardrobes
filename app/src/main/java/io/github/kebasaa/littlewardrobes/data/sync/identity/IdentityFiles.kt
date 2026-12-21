package io.github.kebasaa.littlewardrobes.data.sync.identity

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Small files of this package: written whole, so a crash leaves the old one or the new one. */
internal object IdentityFiles {
    fun write(file: File, text: String) {
        file.parentFile?.mkdirs()
        val temporary = File(file.parentFile, file.name + ".new")
        temporary.writeText(text)
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
    }
}
