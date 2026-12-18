package io.github.kebasaa.littlewardrobes.ui.pregnancy.tabs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import io.github.kebasaa.littlewardrobes.ui.inventory.InventoryLinks
import io.github.kebasaa.littlewardrobes.ui.inventory.InventoryScreen

/**
 * The wardrobe of an expected baby (PREG-13): the same screen as after the birth, for the same profile.
 * Its options are reached from the wardrobe row on the page of the pregnancy.
 */
@Composable
internal fun PregnancyWardrobeTab(profile: PregnancyProfile, links: InventoryLinks) {
    var chosen by rememberSaveable { mutableStateOf<Int?>(null) }
    val shown = shownBaby(profile, chosen)
    Column(Modifier.fillMaxSize()) {
        BabyChoice(profile, shown, onChoose = { chosen = it })
        InventoryScreen(
            childId = FixedIds.expectedBaby(profile.pregnancy.id, shown),
            links = links,
            modifier = Modifier.weight(1f),
        )
    }
}
