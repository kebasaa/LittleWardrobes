package io.github.kebasaa.littlewardrobes.data.backup.export

import java.time.LocalDate
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// What is in an export besides the tables (work_plan.md B9). The names of the properties and of the choices
// are stored in files that people keep for years: never rename one. Add new ones with a default value.

/** Where things are in the ZIP file. The photos and videos are at `media/<yyyy>/<sha256>.<ext>`. */
object ExportPaths {
    /** Written last: a file without it is not complete. */
    const val MANIFEST = "manifest.json"
    const val README = "README.md"
    const val SCHEMA = "SCHEMA.md"
    const val DATABASE = "data/littlewardrobes.sqlite"

    /** [ExportedSettings], only for the whole household. */
    const val SETTINGS = "data/settings.json"
    const val MEDIA = "media/"

    fun json(table: String): String = "data/json/$table.json"

    fun csv(table: String): String = "data/csv/$table.csv"
}

/**
 * What to export (DATA-05).
 *
 * @property id of the child or the pregnancy, null for the household.
 * @property withPregnancy for a child: also the pregnancy it is linked to, which holds the mother's data too.
 */
@Serializable
data class ExportScope(val kind: Kind, val id: String? = null, val withPregnancy: Boolean = false) {
    @Serializable
    enum class Kind { HOUSEHOLD, CHILD, PREGNANCY }

    init {
        require((kind == Kind.HOUSEHOLD) == (id == null)) { "Only the household has no ID" }
    }

    companion object {
        val Household = ExportScope(Kind.HOUSEHOLD)
    }
}

/** A table in the export. [rows] counts the removed ones too. */
@Serializable
data class ExportedTable(val name: String, val rows: Int)

/** A table of the app that is empty in this export, and why. */
@Serializable
data class LeftOutTable(val name: String, val reason: String)

/** A file in the ZIP, for checking that it is whole. [sha256] is in lower-case hex. */
@Serializable
data class ExportedFile(val path: String, val bytes: Long, val sha256: String)

/** A record that shows a photo or video. [role]: PICTURE, REPORT, or PROFILE_PICTURE for `Child.photoAssetId`. */
@Serializable
data class MediaUse(val table: String, val id: String, val role: String, val caption: String? = null) {
    companion object {
        const val PROFILE_PICTURE = "PROFILE_PICTURE"
    }
}

/**
 * A photo or video and the records it belongs to.
 *
 * @property sha256 of the original, as the app noted it when the file was added.
 * @property path in the ZIP; null if this phone did not have the file.
 * @property isDamaged the file was changed or damaged on the phone: its content does not have [sha256] any more.
 */
@Serializable
data class ExportedMedia(
    val assetId: String,
    val sha256: String,
    val mimeType: String,
    val originalFileName: String? = null,
    val takenAt: String? = null,
    val path: String? = null,
    val isDamaged: Boolean = false,
    val records: List<MediaUse> = emptyList(),
)

/** `manifest.json` */
@Serializable
data class ExportManifest(
    val format: String = FORMAT,
    /** Raised if an older app could not read the file any more. The tables have [schemaVersion]. */
    val formatVersion: Int = FORMAT_VERSION,
    val appVersion: String,
    val appVersionCode: Int,
    /** The version of the app's database, also the `user_version` of the SQLite file. */
    val schemaVersion: Int,
    /** ISO 8601, in UTC. */
    val exportedAt: String,
    val scope: ExportScope,
    val tables: List<ExportedTable>,
    val leftOutTables: List<LeftOutTable>,
    /** All files in the ZIP except the manifest itself. */
    val files: List<ExportedFile>,
    val media: List<ExportedMedia>,
    /** In the database, but their files were not on this phone: not synced yet, for example. */
    val missingMedia: List<ExportedMedia>,
) {
    fun toJson(): String = json.encodeToString(this)

    companion object {
        const val FORMAT = "littlewardrobes-export"
        const val FORMAT_VERSION = 1

        /** Throws [kotlinx.serialization.SerializationException] if [text] is no manifest. */
        fun parse(text: String): ExportManifest = json.decodeFromString<ExportManifest>(text)
    }
}

/**
 * The choices about the children that are kept on the phone and not in its database. They are part of the backup,
 * since otherwise a new phone would not remind of anything, or remind of what the parents switched off.
 */
@Serializable
data class ExportedSettings(
    /** The children whose size reminder is on (PRED-05). */
    val sizeReminderChildIds: Set<String>,
    val sizeReminderWeeks: Int,
    /** The pregnancies whose reminder around the due date was switched off (PREG-15). */
    val birthRemindersOff: Set<String>,
) {
    fun toJson(): String = json.encodeToString(this)

    companion object {
        fun parse(text: String): ExportedSettings = json.decodeFromString<ExportedSettings>(text)
    }
}

private val json = Json {
    prettyPrint = true
    encodeDefaults = true
    ignoreUnknownKeys = true
}

/**
 * The name to suggest for the file.
 *
 * @param name of the child or the babies; blank if there is none.
 */
fun exportFileName(kind: ExportScope.Kind, name: String, date: LocalDate): String {
    val readable = name.lowercase(Locale.ROOT)
        .map { if (it.isLetterOrDigit()) it else '-' }
        .joinToString("")
        .split('-').filter { it.isNotEmpty() }
        .joinToString("-")
        .take(MAX_NAME)
        .trimEnd('-')
    val scope = if (kind == ExportScope.Kind.HOUSEHOLD) "" else readable
    return "littlewardrobes-export-${scope.ifEmpty { kind.name.lowercase(Locale.ROOT) }}-$date.zip"
}

private const val MAX_NAME = 40
