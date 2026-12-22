package io.github.kebasaa.littlewardrobes.ui.sync.conflicts

import android.content.Context
import android.content.res.Resources
import androidx.annotation.StringRes
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.DueDateBasis
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDomain
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.db.SyncMeta
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import io.github.kebasaa.littlewardrobes.data.sync.protocol.OpenConflict
import io.github.kebasaa.littlewardrobes.domain.merge.MergeRules
import io.github.kebasaa.littlewardrobes.domain.merge.RowVersion
import io.github.kebasaa.littlewardrobes.reference.CatalogueNames
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneNames
import io.github.kebasaa.littlewardrobes.reference.shoes.ShoeSizes
import io.github.kebasaa.littlewardrobes.reference.shoes.label
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import io.github.kebasaa.littlewardrobes.ui.children.childLabel
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.inventory.components.labelRes
import io.github.kebasaa.littlewardrobes.ui.milestones.record.achievedText
import io.github.kebasaa.littlewardrobes.ui.milestones.record.label as domainLabel
import io.github.kebasaa.littlewardrobes.ui.pregnancy.entry.PregnancyValue
import io.github.kebasaa.littlewardrobes.ui.pregnancy.entry.label as entryKindLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * A conflict in words, for parents: "Mia" and "Waving goodbye: Nov 3, 2026, or at about 9 months?".
 *
 * @property title which record it is about.
 * @property question the two values; for a removal, whether to keep the record.
 * @property kept the value that is there now; [other] the one that lost.
 * @property isRemoval one phone removed the record, the other changed it.
 */
data class ConflictText(
    val id: Long,
    val title: String,
    val question: String,
    val kept: String,
    val other: String,
    val isRemoval: Boolean,
)

/** The numbers of a pregnancy entry, by the name of their field. */
private val pregnancyValues = mapOf(
    "motherWeightKg" to PregnancyValue.MOTHER_WEIGHT,
    "bloodPressureSystolic" to PregnancyValue.SYSTOLIC,
    "bloodPressureDiastolic" to PregnancyValue.DIASTOLIC,
    "fundalHeightCm" to PregnancyValue.FUNDAL_HEIGHT,
    "heartRateBpm" to PregnancyValue.HEART_RATE,
    "estimatedWeightG" to PregnancyValue.ESTIMATED_WEIGHT,
    "crownRumpMm" to PregnancyValue.CROWN_RUMP,
    "biparietalMm" to PregnancyValue.BIPARIETAL,
    "headCircumferenceMm" to PregnancyValue.HEAD,
    "abdominalCircumferenceMm" to PregnancyValue.ABDOMINAL,
    "femurLengthMm" to PregnancyValue.FEMUR,
)

/**
 * What a field (or a group of [MergeRules]) is called in the review; null for one that has no name there. Every
 * field that a conflict can be shown for has one (`ConflictTextsTest`); the others are left out by
 * `SyncConflicts.isLeftOut`.
 */
@StringRes
internal fun conflictFieldLabel(table: String, field: String): Int? {
    pregnancyValues[field]?.let { return it.label }
    return when (field) {
        "name", "customName" -> R.string.sync_field_name
        "birthDate" -> R.string.sync_field_birth_date
        "gender" -> R.string.sync_field_gender
        "note", "notes" -> R.string.sync_field_note
        "haveCount" -> R.string.sync_field_have
        "wantCount" -> R.string.sync_field_want
        "heightCm" -> R.string.sync_field_height
        "weightKg" -> R.string.sync_field_weight
        "headCm" -> R.string.sync_field_head
        "footCm" -> R.string.sync_field_foot
        "date" -> R.string.sync_field_date
        "title" -> R.string.sync_field_title
        "description" -> R.string.sync_field_description
        "caption" -> R.string.sync_field_caption
        MergeRules.ARCHIVED_AT -> R.string.sync_field_archived
        "dueDate" -> R.string.sync_field_due_date
        "babyCount" -> R.string.sync_field_baby_count
        "sizeKey" -> R.string.sync_field_size
        "birthWeightG" -> R.string.sync_field_birth_weight
        "birthLengthCm" -> R.string.sync_field_birth_length
        "referenceSex" -> R.string.sync_field_reference
        "sizeSystem" -> R.string.sync_field_size_system
        "fourSeasons" -> R.string.sync_field_four_seasons
        "photoAssetId" -> R.string.sync_field_picture
        "correctedAge" -> R.string.sync_field_corrected_age
        "validFrom" -> R.string.sync_field_valid_from
        "categoryId" -> R.string.sync_field_category
        "illustrationKey" -> R.string.sync_field_drawing
        "season" -> R.string.sync_field_season
        "dueDateBasis" -> R.string.sync_field_due_date_basis
        "status" -> R.string.sync_field_status
        "endDate" -> R.string.sync_field_end_date
        "kind" -> R.string.sync_field_entry_kind.takeIf { table == Tables.PREGNANCY_ENTRY }
        "provider" -> R.string.sync_field_provider
        "position" -> R.string.sync_field_position
        "domain" -> R.string.sync_field_domain
        MergeRules.Pregnancy.name -> R.string.sync_field_pregnancy
        MergeRules.Neutral.name -> R.string.sync_field_neutral
        MergeRules.Achieved.name -> R.string.sync_field_date
        else -> null
    }
}

