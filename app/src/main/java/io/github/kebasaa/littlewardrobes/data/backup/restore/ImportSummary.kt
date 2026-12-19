package io.github.kebasaa.littlewardrobes.data.backup.restore

import io.github.kebasaa.littlewardrobes.data.backup.export.ExportScope
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.merge.MergeReport
import io.github.kebasaa.littlewardrobes.data.merge.RowKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import java.time.Instant

/**
 * A child or a pregnancy in an export.
 *
 * @property child null for a pregnancy.
 * @property names of the child or the expected babies, if they have any.
 */
data class ImportedProfile(val key: ProfileKey, val child: ChildEntity?, val names: List<String>)

/**
 * What an import would do, or has done.
 *
 * @property added records, without counting photos and what the parents do not know as records.
 * @property changed records that look different afterwards.
 * @property photos photos and videos whose files are copied from the export.
 * @property conflicts values that were changed here and in the file without knowing of each other. The one that
 *   is not shown is kept in `SyncConflict`.
 * @property missingMedia photos and videos that are neither in the file nor on this phone.
 * @property damagedMedia the same, but the file has a damaged version of them.
 */
data class ImportCounts(
    val added: Int = 0,
    val changed: Int = 0,
    val photos: Int = 0,
    val conflicts: Int = 0,
    val missingMedia: Int = 0,
    val damagedMedia: Int = 0,
) {
    val isNothing: Boolean get() = added + changed + photos + conflicts == 0
}

/**
 * What the user is told before anything is changed.
 *
 * @property exportedAt null if the file does not say it in a way this app can read.
 * @property isNewPhone there is nothing here yet with which the file would be merged.
 * @property counts if what was [deletedHere] stays away.
 * @property countsWithDeleted if it comes back.
 * @property deletedHere the children and pregnancies in the file that were deleted for good on this phone.
 */
data class ImportSummary(
    val scope: ExportScope.Kind,
    val exportedAt: Instant?,
    val profiles: List<ImportedProfile>,
    val isNewPhone: Boolean,
    val counts: ImportCounts,
    val countsWithDeleted: ImportCounts,
    val deletedHere: List<ImportedProfile>,
)

/**
 * An import that is finished.
 *
 * @property broughtBack of those that had been deleted for good on this phone.
 * @property leftOut the same, but the user did not want them back.
 * @property photoReminders whether the file has turned on a photo reminder. The same for [sizeReminders].
 * @property isReminderLost whether the size and birth reminders could not be set as they are in the file.
 */
data class ImportReport(
    val counts: ImportCounts,
    val broughtBack: List<ImportedProfile> = emptyList(),
    val leftOut: List<ImportedProfile> = emptyList(),
    val photoReminders: Boolean = false,
    val sizeReminders: Boolean = false,
    val isReminderLost: Boolean = false,
)

/** The children that are born and the pregnancies that are not over by a birth, as the app shows them. */
internal fun profilesIn(content: ImportContent, tables: SyncedTables): List<ImportedProfile> {
    val live = content.rows.filter { it.row.deletedAt == null }
    val children = live.filter { it.table == Tables.CHILD }.map { tables.children.rowOf(it.row) }
    val pregnancies = live.filter { it.table == Tables.PREGNANCY }.map { tables.pregnancies.rowOf(it.row) }
    return children.filter { it.birthDate != null }.sortedBy { it.sortOrder }.map { child ->
        ImportedProfile(ProfileKey(ProfileKind.CHILD, child.id), child, listOfNotNull(child.name))
    } + pregnancies.filter { it.status != PregnancyStatus.BORN }.map { pregnancy ->
        val babies = children.filter { it.pregnancyId == pregnancy.id && it.birthDate == null && it.archivedAt == null }
        ImportedProfile(
            key = ProfileKey(ProfileKind.PREGNANCY, pregnancy.id),
            child = null,
            names = babies.sortedBy { it.babyIndex }.mapNotNull { it.name?.ifBlank { null } },
        )
    }
}

internal fun RowKey.asProfile(): ProfileKey? = when (table) {
    Tables.CHILD -> ProfileKey(ProfileKind.CHILD, id)
    Tables.PREGNANCY -> ProfileKey(ProfileKind.PREGNANCY, id)
    else -> null
}

/** The records in the report as the parents would count them. */
internal fun List<RowKey>.countRecords(): Int = count { it.table !in NotRecords }

private val NotRecords = setOf(Tables.HOUSEHOLD, Tables.DEVICE, Tables.MEDIA_ASSET, Tables.MEDIA_LINK)

/** The rows that are new or different after the merge. */
internal val MergeReport.news: Set<RowKey> get() = (added + changed).toSet()
