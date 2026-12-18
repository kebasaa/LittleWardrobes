package io.github.kebasaa.littlewardrobes.ui.transfer.suggestions

import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.repo.ChildDetails
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKey
import io.github.kebasaa.littlewardrobes.data.repo.ProfileKind
import io.github.kebasaa.littlewardrobes.ui.inventory.recordSize
import java.time.LocalDate
import kotlinx.coroutines.runBlocking

/** Adds a child of this age whose size in use is [sizeKey]. Returns its ID. */
fun LittleWardrobesApp.addSibling(
    name: String,
    ageMonths: Long,
    sizeKey: String,
    gender: Gender = Gender.NEUTRAL,
): String {
    val child = runBlocking {
        container.children.create(
            ChildDetails(birthDate = LocalDate.now().minusMonths(ageMonths), gender = gender, name = name),
        )
    }
    recordSize(child.id, sizeKey)
    return child.id
}

/** The app then opens with the wardrobe of this child. */
fun LittleWardrobesApp.select(childId: String) =
    runBlocking { container.profiles.select(ProfileKey(ProfileKind.CHILD, childId)) }
