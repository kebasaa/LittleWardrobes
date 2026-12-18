package io.github.kebasaa.littlewardrobes.domain.transfer.suggestions

import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.domain.transfer.TransferScope
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import java.time.LocalDate
import kotlinx.serialization.json.Json

/** How many days "later" lasts. Short, because a baby wears a size for a few weeks only. */
const val LATER_DAYS = 14L

/** Clothes are suggested for an expected baby up to this size (work_plan.md B11). */
private const val LARGEST_SIZE_BEFORE_BIRTH = "eu62"

/** The clothes of one size from an older child for a younger one: what the parents answer about. */
data class HandDown(val fromChildId: String, val toChildId: String, val sizeKey: String)

/**
 * @property pieces how many pieces the family has, at least 1.
 * @property lineIds the lines of the older child's wardrobe that they are in.
 * @property neutralOnly of these lines only the neutral pieces are meant: the two children differ in gender.
 */
data class HandDownSuggestion(
    val handDown: HandDown,
    val pieces: Int,
    val lineIds: List<String>,
    val neutralOnly: Boolean = false,
)

/** A child or an expected baby, as far as the suggestions depend on it. */
data class Sibling(
    val id: String,
    /** Null for an expected baby, which is younger than every child that is born. */
    val birthDate: LocalDate?,
    val pregnancyId: String? = null,
    /** Neutral also if it is not known, as for many expected babies. */
    val gender: Gender = Gender.NEUTRAL,
    /** Null for an expected baby. */
    val size: SiblingSize? = null,
    val clothes: List<SiblingClothes> = emptyList(),
)

data class SiblingSize(
    /** The size in use now. */
    val current: String,
    val next: String?,
    /** Nothing but the age is known, so [current] is rough. */
    val isFromAgeAlone: Boolean = false,
)

/** One line of the wardrobe. An item of the parents' own has no [itemKey]; its name tells which one it is. */
data class SiblingClothes(
    val lineId: String,
    val sizeKey: String,
    val season: Season,
    val itemKey: String?,
    val itemName: String?,
    val have: Int,
    /** How many of them the parents marked as neutral. */
    val neutral: Int = 0,
)

/** A copy or move from the history (XFER-07). */
data class PastTransfer(
    val id: String,
    val fromChildId: String,
    val toChildId: String,
    val date: LocalDate,
    val scope: TransferScope,
)

/** What the parents answered on this phone. */
data class HandDownAnswers(
    /** "Later", with the day of the answer. */
    val later: Map<HandDown, LocalDate> = emptyMap(),
    /** Not to be suggested again. */
    val dismissed: Set<HandDown> = emptySet(),
    /** The IDs of the transfers that were undone. The history keeps them (XFER-07). */
    val undoneTransfers: Set<String> = emptySet(),
)

/**
 * The clothes of older siblings that could be handed down to a child now (XFER-08), the most useful first:
 * the size in use before the next one, and the sibling closest in age before the others.
 *
 * - **Sizes:** the current and the next one; for an expected baby all up to `eu62`.
 * - **From whom:** children born earlier ([isOlderThan]) who have outgrown the size, so that nothing is
 *   suggested that may be in use ([hasOutgrown]). Expected babies never give anything.
 * - **Which clothes:** those that the family has and that are neutral or for the same gender ([isNeutralOnly]). If
 *   only some pieces of a line are neutral, only those are suggested for another gender. Clothes that were copied
 *   on to someone in the family are no longer suggested from the child they came from: they are in the other
 *   wardrobe now, perhaps in use.
 * - **Not now:** for [LATER_DAYS] after "later", and after a transfer of clothes of that size between the two.
 *
 * @param family everybody who counts now: the children and the expected babies, without archived children and
 *   without the babies of closed pregnancies. Nothing is suggested from those, and what was copied to one of
 *   them can still be suggested from the child it came from.
 */
