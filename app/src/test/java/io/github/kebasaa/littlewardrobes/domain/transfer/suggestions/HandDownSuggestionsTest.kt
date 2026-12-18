package io.github.kebasaa.littlewardrobes.domain.transfer.suggestions

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.domain.transfer.TransferScope
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val SLEEPSUIT = "clothing.sleepsuit_footed"
private const val BODYSUIT = "clothing.bodysuit_short"

/** Which clothes of older siblings are suggested (XFER-08): three children, twins and an expected baby. */
@RunWith(RobolectricTestRunner::class)
class HandDownSuggestionsTest {
    private val slots = SizeSlots.load(ApplicationProvider.getApplicationContext<Context>().assets)
    private val today = LocalDate.of(2026, 12, 18)

    private fun clothes(
        sizeKey: String,
        have: Int,
        itemKey: String? = SLEEPSUIT,
        name: String? = null,
        season: Season = Season.YEAR_ROUND,
        neutral: Int = 0,
    ) = SiblingClothes("$sizeKey-$itemKey-$name-$season", sizeKey, season, itemKey, name, have, neutral)

    /** Five years old, the middle one three, and the youngest eight months. */
    private val anna = Sibling(
        id = "anna",
        birthDate = LocalDate.of(2021, 10, 1),
        size = SiblingSize("eu110", "eu116"),
        clothes = listOf(clothes("eu74", 4), clothes("eu80", 5), clothes("eu98", 6)),
    )
    private val ben = Sibling(
        id = "ben",
        birthDate = LocalDate.of(2023, 11, 1),
        size = SiblingSize("eu98", "eu104"),
        clothes = listOf(clothes("eu74", 3, BODYSUIT)),
    )
    private val clara = Sibling(
        id = "clara",
        birthDate = LocalDate.of(2026, 4, 1),
        size = SiblingSize("eu74", "eu80"),
        clothes = listOf(clothes("eu62", 9)),
    )
    private val baby = Sibling(id = "baby", birthDate = null, pregnancyId = "p")

    /** Without the IDs of the lines. */
    private fun suggestions(
        child: Sibling,
        family: List<Sibling> = listOf(anna, ben, clara),
        transfers: List<PastTransfer> = emptyList(),
        answers: HandDownAnswers = HandDownAnswers(),
        on: LocalDate = today,
    ): List<HandDownSuggestion> = handDownSuggestions(child.id, family, slots, transfers, answers, on)
        .map { it.copy(lineIds = emptyList()) }

    private fun suggestion(from: Sibling, to: Sibling, sizeKey: String, pieces: Int) =
        HandDownSuggestion(HandDown(from.id, to.id, sizeKey), pieces, lineIds = emptyList())

    private fun transfer(
        from: Sibling,
        to: Sibling,
        sizeKey: String,
        itemKey: String? = SLEEPSUIT,
        name: String? = null,
        season: Season = Season.YEAR_ROUND,
        date: LocalDate = today.minusYears(1),
    ) = PastTransfer(
        id = "${from.id}-${to.id}-$sizeKey",
        fromChildId = from.id,
        toChildId = to.id,
        date = date,
        scope = TransferScope(listOf(sizeKey), listOf(season), items = listOf(TransferScope.Entry(itemKey, name))),
    )

    // A family of three children

    @Test
    fun theSizeInUseComesFirstAndThenTheSiblingClosestInAge() {
        assertEquals(
            listOf(
                suggestion(ben, clara, "eu74", 3),
                suggestion(anna, clara, "eu74", 4),
                suggestion(anna, clara, "eu80", 5),
            ),
            suggestions(clara),
        )
    }

    @Test
    fun theMiddleChildGetsFromTheOldestOnly() {
        assertEquals(listOf(suggestion(anna, ben, "eu98", 6)), suggestions(ben))
        assertEquals(emptyList<HandDownSuggestion>(), suggestions(anna))
    }

    @Test
    fun onlyClothesThatTheFamilyHasInOneOfTheTwoSizesCount() {
        val wishes = anna.copy(
            clothes = listOf(
                clothes("eu74", 0),
                clothes("eu68", 3),
                clothes("eu86", 3),
                clothes("eu999", 3),
                clothes("eu80", 1),
                clothes("eu80", 2, season = Season.WINTER),
            ),
        )
        assertEquals(listOf(suggestion(anna, clara, "eu80", 3)), suggestions(clara, listOf(wishes, clara)))
    }

