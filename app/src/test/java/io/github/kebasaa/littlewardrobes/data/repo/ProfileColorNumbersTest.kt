package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.ChildOrigin
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Every profile keeps its colour, the same on every phone (work_plan.md B2 "Branding"). */
class ProfileColorNumbersTest {
    private val first = uuidV7(nowMillis = 1_000)
    private val second = uuidV7(nowMillis = 2_000)
    private val third = uuidV7(nowMillis = 3_000)

    private fun baby(pregnancyId: String, index: Int) =
        ChildOrigin(FixedIds.expectedBaby(pregnancyId, index), pregnancyId, index)

    @Test
    fun theColoursFollowTheOrderInWhichTheProfilesWereAdded() {
        val expected = mapOf(first to 0, second to 1, third to 2)

        // In whatever order the database gives them: another phone has another one.
        assertEquals(expected, profileColorNumbers(listOf(first, second, third).map { ChildOrigin(it) }))
        assertEquals(expected, profileColorNumbers(listOf(third, first, second).map { ChildOrigin(it) }))
    }

    /** The ID of an expected baby says nothing about when it was added, that of its pregnancy does. */
    @Test
    fun aPregnancyHasTheColourThatItsBabyKeeps() {
        val pregnancy = second
        val numbers = profileColorNumbers(listOf(ChildOrigin(third), baby(pregnancy, 1), ChildOrigin(first)))

        assertEquals(0, numbers[first])
        assertEquals(1, numbers[pregnancy])
        assertEquals(1, numbers[FixedIds.expectedBaby(pregnancy, 1)])
        assertEquals(2, numbers[third])
    }

    @Test
    fun twinsHaveDifferentColoursAndThePregnancyThatOfTheFirst() {
        val numbers = profileColorNumbers(listOf(baby(first, 2), baby(first, 1), ChildOrigin(second)))

        assertEquals(0, numbers[first])
        assertEquals(0, numbers[FixedIds.expectedBaby(first, 1)])
        assertEquals(1, numbers[FixedIds.expectedBaby(first, 2)])
        assertEquals(2, numbers[second])
    }

    /** A child that was linked to a pregnancy later has an ID of its own, which counts. */
    @Test
    fun aLinkedChildKeepsItsColour() {
        val before = profileColorNumbers(listOf(ChildOrigin(first), ChildOrigin(second)))
        val linked = ChildOrigin(first, pregnancyId = third, babyIndex = 1)
        val after = profileColorNumbers(listOf(linked, ChildOrigin(second)))

        assertEquals(before[first], after[first])
        assertEquals(before[second], after[second])
        assertNotEquals(after[first], after[second])
    }
}
