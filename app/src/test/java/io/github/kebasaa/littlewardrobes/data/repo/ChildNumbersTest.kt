package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.SyncMeta
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ChildNumbersTest {
    private val none = emptyMap<String, Int>()

    /** A child added with the form at the time [added]. */
    private fun child(id: String, added: Long, gender: Gender = Gender.GIRL, name: String? = null) = ChildEntity(
        id,
        name = name,
        birthDate = LocalDate.of(2025, 10, 18),
        gender = gender,
        sync = SyncMeta.Unsaved.copy(createdAt = Hlc(wallMillis = added, counter = 0, deviceId = "phone")),
    )

    private fun baby(index: Int, name: String? = null) =
        ChildEntity(FixedIds.expectedBaby("p", index), name = name, pregnancyId = "p", babyIndex = index)

    @Test
    fun theFirstChildGetsItsNumberWithTheSecond() {
        val first = child("b", added = 1)
        val second = child("a", added = 2)
        assertEquals(none, childNumbers(listOf(first), none))
        assertEquals(mapOf("b" to 1, "a" to 2), childNumbers(listOf(first, second), none))
        // Not by their order in the list, which the parents can change.
        assertEquals(mapOf("b" to 1, "a" to 2), childNumbers(listOf(second, first), none))
    }

    @Test
    fun onlyChildrenWithTheSameWordAreNumbered() {
        val girl = child("girl", added = 1)
        val boy = child("boy", added = 2, gender = Gender.BOY)
        val neutral = child("neutral", added = 3, gender = Gender.NEUTRAL)
        assertEquals(none, childNumbers(listOf(girl, boy, neutral), none))
    }

    @Test
    fun childrenWithANameDoNotCount() {
        val unnamed = child("a", added = 1)
        assertEquals(none, childNumbers(listOf(unnamed, child("b", added = 2, name = "Anna")), none))
    }

    @Test
    fun babiesOfAPregnancyKeepTheirIndex() {
        assertEquals(none, childNumbers(listOf(baby(1)), mapOf("p" to 1)))

        val numbers = childNumbers(listOf(baby(2), baby(1)), mapOf("p" to 2))
        assertEquals(mapOf(baby(1).id to 1, baby(2).id to 2), numbers)

        assertEquals(mapOf(baby(2).id to 2), childNumbers(listOf(baby(1, name = "Anna"), baby(2)), mapOf("p" to 2)))
        // The pregnancy has not been synced yet.
        assertEquals(mapOf(baby(2).id to 2), childNumbers(listOf(baby(1), baby(2)), none))
    }

    /** The parents choose which baby is set aside (B11), so the numbers can have gaps. */
    @Test
    fun theBabiesThatRemainAreNotRenumbered() {
        val firstAndThird = mapOf(baby(1).id to 1, baby(3).id to 3)
        assertEquals(firstAndThird, childNumbers(listOf(baby(1), baby(3)), mapOf("p" to 2)))

        // The only one is "Baby", before and after the birth.
        assertEquals(none, childNumbers(listOf(baby(2)), mapOf("p" to 1)))
        val born = baby(2).copy(birthDate = LocalDate.of(2026, 1, 1))
        assertEquals(none, childNumbers(listOf(born), mapOf("p" to 1)))
    }

    @Test
    fun babiesAndOtherChildrenAreCountedApart() {
        val girl = child("girl", added = 1)
        val born = baby(1).copy(gender = Gender.GIRL, birthDate = LocalDate.of(2026, 1, 1))
        assertEquals(none, childNumbers(listOf(girl, born), mapOf("p" to 1)))
    }
}
