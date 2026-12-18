package io.github.kebasaa.littlewardrobes.ui.pregnancy

import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.repo.NewMedia
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyDetails
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyEntryDetails
import kotlinx.coroutines.runBlocking

/** Adds a pregnancy to the app's database, e.g. before the activity starts. Returns its ID. */
fun LittleWardrobesApp.addPregnancy(details: PregnancyDetails = PregnancyDetails()): String = runBlocking {
    container.pregnancies.create(details).id
}

/** Returns the ID of the entry. */
fun LittleWardrobesApp.addPregnancyEntry(
    pregnancyId: String,
    details: PregnancyEntryDetails,
    media: List<NewMedia> = emptyList(),
): String = runBlocking { container.pregnancies.addEntry(pregnancyId, details, media).id }
