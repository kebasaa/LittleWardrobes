package io.github.kebasaa.littlewardrobes.ui.milestones

import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDefinitionEntity
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDomain
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.repo.Achieved
import io.github.kebasaa.littlewardrobes.data.repo.MilestoneDetails
import io.github.kebasaa.littlewardrobes.data.repo.OwnMilestoneDetails
import kotlinx.coroutines.runBlocking

/** @param key of the catalogue, or a whole `definitionKey`. */
fun LittleWardrobesApp.addMilestone(
    childId: String,
    key: String,
    achieved: Achieved,
    notes: String? = null,
    media: List<String> = emptyList(),
): MilestoneRecordEntity = runBlocking {
    val definitionKey = if (':' in key) key else MilestoneRecordEntity.builtInKey(key)
    checkNotNull(container.milestones.record(childId, definitionKey, MilestoneDetails(achieved, notes), media))
}

fun LittleWardrobesApp.addOwnMilestone(
    name: String,
    domain: MilestoneDomain = MilestoneDomain.SOCIAL,
): MilestoneDefinitionEntity = runBlocking { container.milestones.addOwn(OwnMilestoneDetails(name, domain)) }
