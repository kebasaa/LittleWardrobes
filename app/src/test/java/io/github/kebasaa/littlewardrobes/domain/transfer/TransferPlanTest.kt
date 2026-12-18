package io.github.kebasaa.littlewardrobes.domain.transfer

import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import io.github.kebasaa.littlewardrobes.reference.inventory.Season
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val ANNA = "anna"
private const val BEN = "ben"

class TransferPlanTest {
    private fun category(
        childId: String,
        key: String,
        kind: InventoryKind = InventoryKind.CLOTHING,
        name: String? = null,
        note: String? = null,
    ) = WardrobeCategory(FixedIds.inventoryCategory(childId, key), kind, key, name, note, sortOrder = 1)

    private fun ownCategory(id: String, name: String, note: String? = null) =
        WardrobeCategory(id, InventoryKind.CLOTHING, builtInKey = null, name = name, note = note, sortOrder = 99)

    private fun item(childId: String, category: WardrobeCategory, key: String, name: String? = null) =
        WardrobeItem(FixedIds.inventoryItem(childId, key), category.id, key, name, "ill_$key", sortOrder = 1)

    private fun ownItem(id: String, category: WardrobeCategory, name: String) =
        WardrobeItem(id, category.id, builtInKey = null, name = name, illustration = "ill_custom", sortOrder = 99)

    private fun line(
        item: WardrobeItem,
        have: Int,
        want: Int,
        sizeKey: String? = "eu68",
        season: Season? = Season.YEAR_ROUND,
        note: String? = null,
    ) = WardrobeLine(
        FixedIds.inventoryLine(item.id, sizeKey, season?.name),
        item.id,
        sizeKey,
        season,
        have,
        want,
        note,
    )

    private fun Wardrobe.select(filter: LineFilter): Set<String> = lines
        .filter { line -> filter.matches(line.id, line.sizeKey, line.season, categoryOf(line)) }
        .map { it.id }
        .toSet()

    private fun Wardrobe.categoryOf(line: WardrobeLine): String = items.single { it.id == line.itemId }.categoryId

    private val tops = category(ANNA, "tops", note = "Cotton only")
    private val sleep = category(ANNA, "sleep")
    private val bath = category(ANNA, "bath", InventoryKind.ESSENTIAL)
    private val shirt = item(ANNA, tops, "shirt", name = "Band shirt")
    private val cardigan = item(ANNA, tops, "cardigan")
    private val sleepsuit = item(ANNA, sleep, "sleepsuit")
    private val towel = item(ANNA, bath, "towel")

    private val shirt68 = line(shirt, 2, 5, note = "Small print")
    private val cardigan68Winter = line(cardigan, 1, 2, season = Season.WINTER)
    private val sleepsuit68 = line(sleepsuit, 4, 6)
    private val sleepsuit74Winter = line(sleepsuit, 0, 6, sizeKey = "eu74", season = Season.WINTER)
    private val towels = line(towel, 3, 4, sizeKey = null, season = null)

    private val anna = Wardrobe(
        childId = ANNA,
        categories = listOf(tops, sleep, bath),
        items = listOf(shirt, cardigan, sleepsuit, towel),
        lines = listOf(shirt68, cardigan68Winter, sleepsuit68, sleepsuit74Winter, towels),
    )
    private val ben = Wardrobe(BEN)

    private fun plan(selected: Set<String>, target: Wardrobe = ben) = planTransfer(anna, selected, target)

    private val TransferPlan.sourceIds: Set<String> get() = lines.map { it.source.id }.toSet()

    @Test
    fun aSelectionAtEachLevelTakesItsLines() {
        val wholeSize = anna.select(LineFilter(sizeKey = "eu68"))
        assertEquals(setOf(shirt68.id, cardigan68Winter.id, sleepsuit68.id), plan(wholeSize).sourceIds)

        val seasonInOneSize = anna.select(LineFilter(sizeKey = "eu68", season = Season.WINTER))
        assertEquals(setOf(cardigan68Winter.id), plan(seasonInOneSize).sourceIds)

        val seasonInAllSizes = anna.select(LineFilter(season = Season.WINTER))
        assertEquals(setOf(cardigan68Winter.id, sleepsuit74Winter.id), plan(seasonInAllSizes).sourceIds)

        val categoryInOneSize = anna.select(LineFilter(sizeKey = "eu68", categoryId = tops.id))
        assertEquals(setOf(shirt68.id, cardigan68Winter.id), plan(categoryInOneSize).sourceIds)

        val essentials = anna.select(LineFilter(categoryId = bath.id))
        assertEquals(setOf(towels.id), plan(essentials).sourceIds)

        val oneLine = anna.select(LineFilter(lineId = shirt68.id))
        assertEquals(setOf(shirt68.id), plan(oneLine).sourceIds)

        assertEquals(emptySet<String>(), anna.select(LineFilter()))
    }

