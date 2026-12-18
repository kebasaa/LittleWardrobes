package io.github.kebasaa.littlewardrobes.ui.pregnancy.birth

import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.LocalDateSerializer
import io.github.kebasaa.littlewardrobes.data.repo.BabyBirth
import io.github.kebasaa.littlewardrobes.data.repo.ExpectedBaby
import io.github.kebasaa.littlewardrobes.ui.children.BirthValues
import java.time.LocalDate
import kotlinx.serialization.Serializable

/** The birth of one baby as typed. Only the date is needed. */
@Serializable
internal data class BabyBirthForm(
    /** Which baby (`Child.babyIndex`). */
    val number: Int,
    /** Switched off, the baby is set aside and its birth can be entered later. */
    val isIncluded: Boolean = true,
    @Serializable(with = LocalDateSerializer::class) val birthDate: LocalDate? = null,
    val name: String = "",
    val gender: Gender = Gender.NEUTRAL,
    val values: BirthValues = BirthValues(),
) {
    constructor(baby: ExpectedBaby) : this(
        number = baby.number,
        name = baby.name.orEmpty(),
        gender = baby.gender,
        values = BirthValues(baby.birthWeightG, baby.birthLengthCm),
    )

    /** Today counts as born. */
    fun hasDate(today: LocalDate): Boolean = birthDate != null && !birthDate.isAfter(today)

    /** Null as long as the date is missing, or the weight or the length cannot be right. */
    fun toBirth(today: LocalDate): BabyBirth? {
        if (birthDate == null || !hasDate(today) || !values.isValid) return null
        return BabyBirth(
            birthDate = birthDate,
            name = name.trim().ifEmpty { null },
            gender = gender,
            weightG = values.weightG,
            lengthCm = values.lengthCm,
        )
    }
}

/** What is in the form of "The baby is born" (PREG-07), one part for each baby. */
@Serializable
internal data class BirthForm(val babies: List<BabyBirthForm>) {
    /** Those that are entered now. */
    val included: List<BabyBirthForm> get() = babies.filter { it.isIncluded }

    fun changed(number: Int, change: (BabyBirthForm) -> BabyBirthForm): BirthForm =
        copy(babies = babies.map { if (it.number == number) change(it) else it })

    /** The first baby for which something is missing or wrong; null if the form can be saved. */
    fun firstIncomplete(today: LocalDate): Int? = included.firstOrNull { it.toBirth(today) == null }?.number

    /** What to save, by the number of the baby; null as long as something is missing or wrong. */
    fun toBirths(today: LocalDate): Map<Int, BabyBirth>? {
        val births = included.associate { it.number to it.toBirth(today) }
        val complete = births.mapNotNull { (number, birth) -> birth?.let { number to it } }.toMap()
        return complete.takeIf { it.isNotEmpty() && it.size == births.size }
    }
}
