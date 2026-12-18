package io.github.kebasaa.littlewardrobes.ui.pregnancy.form

import io.github.kebasaa.littlewardrobes.data.db.DueDateBasis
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
    val babyCount: Int = 1,
    /** By the number of the baby, from 1. Those above [babyCount] are kept, in case it is raised again. */
    val names: Map<Int, String> = emptyMap(),
    val note: String = "",
) {
    val details: PregnancyDetails
        get() = PregnancyDetails(
            dueDate = dueDate,
            // Says nothing without a date.
            dueDateBasis = basis.takeIf { dueDate != null },
            babyCount = babyCount,
            names = (1..babyCount).map { nameOf(it).trim().ifEmpty { null } },
            note = note.trim().ifEmpty { null },
        )

    /** Only the due date is kept; the first day of the last period follows from it. */
    val lastPeriod: LocalDate? get() = dueDate?.let { lastPeriodFrom(it) }

    fun nameOf(index: Int): String = names[index].orEmpty()

    fun withName(index: Int, name: String): PregnancyForm = copy(names = names + (index to name))

    fun withLastPeriod(date: LocalDate?): PregnancyForm = copy(dueDate = date?.let { dueDateFrom(it) })

    fun withBabies(by: Int): PregnancyForm =
        copy(babyCount = (babyCount + by).coerceIn(1, PregnancyRepository.MAX_BABIES))
}

internal fun PregnancyDetails.toForm(): PregnancyForm = PregnancyForm(
    dueDate = dueDate,
    basis = dueDateBasis,
    babyCount = babyCount,
    names = (1..babyCount).associateWith { nameOf(it).orEmpty() },
    note = note.orEmpty(),
)