/** The unit of a number that the review shows with it; null where the label has it or there is none. */
@StringRes
private fun unitOf(field: String): Int? = pregnancyValues[field]?.unit ?: when (field) {
    "birthWeightG" -> R.string.pregnancy_unit_g
    "birthLengthCm" -> R.string.pregnancy_unit_cm
    else -> null
}

/**
 * Puts [OpenConflict]s into words, from the records they belong to. Informational only: values are shown as they
 * were entered.
 */
class ConflictTexts(private val context: Context, private val database: AppDatabase) {
    private val resources: Resources get() = context.resources
    private val milestoneNames by lazy { MilestoneNames(context) }
    private val catalogueNames by lazy { CatalogueNames(context) }
    private val sizeSlots by lazy { SizeSlots.load(context.assets) }
    private val shoeSizes by lazy { ShoeSizes.load(context.assets) }

    suspend fun textOf(conflict: OpenConflict, today: LocalDate): ConflictText {
        val row = conflict.row
        val child = (row.textOf("childId") ?: row.id.takeIf { conflict.table == Tables.CHILD })
            ?.let { database.childDao().findById(it) }
        val childName = child?.let { childLabel(resources, it, null, today) }
        val isRemoval = conflict.field == SyncMeta.DELETED_AT
        val (title, label) = when (conflict.table) {
            // The milestone is what changed: "Mia" and "Waving goodbye: …".
            Tables.MILESTONE_RECORD ->
                (childName ?: string(R.string.sync_what_record)) to milestoneName(row.textOf("definitionKey"))
            else -> titleOf(conflict, child, childName) to
                string(conflictFieldLabel(conflict.table, conflict.field) ?: R.string.sync_field_other)
        }
        val kept = valueText(conflict, conflict.kept, child)
        val other = valueText(conflict, conflict.other, child)
        val question = if (isRemoval) {
            resources.getString(R.string.sync_conflict_removed_question, title)
        } else {
            resources.getString(R.string.sync_conflict_question, label, kept, other)
        }
        return ConflictText(conflict.id, title, question, kept, other, isRemoval)
    }

    /** "Mia was deleted on another phone. Delete it on this phone too?" */
    suspend fun deletionOf(profile: ProfileKey, today: LocalDate): String {
        val name = when (profile.kind) {
            ProfileKind.CHILD ->
                database.childDao().findById(profile.id)?.let { childLabel(resources, it, null, today) }
            ProfileKind.PREGNANCY -> database.pregnancyDao().findById(profile.id)?.dueDate
                ?.let { resources.getString(R.string.sync_deleted_pregnancy, formatDate(it)) }
        } ?: string(if (profile.kind == ProfileKind.CHILD) R.string.sync_what_record else R.string.sync_what_pregnancy)
        return resources.getString(R.string.sync_deleted_question, name)
    }