    @Test
    fun whatTheOlderChildMayStillWearIsNotSuggested() {
        fun from(size: SiblingSize?) =
            suggestions(clara, listOf(anna.copy(size = size), clara)).map { it.handDown.sizeKey }

        assertEquals(listOf("eu74"), from(SiblingSize("eu80", "eu86")))
        assertEquals(emptyList<String>(), from(SiblingSize("eu74", "eu80")))
        // Smaller than the younger one.
        assertEquals(emptyList<String>(), from(SiblingSize("eu68", "eu74")))
        // By the age alone the estimate can be one size too large.
        assertEquals(listOf("eu74"), from(SiblingSize("eu86", "eu92", isFromAgeAlone = true)))
        assertEquals(emptyList<String>(), from(SiblingSize("eu80", "eu86", isFromAgeAlone = true)))
        // A child who has outgrown the table has the largest size and no next one.
        assertEquals(listOf("eu74", "eu80"), from(SiblingSize("eu176", next = null)))
        // Nothing is known.
        assertEquals(emptyList<String>(), from(null))
    }

    // Girls, boys and neutral clothes

    private val genders = Gender.entries

    /** The pairs of the older and the younger child between whom these clothes are suggested. */
    private fun pairs(isNeutral: Boolean, youngerBirthDate: LocalDate?): Set<Pair<Gender, Gender>> =
        genders.flatMap { older -> genders.map { younger -> older to younger } }.filter { (older, younger) ->
            val bodysuits = clothes("eu56", 2, neutral = if (isNeutral) 2 else 0)
            val from = anna.copy(gender = older, clothes = listOf(bodysuits))
            val to = clara.copy(gender = younger, birthDate = youngerBirthDate, size = SiblingSize("eu56", "eu62"))
            suggestions(to, listOf(from, to)).isNotEmpty()
        }.toSet()

    @Test
    fun clothesAreSuggestedForTheSameGenderAndNeutralOnesForEverybody() {
        // An expected baby is told from a child by its date of birth only.
        listOf(clara.birthDate, null).forEach { birthDate ->
            assertEquals(
                setOf(
                    Gender.GIRL to Gender.GIRL,
                    Gender.BOY to Gender.BOY,
                    // The clothes of a neutral child count as neutral.
                    Gender.NEUTRAL to Gender.GIRL,
                    Gender.NEUTRAL to Gender.BOY,
                    Gender.NEUTRAL to Gender.NEUTRAL,
                ),
                pairs(isNeutral = false, birthDate),
            )
            val everyPair = genders.flatMap { older -> genders.map { older to it } }.toSet()
            assertEquals(everyPair, pairs(isNeutral = true, birthDate))
        }
    }

    @Test
    fun onlyTheLinesThatFitAreCountedAndNamed() {
        val sleepsuits = clothes("eu74", 4)
        val bodysuits = clothes("eu74", 3, BODYSUIT, neutral = 3)
        val girl = anna.copy(gender = Gender.GIRL, clothes = listOf(sleepsuits, bodysuits, clothes("eu74", 0, "other")))

        fun from(child: Sibling) =
            handDownSuggestions(child.id, listOf(girl, child), slots, emptyList(), HandDownAnswers(), today).single()

        val forBoy = from(clara.copy(gender = Gender.BOY))
        assertEquals(3 to listOf(bodysuits.lineId), forBoy.pieces to forBoy.lineIds)
        val forGirl = from(clara.copy(gender = Gender.GIRL))
        assertEquals(7 to listOf(sleepsuits.lineId, bodysuits.lineId), forGirl.pieces to forGirl.lineIds)
        assertEquals(listOf(true, false), listOf(forBoy.neutralOnly, forGirl.neutralOnly))
    }

    @Test
    fun ofAPartlyNeutralLineOnlyTheNeutralPiecesAreForAnotherGender() {
        val girl = anna.copy(gender = Gender.GIRL, clothes = listOf(clothes("eu74", 5, neutral = 2)))
        fun pieces(gender: Gender) =
            clara.copy(gender = gender).let { child -> suggestions(child, listOf(girl, child)).map { it.pieces } }

        assertEquals(listOf(2), pieces(Gender.BOY))
        assertEquals(listOf(5), pieces(Gender.GIRL))
        assertEquals(listOf(2), pieces(Gender.NEUTRAL))
    }

