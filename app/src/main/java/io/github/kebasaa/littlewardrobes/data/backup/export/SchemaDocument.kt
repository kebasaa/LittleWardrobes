package io.github.kebasaa.littlewardrobes.data.backup.export

import android.database.sqlite.SQLiteDatabase
import io.github.kebasaa.littlewardrobes.data.db.Tables

/**
 * The generated part of `SCHEMA.md`: every table and column of the database as it is. Only the explanations are
 * written by hand ([tableNotes], [columnNotes]); a new column without one is listed all the same.
 */
internal fun schemaOf(copy: DatabaseCopy): String = buildString {
    for (table in copy.tables) {
        append("## ").append(table.name).append("\n\n")
        tableNotes[table.name]?.let { append(it).append("\n\n") }
        append("Rows in this export: ").append(table.rows).append("\n\n")
        append("| Column | Type | Can be empty | Meaning |\n|---|---|---|---|\n")
        for (column in copy.db.columnsOf(table.name)) {
            append("| `").append(column.name).append("`")
            if (column.isKey) append(" (key)")
            append(" | ").append(column.type)
            append(" | ").append(if (column.isRequired) "no" else "yes")
            append(" | ").append(noteOf(table.name, column.name)).append(" |\n")
        }
        append("\n")
    }
    if (copy.leftOut.isNotEmpty()) {
        append("## Tables that are empty in this export\n\n")
        append("The SQLite file has them, but without rows; there is no JSON or CSV file.\n\n")
        copy.leftOut.forEach { append("- `").append(it.name).append("`: ").append(it.reason).append("\n") }
    }
}

private class Column(val name: String, val type: String, val isRequired: Boolean, val isKey: Boolean)

private fun SQLiteDatabase.columnsOf(table: String): List<Column> =
    rawQuery("PRAGMA table_info(`$table`)", null).use { rows ->
        val name = rows.getColumnIndexOrThrow("name")
        val type = rows.getColumnIndexOrThrow("type")
        val required = rows.getColumnIndexOrThrow("notnull")
        val key = rows.getColumnIndexOrThrow("pk")
        buildList {
            while (rows.moveToNext()) {
                add(
                    Column(
                        name = rows.getString(name),
                        type = rows.getString(type),
                        isRequired = rows.getInt(required) != 0,
                        isKey = rows.getInt(key) != 0,
                    ),
                )
            }
        }
    }

private fun noteOf(table: String, column: String): String =
    columnNotes["$table.$column"] ?: columnNotes[column].orEmpty()

private val tableNotes: Map<String, String> = mapOf(
    Tables.HOUSEHOLD to "The family.",
    Tables.DEVICE to "The phones of the household. The fingerprints are public; no key is in the export.",
    Tables.CHILD to "The children, and the babies that are still expected, who have no `birthDate`.",
    Tables.PREGNANCY to "The pregnancies. `Child.pregnancyId` points to them.",
    Tables.PREGNANCY_ENTRY to "Check-ups, ultrasounds, tests and other moments, with the values of the mother.",
    Tables.PREGNANCY_BABY_VALUES to "The values of one baby in an entry.",
    Tables.INVENTORY_CATEGORY to "The categories of clothing and essentials that a child uses.",
    Tables.INVENTORY_ITEM to "The items of a child, for all sizes and seasons.",
    Tables.INVENTORY_LINE to "How many pieces of an item the parents have and want, in one size and season. The CSV " +
        "file has four more columns with the names of the item and its category, the EU size (for shoes the EU shoe " +
        "size) and the age it is for (not for shoes).",
    Tables.INVENTORY_TRANSFER to "The history of copying and moving clothes from one child to another.",
    Tables.MEASUREMENT to "What was measured on a day.",
    Tables.CLOTHING_SIZE_RECORD to "The size a child wears from a day on.",
    Tables.SIZE_OVERRIDE to "A size the parents set in place of the estimated one.",
    Tables.SHOE_SIZE_RECORD to "The shoe size a child wears from a day on, as the parents set it.",
    Tables.MILESTONE_DEFINITION to "The parents' own milestones. They are for all children.",
    Tables.MILESTONE_RECORD to "The milestones a child has reached: on a `date`, or at about `approxAgeMonths`.",
    Tables.TIMELINE_EVENT to "Photos of a child and other events.",
    Tables.MEDIA_ASSET to "The photos and videos. Where each file is in the ZIP: `manifest.json`.",
    Tables.MEDIA_LINK to "Which record a photo or video belongs to.",
    Tables.CHANGE_LOG to "One line for each change of a row, for the sync between phones. Here they also tell which " +
        "rows were deleted for good: those that are named here and are in no table any more.",
    Tables.SYNC_CONFLICT to "What the user decides after a sync: values that lost against a change made on another " +
        "phone at the same time, and profiles that were deleted there.",
    Tables.PHOTO_REMINDER to "The reminders for a new photo that are set on this phone.",
)

