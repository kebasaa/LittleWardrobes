package io.github.kebasaa.littlewardrobes.ui.children

import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ChildLabelTest {
    private val resources get() = RuntimeEnvironment.getApplication().resources
    private val today = LocalDate.of(2026, 12, 18)

    private fun label(child: ChildEntity, babyCount: Int = 1): String = childLabel(resources, child, babyCount, today)

    private fun born(date: LocalDate, gender: Gender = Gender.GIRL) =
        ChildEntity("child", birthDate = date, gender = gender)

    @Test
    fun theNameIfThereIsOne() {
        assertEquals("Anna", label(born(today).copy(name = "Anna")))
        assertEquals("Girl, born today", label(born(today).copy(name = " ")))
    }

    @Test
    fun genderAndAgeWithoutAName() {
        assertEquals("Girl, 14 months", label(born(LocalDate.of(2025, 10, 18))))
        assertEquals("Child, 3 years", label(born(LocalDate.of(2023, 12, 18), Gender.NEUTRAL)))
        assertEquals("Boy, 1 day", label(born(today.minusDays(1), Gender.BOY)))
        assertEquals("Boy, 2 weeks", label(born(today.minusDays(20), Gender.BOY)))
    }

    @Test
    fun onlyTheGenderForADateInTheFuture() {
        // E.g. from a phone that is already on the next day.
        assertEquals("Girl", label(born(today.plusDays(1))))
    }

    @Test
    fun babyOnlyIfTheProfileBeganAsAPregnancy() {
        val began = ChildEntity(FixedIds.expectedBaby("p", 1), gender = Gender.GIRL, pregnancyId = "p", babyIndex = 1)
        assertEquals("Baby", label(began))
        assertEquals("Baby", label(began.copy(birthDate = today.minusDays(5))))
        assertEquals("Anna", label(began.copy(name = "Anna")))
        assertNull(childAge(resources, began, today))

        val addedLater = born(LocalDate.of(2025, 10, 18)).copy(pregnancyId = "p", babyIndex = 1)
        assertEquals("Girl, 14 months", label(addedLater))
        assertEquals("Girl, 14 months", label(addedLater, babyCount = 2))
    }

    @Test
    fun twinsWithoutANameAreNumbered() {
        val first = ChildEntity(FixedIds.expectedBaby("p", 1), pregnancyId = "p", babyIndex = 1)
        val second = ChildEntity(FixedIds.expectedBaby("p", 2), pregnancyId = "p", babyIndex = 2)
        assertEquals("Baby", label(first))
        assertEquals("Baby 1", label(first, babyCount = 2))
        assertEquals("Baby 2", label(second, babyCount = 2))
        assertEquals("Anna", label(first.copy(name = "Anna"), babyCount = 2))
        // The pregnancy has not been synced yet.
        assertEquals("Baby 2", label(second))
    }
}