    /** The neutral bodysuits went to the boy. The others are still there for the younger sister. */
    @Test
    fun whatStayedWhenTheNeutralPiecesWereMovedIsStillSuggested() {
        val entry = TransferScope.Entry(BODYSUIT)
        val scope =
            TransferScope(listOf("eu74"), listOf(Season.YEAR_ROUND), items = listOf(entry), neutralOnly = listOf(entry))
        val toBen = listOf(transfer(anna, ben, "eu74", BODYSUIT).copy(scope = scope))
        val girl = clara.copy(gender = Gender.GIRL)
        fun from(bodysuits: SiblingClothes) =
            suggestions(girl, listOf(anna.copy(gender = Gender.GIRL, clothes = listOf(bodysuits)), ben, girl), toBen)
                .filter { it.handDown.fromChildId == anna.id }
                .map { it.pieces }

        assertEquals(listOf(2), from(clothes("eu74", 2, BODYSUIT)))
        // They were copied, so it is the same clothes that Ben has.
        assertEquals(emptyList<Int>(), from(clothes("eu74", 4, BODYSUIT, neutral = 2)))
    }

    // Twins and expected babies

    @Test
    fun twinsGetNothingFromEachOther() {
        val twin = anna.copy(id = "twin", size = SiblingSize("eu74", "eu80"))
        assertEquals(emptyList<HandDownSuggestion>(), suggestions(twin, listOf(anna, twin)))

        val afterMidnight = twin.copy(birthDate = LocalDate.of(2021, 10, 2))
        assertEquals(emptyList<HandDownSuggestion>(), suggestions(afterMidnight, listOf(anna, afterMidnight)))

        // Twins of one pregnancy can be born weeks apart.
        val first = anna.copy(pregnancyId = "twins")
        val second = twin.copy(pregnancyId = "twins", birthDate = LocalDate.of(2021, 11, 20))
        assertFalse(first.isOlderThan(second))
        assertFalse(first.isOlderThan(second.copy(birthDate = null)))
        assertTrue(first.isOlderThan(second.copy(pregnancyId = null)))
    }

    @Test
    fun twinsBothGetFromAnOlderSibling() {
        val first = clara.copy(id = "first", pregnancyId = "twins")
        val second = clara.copy(id = "second", pregnancyId = "twins")
        val family = listOf(anna, first, second)
        listOf(first, second).forEach {
            assertEquals(
                listOf(suggestion(anna, it, "eu74", 4), suggestion(anna, it, "eu80", 5)),
                suggestions(it, family),
            )
        }
        // The same clothes cannot be worn by both.
        val copied = listOf(transfer(anna, first, "eu74"))
        assertEquals(listOf(suggestion(anna, second, "eu80", 5)), suggestions(second, family, copied))
    }

    @Test
    fun anExpectedBabyGetsTheSizesUpTo62AndGivesNothing() {
        val older = ben.copy(
            clothes = listOf("eu68", "eu62", "eu56", "eu50").mapIndexed { index, size -> clothes(size, index + 1) },
        )
        val expected = baby.copy(clothes = listOf(clothes("eu74", 8)))
        val family = listOf(older, clara, expected)
        assertEquals(
            listOf(
                suggestion(older, baby, "eu50", 4),
                suggestion(older, baby, "eu56", 3),
                suggestion(clara, baby, "eu62", 9),
                suggestion(older, baby, "eu62", 2),
            ),
            suggestions(expected, family),
        )
        assertEquals(emptyList<HandDownSuggestion>(), suggestions(clara, family))
    }

    /** The baby of a closed pregnancy and an archived child are not in the family. */
    @Test
    fun whoeverIsNotInTheFamilyGivesAndGetsNothing() {
        assertEquals(emptyList<HandDownSuggestion>(), suggestions(clara, listOf(clara)))
        assertEquals(emptyList<HandDownSuggestion>(), suggestions(baby, listOf(anna, ben, clara)))
    }

    // After an answer

    @Test
    fun laterLastsTwoWeeksForThisSizeAndThesePeople() {
        val later = HandDownAnswers(later = mapOf(HandDown("ben", "clara", "eu74") to today))
        val others = listOf(suggestion(anna, clara, "eu74", 4), suggestion(anna, clara, "eu80", 5))
        assertEquals(others, suggestions(clara, answers = later))
        assertEquals(others, suggestions(clara, answers = later, on = today.plusDays(13)))
        assertEquals(
            listOf(suggestion(ben, clara, "eu74", 3)) + others,
            suggestions(clara, answers = later, on = today.plusDays(14)),
        )
    }