    private suspend fun titleOf(conflict: OpenConflict, child: ChildEntity?, childName: String?): String {
        val row = conflict.row
        fun ofChild(what: String): String =
            if (childName == null) what else resources.getString(R.string.sync_what_of, childName, what)
        fun dated(id: Int): String = ofChild(resources.getString(id, row.dateOf("date")?.let(::formatDate).orEmpty()))
        return when (conflict.table) {
            Tables.CHILD -> childName ?: string(R.string.sync_what_record)
            Tables.MEASUREMENT -> dated(R.string.sync_what_measurement)
            Tables.CLOTHING_SIZE_RECORD -> dated(R.string.sync_what_size_record)
            Tables.SHOE_SIZE_RECORD -> dated(R.string.sync_what_shoe_size)
            Tables.TIMELINE_EVENT -> dated(R.string.sync_what_event)
            Tables.SIZE_OVERRIDE -> ofChild(string(R.string.sync_what_size_override))
            Tables.INVENTORY_CATEGORY -> ofChild(
                categoryName(row.textOf("customName"), row.textOf("builtInKey"))
                    ?: string(R.string.sync_what_inventory),
            )
            Tables.INVENTORY_ITEM -> ofChild(
                itemName(row.textOf("customName"), row.textOf("builtInKey")) ?: string(R.string.sync_what_inventory),
            )
            Tables.INVENTORY_LINE -> ofChild(lineText(row, child))
            Tables.INVENTORY_TRANSFER -> string(R.string.sync_what_transfer)
            Tables.PREGNANCY -> string(R.string.sync_what_pregnancy)
            Tables.PREGNANCY_ENTRY ->
                resources.getString(R.string.sync_what_pregnancy_entry, row.dateOf("date")?.let(::formatDate).orEmpty())
            Tables.PREGNANCY_BABY_VALUES -> {
                val entry = row.textOf("entryId")?.let { database.pregnancyEntryDao().findById(it) }
                resources.getString(
                    R.string.sync_what_baby_values,
                    entry?.date?.let(::formatDate).orEmpty(),
                    row.intOf("babyIndex") ?: 1,
                )
            }
            Tables.MILESTONE_DEFINITION ->
                resources.getString(R.string.sync_what_own_milestone, row.textOf("name").orEmpty())
            Tables.MEDIA_LINK -> string(R.string.sync_what_photo)
            Tables.DEVICE -> string(R.string.sync_what_device)
            Tables.HOUSEHOLD -> string(R.string.sync_what_household)
            else -> string(R.string.sync_what_record)
        }
    }

    /** "T-shirt, 68 · 3–6 months, Summer"; without a size and season for the essentials. */
    private suspend fun lineText(row: RowVersion, child: ChildEntity?): String {
        val item = row.textOf("itemId")?.let { database.inventoryItemDao().findById(it) }
            ?.let { itemName(it.customName, it.builtInKey) } ?: string(R.string.sync_what_inventory)
        val size = row.textOf("sizeKey")?.let { sizeText(it, child) } ?: return item
        val season = row.textOf("season")?.let { name -> Season.entries.firstOrNull { it.name == name } }
        return if (season == null) {
            resources.getString(R.string.sync_what_item_size, item, size)
        } else {
            resources.getString(R.string.sync_what_item_season, item, size, string(season.labelRes))
        }
    }

    private fun categoryName(customName: String?, builtInKey: String?): String? =
        customName?.takeIf { it.isNotBlank() }
            ?: builtInKey?.let { key -> catalogueName { catalogueNames.category(key) } }

    private fun itemName(customName: String?, builtInKey: String?): String? =
        customName?.takeIf { it.isNotBlank() }
            ?: builtInKey?.let { key -> catalogueName { catalogueNames.item(key) } }

    private suspend fun milestoneName(definitionKey: String?): String {
        val builtIn = MilestoneRecordEntity.builtInKey("")
        val custom = MilestoneRecordEntity.customKey("")
        return when {
            definitionKey == null -> null
            definitionKey.startsWith(builtIn) -> try {
                milestoneNames.name(definitionKey.removePrefix(builtIn))
            } catch (e: IllegalArgumentException) {
                null // A milestone of a newer version of the app.
            }
            definitionKey.startsWith(custom) ->
                database.milestoneDefinitionDao().findById(definitionKey.removePrefix(custom))?.name
            else -> null
        }?.takeIf { it.isNotBlank() } ?: string(R.string.sync_what_milestone_unknown)
    }

