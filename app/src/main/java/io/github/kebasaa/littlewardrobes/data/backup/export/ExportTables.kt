package io.github.kebasaa.littlewardrobes.data.backup.export

import android.database.DatabaseUtils
import io.github.kebasaa.littlewardrobes.data.db.Tables

/**
 * Which rows of which table an export holds (work_plan.md B9).
 *
 * The tables come from the database itself, and whatever this does not know counts as follows: the backup of
 * the household takes it, so that nothing is lost, and the export of one child leaves it out, so that nothing of
 * others gets in. `ExportTablesTest` fails for a table that is not named here: **decide for each new table.**
 */
internal object ExportTables {
    /** Tables of Room, Android and SQLite themselves. They hold no data. */
    fun isInternal(table: String): Boolean =
        table == ROOM_MASTER || table == ANDROID_METADATA || table.startsWith("sqlite_")

    /** In no export. */
    val never: Map<String, String> = mapOf(
        Tables.SYNC_PEER to "Addresses and sync state of the other phones. They are worthless on another phone, " +
            "which has to be paired anew.",
    )

    /** Only in the backup of the household. */
    val householdOnly: Map<String, String> = mapOf(
        Tables.DEVICE to "The phones belong to the household, not to one child.",
        Tables.CHANGE_LOG to "The history of changes is that of the whole household.",
        Tables.SYNC_CONFLICT to "Kept on the phone for its user to review. Part of the household export.",
        Tables.PHOTO_REMINDER to "A choice of this phone. Part of the household export.",
    )

    /** Why [table] is not in the export of one child. */
    fun reasonToLeaveOut(table: String): String =
        never[table] ?: householdOnly[table] ?: "This version cannot tell which of its rows belong to this child."

    /**
     * The SQL condition for the rows of each table in the [scope] of a child or a pregnancy, always with the
     * removed rows. They are taken along because a merge needs to know that they were removed.
     *
     * A photo, though, is only taken if something that is not removed shows it: one that was first added to the
     * wrong child would otherwise go out with that child's data.
     */
    fun conditions(scope: ExportScope): Map<String, String> {
        val id = DatabaseUtils.sqlEscapeString(requireNotNull(scope.id) { "No condition for the household" })
        val isPregnancy = scope.kind == ExportScope.Kind.PREGNANCY

        // A baby that was born is a child of its own, also if its twin is still expected.
        val children = if (isPregnancy) {
            "SELECT id FROM Child WHERE pregnancyId = $id AND birthDate IS NULL"
        } else {
            "SELECT id FROM Child WHERE id = $id"
        }
        val pregnancies = when {
            isPregnancy -> "SELECT id FROM Pregnancy WHERE id = $id"
            scope.withPregnancy -> "SELECT pregnancyId FROM Child WHERE id = $id"
            else -> "SELECT id FROM Pregnancy WHERE 0"
        }
        // The entries are for all babies, the values are not: a twin is another child.
        val babies = if (isPregnancy) {
            "babyIndex NOT IN (SELECT babyIndex FROM Child " +
                "WHERE pregnancyId = $id AND birthDate IS NOT NULL AND babyIndex IS NOT NULL)"
        } else {
            "babyIndex = (SELECT babyIndex FROM Child WHERE id = $id)"
        }
        val ofChildren = "childId IN ($children)"

        val records = mapOf(
            // Its ID is in every row.
            Tables.HOUSEHOLD to "1",
            Tables.CHILD to "id IN ($children)",
            Tables.PREGNANCY to "id IN ($pregnancies)",
            Tables.PREGNANCY_ENTRY to "pregnancyId IN ($pregnancies)",
            Tables.PREGNANCY_BABY_VALUES to
                "entryId IN (SELECT id FROM PregnancyEntry WHERE pregnancyId IN ($pregnancies)) AND $babies",
            Tables.INVENTORY_CATEGORY to ofChildren,
            Tables.INVENTORY_ITEM to ofChildren,
            Tables.INVENTORY_LINE to ofChildren,
            Tables.INVENTORY_TRANSFER to "fromChildId IN ($children) OR toChildId IN ($children)",
            Tables.MEASUREMENT to ofChildren,
            Tables.CLOTHING_SIZE_RECORD to ofChildren,
            Tables.SIZE_OVERRIDE to ofChildren,
            Tables.SHOE_SIZE_RECORD to ofChildren,
            // The parents' own milestones are for all children. Only those that this child reached.
            Tables.MILESTONE_DEFINITION to
                "('custom:' || id) IN (SELECT definitionKey FROM MilestoneRecord WHERE $ofChildren)",
            Tables.MILESTONE_RECORD to ofChildren,
            Tables.TIMELINE_EVENT to ofChildren,
        )

        fun links(shownOnly: Boolean): String = records.entries.joinToString(" OR ") { (table, condition) ->
            val shown = if (shownOnly) " AND deletedAt IS NULL" else ""
            "(ownerTable = '$table' AND ownerId IN (SELECT id FROM `$table` WHERE ($condition)$shown))"
        }
        return records + mapOf(
            Tables.MEDIA_LINK to links(shownOnly = false),
            Tables.MEDIA_ASSET to
                "id IN (SELECT assetId FROM MediaLink WHERE deletedAt IS NULL AND (${links(shownOnly = true)})) " +
                "OR id IN (SELECT photoAssetId FROM Child WHERE id IN ($children))",
        )
    }

    private const val ROOM_MASTER = "room_master_table"
    const val ANDROID_METADATA = "android_metadata"
}