    @Test
    fun whatIsSelectedTwiceIsTransferredOnce() {
        val selected = anna.select(LineFilter(sizeKey = "eu68")) +
            anna.select(LineFilter(season = Season.WINTER)) +
            anna.select(LineFilter(lineId = shirt68.id))
        val plan = plan(selected)
        assertEquals(4, plan.lines.size)
        assertEquals(listOf(2, 1, 4, 0), plan.lines.map { it.after.have })
    }

    @Test
    fun theOtherChildGetsTheSameItemsWithTheirNamesAndNotes() {
        val plan = plan(setOf(shirt68.id, towels.id))

        val newTops = category(BEN, "tops", note = "Cotton only")
        val newBath = category(BEN, "bath", InventoryKind.ESSENTIAL)
        assertEquals(listOf(Change(null, newTops), Change(null, newBath)), plan.categories)
        val newShirt = item(BEN, newTops, "shirt", name = "Band shirt")
        val newTowel = item(BEN, newBath, "towel")
        assertEquals(listOf(Change(null, newShirt), Change(null, newTowel)), plan.items)

        assertEquals(
            listOf(
                line(newShirt, 2, 5, note = "Small print"),
                line(newTowel, 3, 4, sizeKey = null, season = null),
            ),
            plan.lines.map { it.after },
        )
        assertFalse(plan.lines.any { it.isMerged })
        assertEquals(listOf(newShirt, newTowel), plan.lines.map { it.item })
    }

    @Test
    fun aLineThatIsThereAlreadyIsMerged() {
        val bensTops = category(BEN, "tops", name = "Shirts", note = "Ben's note")
        val bensShirt = item(BEN, bensTops, "shirt")
        val before = line(bensShirt, 1, 4, note = "Blue")
        val target = Wardrobe(BEN, listOf(bensTops), listOf(bensShirt), listOf(before))

        val plan = plan(setOf(shirt68.id), target)

        val change = plan.lines.single()
        assertTrue(change.isMerged)
        assertEquals(before, change.before)
        // What they have is added up, the larger wanted number counts.
        assertEquals(before.copy(have = 3, want = 5, note = "Blue\nSmall print"), change.after)
        // Ben's names and notes are his own.
        assertEquals(emptyList<Change<WardrobeCategory>>(), plan.categories)
        assertEquals(emptyList<Change<WardrobeItem>>(), plan.items)
        assertEquals(bensShirt, change.item)
    }

    @Test
    fun theLargerWantedNumberStaysEvenIfItIsTheOtherChilds() {
        val bensTops = category(BEN, "tops")
        val bensShirt = item(BEN, bensTops, "shirt")
        val target = Wardrobe(BEN, listOf(bensTops), listOf(bensShirt), listOf(line(bensShirt, 0, 9)))
        val after = plan(setOf(shirt68.id), target).lines.single().after
        assertEquals(2 to 9, after.have to after.want)
        assertEquals("Small print", after.note)
    }

    /** XFER-08: the mark goes along. */
    @Test
    fun theNeutralMarkGoesAlong() {
        val bensTops = category(BEN, "tops")
        val bensShirt = item(BEN, bensTops, "shirt")
        val bensLine = line(bensShirt, 1, 1)

        fun after(annas: NeutralMark, bens: NeutralMark?): NeutralMark {
            val source = anna.copy(lines = listOf(shirt68.copy(neutral = annas)))
            val lines = if (bens == null) emptyList() else listOf(bensLine.copy(neutral = bens))
            val target = Wardrobe(BEN, listOf(bensTops), listOf(bensShirt), lines)
            return planTransfer(source, setOf(shirt68.id), target).lines.single().after.neutral
        }

        assertEquals(NeutralMark.All, after(annas = NeutralMark.All, bens = null))
        assertEquals(NeutralMark.None, after(annas = NeutralMark.None, bens = null))
        assertEquals(some(1), after(annas = some(1), bens = null))
        // Two of Anna's and one of Ben's.
        assertEquals(NeutralMark.All, after(annas = NeutralMark.All, bens = NeutralMark.All))
        assertEquals(some(2), after(annas = NeutralMark.All, bens = NeutralMark.None))
        assertEquals(some(1), after(annas = NeutralMark.None, bens = NeutralMark.All))
        assertEquals(some(2), after(annas = some(1), bens = NeutralMark.All))
    }

