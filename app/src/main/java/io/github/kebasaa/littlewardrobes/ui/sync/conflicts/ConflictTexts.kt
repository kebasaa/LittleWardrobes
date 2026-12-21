package io.github.kebasaa.littlewardrobes.ui.sync.conflicts

import android.content.Context
import android.content.res.Resources
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncMeta
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import io.github.kebasaa.littlewardrobes.data.sync.protocol.OpenConflict
import io.github.kebasaa.littlewardrobes.domain.merge.MergeRules
import io.github.kebasaa.littlewardrobes.domain.merge.RowVersion
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneNames
import io.github.kebasaa.littlewardrobes.ui.children.childLabel
import io.github.kebasaa.littlewardrobes.ui.growth.formatDate
import io.github.kebasaa.littlewardrobes.ui.milestones.record.achievedText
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

/**
 * Puts [OpenConflict]s into words, from the records they belong to. Informational only: values are shown as they
 * were entered.
 */
class ConflictTexts(private val context: Context, private val database: AppDatabase) {
    private val resources: Resources get() = context.resources
    private val milestoneNames by lazy { MilestoneNames(context) }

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
            else -> titleOf(conflict, childName) to fieldLabel(conflict.field)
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

    private suspend fun titleOf(conflict: OpenConflict, childName: String?): String {
        val row = conflict.row
        fun ofChild(what: String): String =
            if (childName == null) what else resources.getString(R.string.sync_what_of, childName, what)
        fun dated(id: Int): String = ofChild(resources.getString(id, row.dateOf("date")?.let(::formatDate).orEmpty()))
        return when (conflict.table) {
            Tables.CHILD -> childName ?: string(R.string.sync_what_record)
            Tables.MEASUREMENT -> dated(R.string.sync_what_measurement)
            Tables.CLOTHING_SIZE_RECORD -> dated(R.string.sync_what_size_record)
            Tables.TIMELINE_EVENT -> dated(R.string.sync_what_event)
            Tables.SIZE_OVERRIDE -> ofChild(string(R.string.sync_what_size_override))
            Tables.INVENTORY_CATEGORY, Tables.INVENTORY_ITEM, Tables.INVENTORY_LINE ->
                ofChild(string(R.string.sync_what_inventory))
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

    private fun fieldLabel(field: String): String = string(
        when (field) {
            "name", "customName" -> R.string.sync_field_name
            "birthDate" -> R.string.sync_field_birth_date
            "gender" -> R.string.sync_field_gender
            "note", "notes" -> R.string.sync_field_note
            "haveCount" -> R.string.sync_field_have
            "wantCount" -> R.string.sync_field_want
            "heightCm" -> R.string.sync_field_height
            "weightKg" -> R.string.sync_field_weight
            "headCm" -> R.string.sync_field_head
            "date" -> R.string.sync_field_date
            "title" -> R.string.sync_field_title
            "description" -> R.string.sync_field_description
            "caption" -> R.string.sync_field_caption
            MergeRules.ARCHIVED_AT -> R.string.sync_field_archived
            "dueDate" -> R.string.sync_field_due_date
            "babyCount" -> R.string.sync_field_baby_count
            "sizeKey" -> R.string.sync_field_size
            MergeRules.Pregnancy.name -> R.string.sync_field_pregnancy
            MergeRules.Neutral.name -> R.string.sync_field_neutral
            else -> R.string.sync_field_other
        },
    )

    private fun valueText(conflict: OpenConflict, value: JsonElement, child: ChildEntity?): String = when {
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
        conflict.field == "gender" -> when ((value as? JsonPrimitive)?.contentOrNull) {
            "GIRL" -> string(R.string.child_label_girl)
            "BOY" -> string(R.string.child_label_boy)
            "NEUTRAL" -> string(R.string.child_label_neutral)
            else -> plainText(value)
        }
        else -> plainText(value)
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
