package io.github.kebasaa.littlewardrobes.domain.merge

import io.github.kebasaa.littlewardrobes.data.db.Tables

/** [fields] that count as one value, e.g. because only one of them can be set. [name] stands for them in a conflict. */
data class FieldGroup(val name: String, val fields: List<String>)

/** What is special about a table when two versions of a row are merged (work_plan.md B8 "Merge"). */
data class MergeRules(
    val groups: List<FieldGroup> = emptyList(),
    /**
     * Fields (or groups) for which "empty" is something a parent can have meant, such as "not born yet after
     * all". If it loses, it is a conflict like any other value.
     */
    val meaningfulEmpty: Set<String> = emptySet(),
    /** Whether the user is asked if one phone removed the row while the other one changed it. */
    val asksAboutRemoval: Boolean = true,
    /**
     * A field that, set on one phone, brings the row back from an archiving that the other phone made at the same
     * time while it was still empty. For a child: a birth entered on one phone, while the other one entered the
     * birth of the twin only and so set this baby aside (`PregnancyRepository.recordBirth`).
     */
    val unarchivedBy: String? = null,
) {
    /** The fields that a conflict is about: those of the group with this [name], or the field itself. */
    fun fieldsOf(name: String): List<String> = groups.firstOrNull { it.name == name }?.fields ?: listOf(name)

    companion object {
        /** In every table that has it. Two dates of archiving mean the same. */
        const val ARCHIVED_AT = "archivedAt"

        /** When a milestone was reached: a date or an age, never both. */
        val Achieved = FieldGroup("achieved", listOf("date", "approxAgeMonths", "approxAgeMonthsTo"))

        /** Which baby of which pregnancy a child is. */
        val Pregnancy = FieldGroup("pregnancy", listOf("pregnancyId", "babyIndex"))

        /** Whether clothes are for girls and boys, and how many of them. */
        val Neutral = FieldGroup("neutral", listOf("isNeutral", "neutralCount"))

        private val default = MergeRules()

        private val byTable = mapOf(
            Tables.CHILD to MergeRules(
                listOf(Pregnancy),
                meaningfulEmpty = setOf(Pregnancy.name, "birthDate"),
                unarchivedBy = "birthDate",
            ),
            Tables.INVENTORY_LINE to MergeRules(listOf(Neutral)),
            Tables.MILESTONE_RECORD to MergeRules(listOf(Achieved)),
            // Removed by the cleanup and not by a parent. One that is still needed is restored after the merge.
            Tables.MEDIA_ASSET to MergeRules(asksAboutRemoval = false),
        )

        /** @param table one of [Tables]. */
        fun of(table: String): MergeRules = byTable[table] ?: default
    }
}
