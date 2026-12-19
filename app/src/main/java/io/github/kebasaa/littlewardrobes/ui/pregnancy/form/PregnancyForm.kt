package io.github.kebasaa.littlewardrobes.ui.pregnancy.form

import io.github.kebasaa.littlewardrobes.data.db.DueDateBasis
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.LocalDateSerializer
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.domain.pregnancy.dueDateFrom
import io.github.kebasaa.littlewardrobes.domain.pregnancy.lastPeriodFrom
import java.time.LocalDate
import kotlinx.serialization.Serializable

/** What is in the form of a pregnancy. Everything can be left as it is. */
@Serializable
internal data class PregnancyForm(
    @Serializable(with = LocalDateSerializer::class) val dueDate: LocalDate? = null,
    val basis: DueDateBasis? = null,
    /** The numbers of the babies that are counted, in order. Never empty. */
    val babies: List<Int> = listOf(1),
    /** By the number of the baby. Those not in [babies] are kept, in case they come back. */
    val names: Map<Int, String> = emptyMap(),
    val note: String = "",
    /** As [names]. */
    val genders: Map<Int, Gender> = emptyMap(),
) {
    val details: PregnancyDetails
        get() = PregnancyDetails(
            dueDate = dueDate,
            // Says nothing without a date.
            dueDateBasis = basis.takeIf { dueDate != null },
            babyCount = babies.size,
            names = babies.map { nameOf(it).trim().ifEmpty { null } },
            note = note.trim().ifEmpty { null },
            setAside = (1..babies.max()).toSet() - babies.toSet(),
            genders = genders.filter { (number, gender) -> number in babies && gender != Gender.NEUTRAL },
        )

    /** Only the due date is kept; the first day of the last period follows from it. */
    val lastPeriod: LocalDate? get() = dueDate?.let { lastPeriodFrom(it) }

    fun nameOf(index: Int): String = names[index].orEmpty()

    fun withName(index: Int, name: String): PregnancyForm = copy(names = names + (index to name))

    /** Neutral stands for "not known". */
    fun genderOf(index: Int): Gender = genders[index] ?: Gender.NEUTRAL

    fun withGender(index: Int, gender: Gender): PregnancyForm = copy(genders = genders + (index to gender))

    fun withLastPeriod(date: LocalDate?): PregnancyForm = copy(dueDate = date?.let { dueDateFrom(it) })

    /** One baby more: one that was set aside comes back first. */
    fun withOneMore(): PregnancyForm {
        val next = (1..PregnancyRepository.MAX_BABIES).firstOrNull { it !in babies } ?: return this
        return copy(babies = (babies + next).sorted())
    }

    /** One baby less; the last one always stays. */
    fun without(number: Int): PregnancyForm = if (babies.size > 1) copy(babies = babies - number) else this
}

internal fun PregnancyDetails.toForm(): PregnancyForm = PregnancyForm(
    dueDate = dueDate,
    basis = dueDateBasis,
    babies = babyNumbers,
    names = babyNumbers.associateWith { nameOf(it).orEmpty() },
    note = note.orEmpty(),
    genders = genders,
)