/** By `table.column`, or by `column` if it means the same everywhere. */
private val columnNotes: Map<String, String> = mapOf(
    "id" to "The ID of the row, the same on all phones.",
    "householdId" to "`Household.id`",
    "createdAt" to "Timestamp: when the row was added.",
    "updatedAt" to "Timestamp: the last change.",
    "updatedBy" to "The phone that made the last change (`Device.id`).",
    "deletedAt" to "Timestamp: when the row was removed. Empty if it is in use.",
    "fieldClocks" to "JSON object: the timestamp of the last change of each field; one that was never filled in can " +
        "be missing. A key `seen:<phone>` is no field: it is the last change of that phone that the row includes.",
    "childId" to "`Child.id`",
    "pregnancyId" to "`Pregnancy.id`",
    "sortOrder" to "The order in lists.",
    "archivedAt" to "When it was archived: hidden, but kept.",
    "sizeKey" to "The clothing size: `eu68` is EU size 68; for shoes the shoe size: `shoe_eu24` is EU shoe size 24. " +
        "Empty for essentials.",
    "builtInKey" to "The key in the app's catalogue. Empty for the parents' own.",
    "customName" to "The name the parents gave. Empty: the name in the catalogue.",
    "illustrationKey" to "The name of the drawing in the app.",
    "babyIndex" to "Which baby of the pregnancy, from 1.",
    "date" to "The day.",
    "Device.certificateFingerprint" to "Public. Says by which certificate the other phones know this one.",
    "Device.role" to "FULL: the phone may change everything. VIEWER: it only receives the household's records.",
    "Device.roleSetAt" to "When a phone with full access set `role`. Empty: never changed since the pairing.",
    "Child.birthDate" to "Empty for a baby that is still expected.",
    "Child.birthWeightG" to "In g.",
    "Child.birthLengthCm" to "In cm.",
    "Child.referenceSex" to "Which growth curves are shown if `gender` is NEUTRAL.",
    "Child.photoAssetId" to "The profile picture: `MediaAsset.id`.",
    "Child.sizeSystem" to "Which size is shown first: EU or AGE.",
    "Child.fourSeasons" to "1: spring and autumn have a place of their own. 0: not.",
    "Child.dueDate" to "The due date, for the corrected age of a child born early. The due date of the linked " +
        "pregnancy counts first.",
    "Child.correctedAge" to "1: the corrected age is used. 0: not. Empty: used if the child was born before 37 weeks.",
    "Pregnancy.babyCount" to "How many babies.",
    "PregnancyEntry.provider" to "The practitioner or the place.",
    "PregnancyEntry.motherWeightKg" to "In kg.",
    "PregnancyEntry.bloodPressureSystolic" to "In mmHg.",
    "PregnancyEntry.bloodPressureDiastolic" to "In mmHg.",
    "PregnancyEntry.fundalHeightCm" to "In cm.",
    "PregnancyBabyValues.entryId" to "`PregnancyEntry.id`",
    "PregnancyBabyValues.heartRateBpm" to "Beats per minute.",
    "PregnancyBabyValues.estimatedWeightG" to "In g.",
    "PregnancyBabyValues.crownRumpMm" to "In mm.",
    "PregnancyBabyValues.biparietalMm" to "In mm.",
    "PregnancyBabyValues.headCircumferenceMm" to "In mm.",
    "PregnancyBabyValues.abdominalCircumferenceMm" to "In mm.",
    "PregnancyBabyValues.femurLengthMm" to "In mm.",
    "InventoryItem.categoryId" to "`InventoryCategory.id`",
    "InventoryLine.itemId" to "`InventoryItem.id`",
    "InventoryLine.season" to "Empty for essentials.",
    "InventoryLine.haveCount" to "How many there are.",
    "InventoryLine.wantCount" to "How many are wanted.",
    "InventoryLine.isNeutral" to "1: marked as neutral, for girls and boys. 0: not.",
    "InventoryLine.neutralCount" to "How many of the pieces are neutral. Empty: all of them, if `isNeutral` is 1.",
    "InventoryTransfer.fromChildId" to "`Child.id`. In the export of one child, the other one is not in it.",
    "InventoryTransfer.toChildId" to "`Child.id`, as `fromChildId`.",
    "InventoryTransfer.scope" to "JSON object: the sizes, seasons, categories and items.",
    "InventoryTransfer.lineCount" to "How many lines of the inventory were copied or moved.",
    "Measurement.heightCm" to "In cm.",
    "Measurement.weightKg" to "In kg.",
    "Measurement.headCm" to "Head circumference in cm.",
    "Measurement.footCm" to "Length of the foot in cm.",
    "ShoeSizeRecord.sizeKey" to "The shoe size: `shoe_eu24` is EU size 24.",
    "MilestoneRecord.definitionKey" to "`builtin:` and the key in the app's list, or `custom:` and " +
        "`MilestoneDefinition.id`.",
    "MilestoneRecord.approxAgeMonths" to "The age in months, if the day is not known.",
    "MilestoneRecord.approxAgeMonthsTo" to "For \"between … and … months\".",
    "TimelineEvent.measurementId" to "`Measurement.id` of the same day.",
    "MediaAsset.sha256" to "The checksum of the file, also its name in the ZIP.",
    "MediaAsset.byteSize" to "The size of the file in bytes.",
    "MediaAsset.takenAt" to "As the camera noted it, without a time zone.",
    "MediaAsset.durationMs" to "The length of a video in milliseconds.",
    "MediaLink.assetId" to "`MediaAsset.id`",
    "MediaLink.ownerTable" to "The table of the record.",
    "MediaLink.ownerId" to "The `id` of the record in `ownerTable`.",
    "MediaLink.role" to "PICTURE, or REPORT for a photographed paper.",
    "ChangeLog.seq" to "The order on this phone.",
    "ChangeLog.tableName" to "The table of the row.",
    "ChangeLog.rowId" to "The `id` of the row in `tableName`.",
    "ChangeLog.originDevice" to "The phone that made the change.",
    "ChangeLog.hlc" to "Timestamp of the change.",
    "SyncConflict.id" to "Only on this phone.",
    "SyncConflict.field" to "The column, or a name for several that count as one. `erased`: another phone deleted the " +
        "child or pregnancy for good.",
    "SyncConflict.keptValue" to "The value that counts, as JSON.",
    "SyncConflict.otherValue" to "The value that lost, as JSON.",
    "SyncConflict.resolvedAt" to "When the user reviewed it. For `erased`: chose to keep the profile on this phone.",
    "PhotoReminder.intervalDays" to "How often. 30 stands for every month.",
    "PhotoReminder.nextDue" to "Not before this day.",
    "PhotoReminder.enabled" to "1: on. 0: off.",
)