    @Test
    fun theNeutralPiecesOfMergedLinesAreAddedUp() {
        val marks = listOf(NeutralMark.All, NeutralMark.None)
        for (mark in marks) {
            val other = marks.first { it != mark }
            assertEquals(mark, mark.together(2, mark, 3))
            // Without a piece a line does not count.
            assertEquals(mark, mark.together(2, other, 0))
            assertEquals(mark, other.together(0, mark, 2))
            // Two wishes.
            assertEquals(mark, mark.together(0, mark, 0))
            assertEquals(NeutralMark.None, mark.together(0, other, 0))
        }
        assertEquals(some(2), NeutralMark.All.together(2, NeutralMark.None, 3))
        assertEquals(some(3), some(1).together(2, some(2), 3))
    }

    @Test
    fun theNeutralMarkKnowsHowManyPiecesItMeans() {
        assertEquals(listOf(0, 4, 3), listOf(NeutralMark.None, NeutralMark.All, some(3)).map { it.piecesOf(4) })
        // Fewer than when it was marked.
        assertEquals(2, some(3).piecesOf(2))
        assertTrue(some(3).coversAll(2))
        assertFalse(some(3).coversAll(4))
        assertEquals(NeutralMark.None, NeutralMark.of(0, have = 4))
        assertEquals(some(3), NeutralMark.of(3, have = 4))
        assertEquals(NeutralMark.All, NeutralMark.of(4, have = 4))
    }

    /** From a girl to a boy: the others stay, and so many fewer are needed. */
    @Test
    fun onlyTheNeutralPiecesCanBeTaken() {
        val sleepsuits = sleepsuit68.copy(neutral = some(3))
        val cardigans = cardigan68Winter.copy(neutral = NeutralMark.All)
        val source = anna.copy(lines = listOf(shirt68, sleepsuits, cardigans))
        val target = Wardrobe(BEN, emptyList(), emptyList(), emptyList())
        val changes = planTransfer(source, source.lines.map { it.id }.toSet(), target, neutralOnly = true)
            .lines.associateBy { it.source.id }

        val change = changes.getValue(sleepsuits.id)
        assertEquals(sleepsuits.copy(have = 3, neutral = NeutralMark.All), change.source)
        assertEquals(Triple(3, 6, NeutralMark.All), Triple(change.after.have, change.after.want, change.after.neutral))
        assertEquals(Change(sleepsuits, sleepsuits.copy(have = 1, want = 3, neutral = NeutralMark.None)), change.rest)
        // Whole lines: with neutral pieces only, and with none, which the parents selected themselves.
        assertEquals(listOf(1, 2), listOf(cardigans, shirt68).map { changes.getValue(it.id).after.have })
        assertEquals(listOf(null, null), listOf(cardigans, shirt68).map { changes.getValue(it.id).rest })
    }

    private fun some(pieces: Int) = NeutralMark(isMarked = true, count = pieces)

    @Test
    fun notesAreJoinedWithoutRepeating() {
        assertEquals(null, joinNotes(null, null))
        assertEquals("a", joinNotes("a", null))
        assertEquals("a", joinNotes("a", " "))
        assertEquals("b", joinNotes(null, "b"))
        assertEquals("a", joinNotes("a", "a"))
        assertEquals("a\nb", joinNotes("a", "b"))
        assertEquals("a\nb\nc", joinNotes("a\nb", "b\nc"))
    }

    @Test
    fun anotherSizeOrSeasonIsAnotherLine() {
        val bensSleep = category(BEN, "sleep")
        val bensSleepsuit = item(BEN, bensSleep, "sleepsuit")
        val target = Wardrobe(BEN, listOf(bensSleep), listOf(bensSleepsuit), listOf(line(bensSleepsuit, 1, 1)))
        assertFalse(plan(setOf(sleepsuit74Winter.id), target).lines.single().isMerged)
    }

    /** Left over from before, without a line: the parents see the names of what they copy. */
    @Test
    fun whatTheOtherChildDoesNotUseTakesOverNamesAndNotes() {
        val bensTops = category(BEN, "tops")
        val bensShirt = item(BEN, bensTops, "shirt")
        val plan = plan(setOf(shirt68.id), Wardrobe(BEN, listOf(bensTops), listOf(bensShirt)))
        assertEquals(listOf(Change(bensTops, bensTops.copy(note = "Cotton only"))), plan.categories)
        assertEquals(listOf(Change(bensShirt, bensShirt.copy(name = "Band shirt"))), plan.items)
    }