    private suspend fun valueText(conflict: OpenConflict, value: JsonElement, child: ChildEntity?): String = when {
        conflict.field == SyncMeta.DELETED_AT ->
            string(if (value is JsonNull) R.string.sync_conflict_keep_it else R.string.sync_conflict_remove_it)
        conflict.field == MergeRules.Achieved.name ->
            achievedText(resources, achievedOf(value), child?.birthDate)
        conflict.field == MergeRules.ARCHIVED_AT ->
            string(if (value.isEmpty()) R.string.sync_value_not_archived else R.string.sync_value_archived)
        conflict.field == MergeRules.Neutral.name -> neutralText(value)
        conflict.field == MergeRules.Pregnancy.name -> {
            val number = (value as? JsonObject)?.get("babyIndex")?.let { (it as? JsonPrimitive)?.intOrNull }
            val pregnancy = (value as? JsonObject)?.get("pregnancyId")?.let { (it as? JsonPrimitive)?.contentOrNull }
            when {
                pregnancy == null -> string(R.string.sync_value_no_pregnancy)
                else -> resources.getString(R.string.sync_value_baby, number ?: 1)
            }
        }
        value.isEmpty() -> emptyText(conflict.field)
        else -> enumText(conflict.table, conflict.field, value)
            ?: lookedUpText(conflict.field, value, child)
            ?: unitOf(conflict.field)
                ?.let { unit -> resources.getString(R.string.sync_value_unit, plainText(value), string(unit)) }
            ?: plainText(value)
    }

    /** What an empty value means where "nothing" would say too little. */
    private fun emptyText(field: String): String = string(
        when (field) {
            "photoAssetId" -> R.string.sync_value_no_picture
            "illustrationKey" -> R.string.sync_value_usual_drawing
            // Not set: on for a child born early, as the form says.
            "correctedAge" -> R.string.sync_value_on
            else -> R.string.sync_value_empty
        },
    )

    /** A value of a fixed list in the words of the screens; null for any other value. */
    private fun enumText(table: String, field: String, value: JsonElement): String? {
        val name = (value as? JsonPrimitive)?.takeIf { it.isString }?.content
        val id = when (field) {
            "gender" -> when (name) {
                "GIRL" -> R.string.child_label_girl
                "BOY" -> R.string.child_label_boy
                "NEUTRAL" -> R.string.child_label_neutral
                else -> null
            }
            "referenceSex" -> when (name) {
                "GIRL" -> R.string.child_label_girl
                "BOY" -> R.string.child_label_boy
                "BOTH" -> R.string.child_form_reference_both
                else -> null
            }
            "sizeSystem" -> when (name) {
                "EU" -> R.string.child_form_sizes_eu
                "AGE" -> R.string.child_form_sizes_age
                else -> null
            }
            "correctedAge" -> (value as? JsonPrimitive)?.booleanOrNull
                ?.let { if (it) R.string.sync_value_on else R.string.sync_value_off }
            "season" -> Season.entries.firstOrNull { it.name == name }?.labelRes
            "dueDateBasis" -> when (name) {
                DueDateBasis.LAST_PERIOD.name -> R.string.pregnancy_basis_last_period
                DueDateBasis.ULTRASOUND.name -> R.string.pregnancy_basis_ultrasound
                DueDateBasis.OTHER.name -> R.string.pregnancy_basis_other
                else -> null
            }
            "status" -> when (name) {
                PregnancyStatus.ONGOING.name -> R.string.sync_value_ongoing
                PregnancyStatus.BORN.name -> R.string.sync_value_born
                PregnancyStatus.CLOSED.name -> R.string.sync_value_closed
                else -> null
            }
            "kind" -> PregnancyEntryKind.entries
                .firstOrNull { it.name == name && table == Tables.PREGNANCY_ENTRY }?.entryKindLabel
            "domain" -> MilestoneDomain.entries.firstOrNull { it.name == name }?.domainLabel
            "illustrationKey" -> R.string.sync_value_chosen_drawing
            else -> null
        }
        return id?.let { string(it) }
    }

