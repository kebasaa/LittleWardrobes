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
import io.github.kebasaa.littlewardrobes.ui.common.forSearch
import io.github.kebasaa.littlewardrobes.ui.common.searchWords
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

/** A row of the Milestones tab: a milestone, with its record if the child has reached it. */
data class MilestoneEntry(val type: MilestoneType, val record: MilestoneRecordEntity?)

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
 * An archived one is there only with its record. Records of milestones that this phone does not know
 * come last.
 */
internal fun milestoneEntries(
    catalogue: MilestoneCatalogue,
    ownMilestones: List<MilestoneDefinitionEntity>,
    records: List<MilestoneRecordEntity>,
): List<MilestoneEntry> {
    val recordsByKey = records.associateBy { it.definitionKey }
    val types = MilestoneDomain.entries.flatMap { domain ->
        catalogue.milestonesIn(domain)
            .map { MilestoneType(MilestoneRecordEntity.builtInKey(it.key), builtIn = it) } +
            ownMilestones.filter { it.domain == domain }
                .map { MilestoneType(MilestoneRecordEntity.customKey(it.id), own = it) }
    }
    val known = types.mapTo(HashSet()) { it.definitionKey }
    val unknown = recordsByKey.keys.filter { it !in known }.map { MilestoneType(it) }
    return (types + unknown)
        .map { MilestoneEntry(it, recordsByKey[it.definitionKey]) }
        .filter { it.record != null || !it.type.isArchived }
}

private fun MilestoneRecordEntity.firstDay(birthDate: LocalDate?): LocalDate? = achieved?.firstDay(birthDate)

/** The tabs of the list: a domain each, by a short name, and at the end what is recorded of all of them. */
internal enum class MilestoneTab(@param:StringRes val label: Int, val domain: MilestoneDomain?) {
    GROSS_MOTOR(R.string.milestones_domain_gross_motor, MilestoneDomain.GROSS_MOTOR),
    FINE_MOTOR(R.string.milestones_tab_fine_motor, MilestoneDomain.FINE_MOTOR),
    LANGUAGE(R.string.milestones_tab_language, MilestoneDomain.LANGUAGE),
    SOCIAL(R.string.milestones_tab_social, MilestoneDomain.SOCIAL),
    COGNITIVE(R.string.milestones_tab_cognitive, MilestoneDomain.COGNITIVE),
    RECORDED(R.string.milestones_recorded, domain = null),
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

/** The entries of a [tab]; those of a domain keep their order, also with a record. */
internal fun List<MilestoneEntry>.on(tab: MilestoneTab, birthDate: LocalDate?): List<MilestoneEntry> =
    if (tab.domain == null) latestFirst(birthDate) else filter { it.type.domain == tab.domain }

/** Those with a record, also of milestones that this phone does not know. */
internal fun List<MilestoneEntry>.latestFirst(birthDate: LocalDate?): List<MilestoneEntry> =
    filter { it.record != null }
        .sortedByDescending { it.record?.firstDay(birthDate) ?: LocalDate.MIN }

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
}

@Composable
internal fun rememberMilestoneTexts(): MilestoneTexts {
    val context = LocalContext.current
    val unknown = stringResource(R.string.milestones_unknown)
    return remember(context, unknown) { MilestoneTexts(MilestoneNames(context), unknown) }
}
