package io.github.kebasaa.littlewardrobes.ui.pregnancy.birth

import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.repo.BabyBirth
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** Completes a pregnancy: the number of each baby with its date of birth. The babies keep their names. */
fun LittleWardrobesApp.recordBirth(pregnancyId: String, vararg births: Pair<Int, LocalDate>): List<ChildEntity> =
    runBlocking {
        val profile = checkNotNull(container.pregnancies.pregnancy(pregnancyId).first())
        val babies = births.associate { (number, date) ->
            number to BabyBirth(date, name = profile.babies.single { it.number == number }.name)
        }
        container.pregnancies.recordBirth(pregnancyId, babies)
    }
