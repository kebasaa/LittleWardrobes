package io.github.kebasaa.littlewardrobes.ui.milestones.record

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDefinitionEntity
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDomain
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.repo.achieved
import io.github.kebasaa.littlewardrobes.data.repo.firstDay
import io.github.kebasaa.littlewardrobes.reference.milestones.Milestone
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneCatalogue
import io.github.kebasaa.littlewardrobes.reference.milestones.MilestoneNames
import io.github.kebasaa.littlewardrobes.ui.inventory.catalogue.forSearch
import java.time.LocalDate

/**
 * A milestone that can be recorded: a built-in one or the parents' own. It has neither if another
 * phone recorded one that this phone does not know, or not yet.
 */
data class MilestoneType(
    /** As in `MilestoneRecordEntity.definitionKey`. */
    val definitionKey: String,
    val builtIn: Milestone? = null,
    val own: MilestoneDefinitionEntity? = null,
) {
    val domain: MilestoneDomain? get() = builtIn?.domain ?: own?.domain
    val isArchived: Boolean get() = own?.archivedAt != null
}

/** A row of the Milestones tab: one record, or a milestone without any. */
data class MilestoneEntry(val type: MilestoneType, val record: MilestoneRecordEntity?) {
    val id: String get() = record?.id ?: type.definitionKey
}

private val BUILT_IN = MilestoneRecordEntity.builtInKey("")

/** The milestone with this `MilestoneRecordEntity.definitionKey`. */
internal fun milestoneType(
    definitionKey: String,
    catalogue: MilestoneCatalogue,
    ownMilestones: List<MilestoneDefinitionEntity>,
): MilestoneType =
    if (definitionKey.startsWith(BUILT_IN)) {
        MilestoneType(definitionKey, builtIn = catalogue.milestone(definitionKey.removePrefix(BUILT_IN)))
    } else {
        MilestoneType(
            definitionKey,
            own = ownMilestones.firstOrNull { MilestoneRecordEntity.customKey(it.id) == definitionKey },
        )
    }

/**
 * Every milestone by domain, the built-in ones in the order of the catalogue and then the parents'
 * own, with what the child has reached. What is recorded does not change the order.
 *
 * One recorded twice, e.g. by both parents before a sync, has a row for each record, so that they see
 * both and can remove one. An archived one is there only with its records. Records of milestones
 * that this phone does not know come last.
 */
internal fun milestoneEntries(
    catalogue: MilestoneCatalogue,
    ownMilestones: List<MilestoneDefinitionEntity>,
    records: List<MilestoneRecordEntity>,
    birthDate: LocalDate?,
): List<MilestoneEntry> {
    val recordsByKey = records.groupBy { it.definitionKey }
    val types = MilestoneDomain.entries.flatMap { domain ->
        catalogue.milestonesIn(domain)
            .map { MilestoneType(MilestoneRecordEntity.builtInKey(it.key), builtIn = it) } +
            ownMilestones.filter { it.domain == domain }
                .map { MilestoneType(MilestoneRecordEntity.customKey(it.id), own = it) }
    }
    val known = types.mapTo(HashSet()) { it.definitionKey }
    val unknown = recordsByKey.keys.filter { it !in known }.map { MilestoneType(it) }
    return (types + unknown).flatMap { type ->
        val recorded = recordsByKey[type.definitionKey].orEmpty()
        when {
            recorded.isNotEmpty() ->
                recorded.sortedBy { it.firstDay(birthDate) ?: LocalDate.MAX }.map { MilestoneEntry(type, it) }
            type.isArchived -> emptyList()
            else -> listOf(MilestoneEntry(type, record = null))
        }
    }
}

private fun MilestoneRecordEntity.firstDay(birthDate: LocalDate?): LocalDate? = achieved?.firstDay(birthDate)

/** What the list can be narrowed down to. */
internal enum class MilestoneFilter(@param:StringRes val label: Int, val domain: MilestoneDomain? = null) {
    RECORDED(R.string.milestones_recorded),
    GROSS_MOTOR(MilestoneDomain.GROSS_MOTOR.label, MilestoneDomain.GROSS_MOTOR),
    FINE_MOTOR(MilestoneDomain.FINE_MOTOR.label, MilestoneDomain.FINE_MOTOR),
    LANGUAGE(MilestoneDomain.LANGUAGE.label, MilestoneDomain.LANGUAGE),
    SOCIAL(MilestoneDomain.SOCIAL.label, MilestoneDomain.SOCIAL),
    COGNITIVE(MilestoneDomain.COGNITIVE.label, MilestoneDomain.COGNITIVE),
}

@get:StringRes
internal val MilestoneDomain.label: Int
    get() = when (this) {
        MilestoneDomain.GROSS_MOTOR -> R.string.milestones_domain_gross_motor
        MilestoneDomain.FINE_MOTOR -> R.string.milestones_domain_fine_motor
        MilestoneDomain.LANGUAGE -> R.string.milestones_domain_language
        MilestoneDomain.SOCIAL -> R.string.milestones_domain_social
        MilestoneDomain.COGNITIVE -> R.string.milestones_domain_cognitive
    }

/** The entries for [choice], or all; the recorded ones are not by domain but the latest first. */
internal fun List<MilestoneEntry>.narrowedTo(choice: MilestoneFilter?, birthDate: LocalDate?): List<MilestoneEntry> =
    when {
        choice == null -> this
        choice.domain != null -> filter { it.type.domain == choice.domain }
        else -> filter { it.record != null }
            .sortedByDescending { it.record?.firstDay(birthDate) ?: LocalDate.MIN }
    }

/**
 * The names of the milestones and the search in them. Looking a name up in the resources is slow for
 * every letter typed, so each is looked up once.
 *
 * @param unknown the name of a milestone that this phone does not know.
 */
internal class MilestoneTexts(private val names: MilestoneNames, private val unknown: String) {
    private class BuiltInText(val name: String, val description: String)

    private val builtIn = HashMap<String, BuiltInText>()

    private fun textOf(milestone: Milestone): BuiltInText = builtIn.getOrPut(milestone.key) {
        BuiltInText(names.name(milestone.key), names.description(milestone.key))
    }

    fun nameOf(type: MilestoneType): String =
        type.builtIn?.let { textOf(it).name } ?: type.own?.name?.takeIf { it.isNotBlank() } ?: unknown

    /** What the child does; for the parents' own milestones, their note. */
    fun descriptionOf(type: MilestoneType): String? =
        type.builtIn?.let { textOf(it).description } ?: type.own?.notes?.takeIf { it.isNotBlank() }

    /** The entries with all words of [query] in their name or description, in any writing. */
    fun search(entries: List<MilestoneEntry>, query: String): List<MilestoneEntry> {
        val words = searchWords(query)
        return entries.filter { entry ->
            val text = listOfNotNull(nameOf(entry.type), descriptionOf(entry.type)).joinToString("\n").forSearch()
            words.all { it in text }
        }
    }

    /** The description, if [query] is found only there and the name does not explain the result. */
    fun matchedDescription(type: MilestoneType, query: String): String? {
        val words = searchWords(query)
        val name = nameOf(type).forSearch()
        return if (words.all { it in name }) null else descriptionOf(type)
    }

    private fun searchWords(query: String): List<String> =
        query.forSearch().split(' ', '\n', '\t', '\u00A0').filter { it.isNotEmpty() }
}

@Composable
internal fun rememberMilestoneTexts(): MilestoneTexts {
    val context = LocalContext.current
    val unknown = stringResource(R.string.milestones_unknown)
    return remember(context, unknown) { MilestoneTexts(MilestoneNames(context), unknown) }
}