    @Test
    fun ownItemsAndCategoriesGoAlongAndGetTheSameIdEveryTime() {
        val dressingUp = ownCategory("own-category", "Dressing up", note = "In the chest")
        val cape = ownItem("own-item", dressingUp, "Cape")
        val source = Wardrobe(ANNA, listOf(dressingUp), listOf(cape), listOf(line(cape, 1, 1)))
        val selected = source.lines.map { it.id }.toSet()

        val first = planTransfer(source, selected, ben)
        val category = first.categories.single().after
        assertEquals("Dressing up" to "In the chest", category.name to category.note)
        val item = first.items.single().after
        assertEquals("Cape" to "ill_custom", item.name to item.illustration)
        assertEquals(category.id, item.categoryId)
        assertNotEquals(cape.id, item.id)
        assertNotEquals(dressingUp.id, category.id)

        // As on a second phone that does not know of the first copy.
        assertEquals(first, planTransfer(source, selected, ben))
    }

    @Test
    fun anOwnItemThatWasCopiedGoesBackIntoTheOriginal() {
        val dressingUp = ownCategory("own-category", "Dressing up")
        val cape = ownItem("own-item", dressingUp, "Cape")
        val original = Wardrobe(ANNA, listOf(dressingUp), listOf(cape), listOf(line(cape, 1, 1)))
        val copied = planTransfer(original, original.lines.map { it.id }.toSet(), ben)
        val bens = Wardrobe(
            BEN,
            copied.categories.map { it.after },
            // Renamed since, so it is not the name that matches.
            copied.items.map { it.after.copy(name = "Red cape") },
            copied.lines.map { it.after },
        )

        val back = planTransfer(bens, bens.lines.map { it.id }.toSet(), original)
        assertEquals(emptyList<Change<WardrobeItem>>(), back.items)
        assertEquals(emptyList<Change<WardrobeCategory>>(), back.categories)
        assertEquals(original.lines.single(), back.lines.single().before)
        assertEquals(cape, back.lines.single().item)
    }

    @Test
    fun anOwnItemOfTheSameNameIsTheSameItem() {
        val dressingUp = ownCategory("a", "Dressing up")
        val cape = ownItem("b", dressingUp, "Cape")
        val source = Wardrobe(ANNA, listOf(dressingUp), listOf(cape), listOf(line(cape, 1, 1)))
        val bensCategory = ownCategory("c", " dressing up")
        val bensCape = ownItem("d", bensCategory, "cape ")
        val target = Wardrobe(BEN, listOf(bensCategory), listOf(bensCape), listOf(line(bensCape, 2, 2)))

        val plan = planTransfer(source, source.lines.map { it.id }.toSet(), target)
        assertEquals(emptyList<Change<WardrobeItem>>(), plan.items)
        assertEquals(3, plan.lines.single().after.have)
    }

    @Test
    fun twoOwnItemsOfOneNameAreAddedUpInTheSameLine() {
        val dressingUp = ownCategory("a", "Dressing up")
        val cape = ownItem("b", dressingUp, "Cape")
        val otherCape = ownItem("c", dressingUp, "cape")
        val source = Wardrobe(
            ANNA,
            listOf(dressingUp),
            listOf(cape, otherCape),
            listOf(line(cape, 1, 1), line(otherCape, 2, 3)),
        )
        val bensCategory = ownCategory("d", "Dressing up")
        val bensCape = ownItem("e", bensCategory, "Cape")
        val target = Wardrobe(BEN, listOf(bensCategory), listOf(bensCape), listOf(line(bensCape, 4, 4)))

        val lines = planTransfer(source, source.lines.map { it.id }.toSet(), target).lines
        assertEquals(listOf(5, 7), lines.map { it.after.have })
        assertEquals(lines.first().after, lines.last().before)
    }

    @Test
    fun theSummaryNamesWhatWasSelected() {
        val scope = anna.scopeOf(setOf(shirt68.id, cardigan68Winter.id, towels.id))
        assertEquals(
            TransferScope(
                sizes = listOf("eu68"),
                seasons = listOf(Season.YEAR_ROUND, Season.WINTER).sorted(),
                categories = listOf(TransferScope.Entry("tops"), TransferScope.Entry("bath")),
                items = listOf(
                    TransferScope.Entry("shirt", "Band shirt"),
                    TransferScope.Entry("cardigan"),
                    TransferScope.Entry("towel"),
                ),
            ),
            scope,
        )
    }
}
