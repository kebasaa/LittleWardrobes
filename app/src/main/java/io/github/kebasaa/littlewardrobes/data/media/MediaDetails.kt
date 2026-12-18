package io.github.kebasaa.littlewardrobes.data.media

import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import java.io.File
import java.io.IOException
import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** What a photo or video file says about itself. Anything but the type may be unknown. */
internal data class MediaDetails(
    val mimeType: String,
    /** As displayed, i.e. after the rotation noted in the file. */
    val width: Int? = null,
    val height: Int? = null,
    /** In the local time of the place where it was taken (photo) or of this phone (video). */
    val takenAt: LocalDateTime? = null,
    val durationMs: Long? = null,
)

/**
 * Reads [file]. The content decides on the type of a picture; [declaredType], from the app that
 * offered the file, counts if the content is not recognised. Returns null if it is neither an image
 * nor a video. Missing or broken metadata is normal and only leaves the values null.
 */
internal fun readMediaDetails(file: File, declaredType: String?): MediaDetails? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    val type = mediaTypeOrNull(bounds.outMimeType) ?: mediaTypeOrNull(declaredType)
    if (type != null && type.startsWith(IMAGE)) return pictureDetails(file, type, bounds)

    val video = videoDetails(file, type)
    return video.details.takeIf { type != null || video.recognised }
}

// The androidx version would be another library; the platform one reads all that is needed here.
@SuppressLint("ExifInterface")
private fun pictureDetails(file: File, type: String, bounds: BitmapFactory.Options): MediaDetails {
    val exif = try {
        ExifInterface(file.path)
    } catch (e: IOException) {
        null
    } catch (e: RuntimeException) {
        null // A damaged file.
    }
    val orientation = exif?.getAttributeInt(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_UNDEFINED,
    )
    val turned = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
        orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
        orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
        orientation == ExifInterface.ORIENTATION_TRANSVERSE
    val width = bounds.outWidth.takeIf { it > 0 }
    val height = bounds.outHeight.takeIf { it > 0 }
    return MediaDetails(
        mimeType = type,
        width = if (turned) height else width,
        height = if (turned) width else height,
        // TAG_DATETIME is left out: it is the date of the last change, not of the photo.
        takenAt = photoTimeOrNull(exif?.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
            ?: photoTimeOrNull(exif?.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)),
    )
}

private class VideoDetails(val details: MediaDetails, val recognised: Boolean)

private fun videoDetails(file: File, declaredType: String?): VideoDetails {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(file.path)
        fun number(key: Int): Long? = retriever.extractMetadata(key)?.toLongOrNull()

        val contentType = mediaTypeOrNull(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE))
            ?.takeIf { it.startsWith(VIDEO) }
        val rotation = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
        val turned = rotation == 90L || rotation == 270L
        val width = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toInt()?.takeIf { it > 0 }
        val height = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toInt()?.takeIf { it > 0 }
        return VideoDetails(
            details = MediaDetails(
                mimeType = declaredType ?: contentType ?: UNKNOWN_VIDEO,
                width = if (turned) height else width,
                height = if (turned) width else height,
                takenAt = videoTimeOrNull(
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE),
                    ZoneId.systemDefault(),
                ),
                durationMs = number(MediaMetadataRetriever.METADATA_KEY_DURATION)?.takeIf { it > 0 },
            ),
            recognised = contentType != null,
        )
    } catch (e: RuntimeException) {
        // Not a video, or a format this phone cannot read.
        return VideoDetails(MediaDetails(declaredType ?: UNKNOWN_VIDEO), recognised = false)
    } finally {
        try {
            retriever.release()
        } catch (e: IOException) {
            // Nothing left to release.
        }
    }
}

private const val UNKNOWN_VIDEO = "video/mp4"

private val photoTime = Regex("""(\d{4})[:\-/](\d{2})[:\-/](\d{2})[ T](\d{2}):(\d{2}):(\d{2})""")
private val videoTime = Regex("""(\d{4})-?(\d{2})-?(\d{2})T(\d{2}):?(\d{2}):?(\d{2})(?:\.\d+)?Z""")

/** The EXIF form `2026:12:18 09:30:00`, or null if it is missing or makes no sense. */
internal fun photoTimeOrNull(text: String?): LocalDateTime? = timeOrNull(text, photoTime, firstYear = 1900)

/**
 * The form `20261218T083000.000Z`, converted to [zone], because videos note the time in UTC. Null
 * if it is missing or if the camera left the start of its calendar there (1904 or 1970).
 */
internal fun videoTimeOrNull(text: String?, zone: ZoneId): LocalDateTime? =
    timeOrNull(text, videoTime, firstYear = 1971)
        ?.atOffset(ZoneOffset.UTC)
        ?.atZoneSameInstant(zone)
        ?.toLocalDateTime()

private fun timeOrNull(text: String?, form: Regex, firstYear: Int): LocalDateTime? {
    // Some cameras pad the text with spaces or zero characters.
    val match = form.matchEntire(text?.trim { it <= ' ' } ?: return null) ?: return null
    val (year, month, day, hour, minute, second) = match.destructured
    if (year.toInt() < firstYear) return null
    return try {
        LocalDateTime.of(year.toInt(), month.toInt(), day.toInt(), hour.toInt(), minute.toInt(), second.toInt())
    } catch (e: DateTimeException) {
        null
    }
}