    @Test
    fun dismissedIsForGoodButOnlyForThisSizeAndThesePeople() {
        val no = HandDownAnswers(dismissed = setOf(HandDown("anna", "clara", "eu74")))
        assertEquals(
            listOf(suggestion(ben, clara, "eu74", 3), suggestion(anna, clara, "eu80", 5)),
            suggestions(clara, answers = no, on = today.plusYears(1)),
        )
        val family = listOf(anna, clara, clara.copy(id = "other", birthDate = LocalDate.of(2026, 10, 1)))
        assertEquals(
            listOf("anna", "anna"),
            suggestions(family.last(), family, answers = no).map { it.handDown.fromChildId },
        )
    }

    // After a transfer

    @Test
    fun copiedClothesAreNotSuggestedAgain() {
        val source = anna.copy(
            clothes = listOf(
                clothes("eu74", 4),
                clothes("eu74", 2, season = Season.WINTER),
                clothes("eu74", 1, itemKey = null, name = "Cape"),
                clothes("eu74", 1, itemKey = null, name = "Crown"),
            ),
        )
        val family = listOf(source, clara)
        val sleepsuit = transfer(anna, clara, "eu74")
        val cape = transfer(anna, clara, "eu74", itemKey = null, name = "Cape")
        assertEquals(listOf(suggestion(anna, clara, "eu74", 8)), suggestions(clara, family))
        // What was not taken along can still be suggested.
        assertEquals(listOf(suggestion(anna, clara, "eu74", 3)), suggestions(clara, family, listOf(sleepsuit, cape)))
    }

    @Test
    fun theRestWaitsForTwoWeeksAfterATransfer() {
        val recent = listOf(transfer(anna, clara, "eu74", BODYSUIT, date = today))
        val family = listOf(anna, clara)
        assertEquals(listOf(suggestion(anna, clara, "eu80", 5)), suggestions(clara, family, recent))
        assertEquals(
            listOf(suggestion(anna, clara, "eu74", 4), suggestion(anna, clara, "eu80", 5)),
            suggestions(clara, family, recent, on = today.plusDays(14)),
        )
    }

    @Test
    fun anUndoneTransferDoesNotCount() {
        val done = transfer(anna, clara, "eu74", date = today)
        val undone = HandDownAnswers(undoneTransfers = setOf(done.id))
        assertEquals(suggestions(clara), suggestions(clara, transfers = listOf(done), answers = undone))
    }

    /** Anna's clothes went to Ben, and come from Ben from then on: nobody gets the same ones twice. */
    @Test
    fun clothesThatWerePassedOnAreSuggestedFromWhoeverHasThemNow() {
        val toBen = listOf(transfer(anna, ben, "eu74"))
        val middle = ben.copy(clothes = listOf(clothes("eu74", 4)))
        assertEquals(
            listOf(suggestion(middle, clara, "eu74", 4), suggestion(anna, clara, "eu80", 5)),
            suggestions(clara, listOf(anna, middle, clara), toBen),
        )
        // While Ben wears them, they are suggested from neither.
        val wearing = middle.copy(size = SiblingSize("eu74", "eu80"))
        assertEquals(
            listOf(suggestion(anna, clara, "eu80", 5)),
            suggestions(clara, listOf(anna, wearing, clara), toBen),
        )
        // Ben is no longer in the family lists: the clothes can come from Anna again.
        assertEquals(
            listOf(suggestion(anna, clara, "eu74", 4), suggestion(anna, clara, "eu80", 5)),
            suggestions(clara, listOf(anna, clara), toBen),
        )
    }

    // The history

    @Test
    fun theHistoryIsReadAsItIsStored() {
        val scope = TransferScope(
            sizes = listOf("eu74"),
            seasons = listOf(Season.WINTER),
            items = listOf(TransferScope.Entry(SLEEPSUIT), TransferScope.Entry(name = "Cape")),
        )
        assertEquals(scope, transferScopeOf(scope.toJson()))
        assertEquals(TransferScope(listOf("eu74")), transferScopeOf("""{"sizes":["eu74"],"colours":["red"]}"""))
        assertNull(transferScopeOf("""{"seasons":["MONSOON"]}"""))
        assertNull(transferScopeOf("no JSON"))
    }
}
