package io.github.kebasaa.littlewardrobes.data.media

import android.webkit.MimeTypeMap
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import java.util.Locale

/** Videos are shown with a still frame and a play symbol; everything else is an image. */
val MediaAssetEntity.isVideo: Boolean
    get() = mimeType.startsWith(VIDEO)

internal const val IMAGE = "image/"
internal const val VIDEO = "video/"

/**
 * [declared] in lower case and without parameters, or null if it does not name one image or video
 * type (`image/` with a star, `application/octet-stream`, nothing).
 */
internal fun mediaTypeOrNull(declared: String?): String? {
    val type = declared?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT) ?: return null
    return type.takeIf { (it.startsWith(IMAGE) || it.startsWith(VIDEO)) && !it.endsWith("*") }
}

/** The file name extension for [mimeType], without the dot. */
internal fun extensionFor(mimeType: String): String = when (mimeType) {
    // What phones produce, so that it does not depend on the Android version.
    "image/jpeg" -> "jpg"
    "image/png" -> "png"
    "image/webp" -> "webp"
    "image/gif" -> "gif"
    "image/heic" -> "heic"
    "image/heif" -> "heif"
    "image/avif" -> "avif"
    "video/mp4" -> "mp4"
    "video/quicktime" -> "mov"
    "video/3gpp" -> "3gp"
    "video/webm" -> "webm"
    "video/x-matroska" -> "mkv"
    else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "bin"
}