fun handDownSuggestions(
    childId: String,
    family: List<Sibling>,
    slots: SizeSlots,
    transfers: List<PastTransfer>,
    answers: HandDownAnswers,
    today: LocalDate,
): List<HandDownSuggestion> {
    val child = family.firstOrNull { it.id == childId } ?: return emptyList()
    val ids = family.map { it.id }.toSet()
    val counting = transfers.filter { it.toChildId in ids && it.id !in answers.undoneTransfers }
    val older = family.filter { it.isOlderThan(child) }.sortedByDescending { it.birthDate }

    fun suggestionFrom(sibling: Sibling, sizeKey: String): HandDownSuggestion? {
        val handDown = HandDown(sibling.id, child.id, sizeKey)
        if (!sibling.hasOutgrown(sizeKey, slots) || isQuiet(handDown, counting, answers, today)) return null
        val neutralOnly = isNeutralOnly(child.gender, owner = sibling.gender)
        fun piecesOf(line: SiblingClothes): Int = if (neutralOnly) line.neutral else line.have
        val passedOn = counting.filter { it.fromChildId == sibling.id }.map { it.scope }
        val clothes = sibling.clothes
            .filter { it.sizeKey == sizeKey && piecesOf(it) > 0 }
            .filter { line -> passedOn.none { it.includes(line) } }
        if (clothes.isEmpty()) return null
        return HandDownSuggestion(handDown, clothes.sumOf { piecesOf(it) }, clothes.map { it.lineId }, neutralOnly)
    }
    return sizesFor(child, slots).flatMap { sizeKey -> older.mapNotNull { suggestionFrom(it, sizeKey) } }
}

/**
 * Whether this child can hand something down to [other]. Twins cannot, also if they were born on either side
 * of midnight or if only one of them is born yet.
 */
fun Sibling.isOlderThan(other: Sibling): Boolean {
    val birthDate = birthDate ?: return false
    if (pregnancyId != null && pregnancyId == other.pregnancyId) return false
    return other.birthDate == null || birthDate.plusDays(1).isBefore(other.birthDate)
}

/**
 * Whether only the neutral clothes of the [owner]'s wardrobe are suggested for a child of this [gender]. The app
 * knows nothing about the clothes themselves: they count as those of the child whose wardrobe they are in, unless
 * the parents marked them as neutral. Neutral ones are for everybody, the others only for the same gender, so a
 * child whose gender is not known gets neutral ones only. This is the only place with the rule (work_plan.md B10).
 */
private fun isNeutralOnly(gender: Gender, owner: Gender): Boolean = owner != Gender.NEUTRAL && owner != gender

private fun sizesFor(child: Sibling, slots: SizeSlots): List<String> =
    if (child.birthDate == null) {
        slots.all.take(slots.indexOf(LARGEST_SIZE_BEFORE_BIRTH) + 1).map { it.key }
    } else {
        listOfNotNull(child.size?.current, child.size?.next).distinct()
    }

/** With nothing but the age known, the size below the estimated one may still be in use as well. */
private fun Sibling.hasOutgrown(sizeKey: String, slots: SizeSlots): Boolean {
    val size = size ?: return false
    val smallestInUse = slots.indexOf(size.current) - if (size.isFromAgeAlone) 1 else 0
    return slots.indexOf(sizeKey) < smallestInUse
}

private fun isQuiet(
    handDown: HandDown,
    transfers: List<PastTransfer>,
    answers: HandDownAnswers,
    today: LocalDate,
): Boolean {
    if (handDown in answers.dismissed) return true
    // Whoever has just chosen some of the clothes does not want to be asked about the others at once.
    val chosenOn = transfers
        .filter { it.fromChildId == handDown.fromChildId && it.toChildId == handDown.toChildId }
        .filter { handDown.sizeKey in it.scope.sizes }
        .map { it.date }
    return (chosenOn + listOfNotNull(answers.later[handDown])).any { today.isBefore(it.plusDays(LATER_DAYS)) }
}

private fun TransferScope.includes(clothes: SiblingClothes): Boolean {
    if (clothes.sizeKey !in sizes || clothes.season !in seasons || items.none { it.isOf(clothes) }) return false
    // Without a neutral piece these are the ones that stayed when the neutral ones were moved.
    return clothes.neutral > 0 || neutralOnly.none { it.isOf(clothes) }
}

private fun TransferScope.Entry.isOf(clothes: SiblingClothes): Boolean =
    if (clothes.itemKey != null) key == clothes.itemKey else key == null && name == clothes.itemName

private val scopeJson = Json { ignoreUnknownKeys = true }

/** Reads `InventoryTransfer.scope`. Null for one that this version of the app does not understand. */
fun transferScopeOf(json: String): TransferScope? =
    try {
        scopeJson.decodeFromString<TransferScope>(json)
    } catch (_: IllegalArgumentException) {
        // Also SerializationException, e.g. for a season that only a newer version has.
        null
    }