    /** A value that names another record: a size, a category or a photo. Null for any other value. */
    private suspend fun lookedUpText(field: String, value: JsonElement, child: ChildEntity?): String? {
        val text = (value as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
        return when (field) {
            "sizeKey" -> sizeText(text, child)
            "categoryId" -> database.inventoryCategoryDao().findById(text)
                ?.let { categoryName(it.customName, it.builtInKey) } ?: string(R.string.sync_value_unknown_category)
            "photoAssetId" -> database.mediaAssetDao().findById(text)?.takenAt
                ?.let { resources.getString(R.string.sync_value_picture_taken, formatDate(it.toLocalDate())) }
                ?: string(R.string.sync_value_picture)
            else -> null
        }
    }

    /**
     * "74 · 6–9 months", in the child's system first, or a shoe size "EU 24 · UK 7 · US 7.5C"; the key itself for
     * a size this version does not know.
     */
    private fun sizeText(key: String, child: ChildEntity?): String {
        shoeSizes[key]?.let { return it.label(resources) }
        val slot = sizeSlots[key] ?: return key
        val eu = slot.euSize.toString()
        val age = catalogueName { catalogueNames.ageLabel(key) } ?: return eu
        return when (child?.sizeSystem ?: SizeSystem.EU) {
            SizeSystem.EU -> resources.getString(R.string.sync_value_size, eu, age)
            SizeSystem.AGE -> resources.getString(R.string.sync_value_size, age, eu)
        }
    }

    /** A name of the catalogue; null for a key of a newer version of the app. */
    private fun catalogueName(name: () -> String): String? = try {
        name()
    } catch (e: IllegalArgumentException) {
        null
    }

    private fun neutralText(value: JsonElement): String {
        val fields = value as? JsonObject ?: return plainText(value)
        val isNeutral = (fields["isNeutral"] as? JsonPrimitive)?.booleanOrNull == true
        val count = (fields["neutralCount"] as? JsonPrimitive)?.intOrNull
        return when {
            !isNeutral -> string(R.string.sync_value_not_neutral)
            count == null -> string(R.string.sync_value_neutral_all)
            else -> resources.getQuantityString(R.plurals.sync_value_neutral_count, count, count)
        }
    }

    /** A value as it was entered; a day or a moment in the local way. */
    private fun plainText(value: JsonElement): String {
        if (value.isEmpty()) return string(R.string.sync_value_empty)
        if (value is JsonObject) return value.values.filterNot { it.isEmpty() }.joinToString(", ") { plainText(it) }
        val primitive = value as? JsonPrimitive ?: return value.toString()
        if (!primitive.isString) {
            return primitive.booleanOrNull?.let { string(if (it) R.string.sync_value_yes else R.string.sync_value_no) }
                ?: primitive.content
        }
        val text = primitive.content
        return parseDate(text)?.let(::formatDate)
            ?: parseInstant(text)?.let { formatDate(it.atZone(ZoneId.systemDefault()).toLocalDate()) }
            ?: text
    }

    private fun achievedOf(value: JsonElement): Achieved? {
        val fields = value as? JsonObject ?: return null
        val date = (fields["date"] as? JsonPrimitive)?.contentOrNull?.let(::parseDate)
        val from = (fields["approxAgeMonths"] as? JsonPrimitive)?.intOrNull
        val to = (fields["approxAgeMonthsTo"] as? JsonPrimitive)?.intOrNull
        return when {
            date != null -> Achieved.OnDate(date)
            from != null -> Achieved.AtAge(from, to?.takeIf { it > from })
            else -> null
        }
    }

    private fun string(id: Int): String = resources.getString(id)

    private companion object {
        fun JsonElement.isEmpty(): Boolean =
            this is JsonNull || (this is JsonPrimitive && isString && content.isBlank())

        fun parseDate(text: String): LocalDate? = try {
            LocalDate.parse(text)
        } catch (e: DateTimeParseException) {
            null
        }

        fun parseInstant(text: String): Instant? = try {
            Instant.parse(text)
        } catch (e: DateTimeParseException) {
            null
        }

        fun RowVersion.textOf(field: String): String? =
            (fields[field] as? JsonPrimitive)?.contentOrNull

        fun RowVersion.intOf(field: String): Int? =
            (fields[field] as? JsonPrimitive)?.intOrNull

        fun RowVersion.dateOf(field: String): LocalDate? =
            textOf(field)?.let(::parseDate)
    }
}
