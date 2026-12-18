package io.github.kebasaa.littlewardrobes.ui.pregnancy.tabs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.ui.pregnancy.babyLabel

/** The baby a tab shows: the [chosen] one, if the pregnancy (still) counts it, else the first. */
internal fun shownBaby(profile: PregnancyProfile, chosen: Int?): Int =
    profile.babyNumbers.firstOrNull { it == chosen } ?: profile.babyNumbers.first()

/** Which baby a tab shows; nothing if there is only one. */
@Composable
internal fun BabyChoice(profile: PregnancyProfile, shown: Int, onChoose: (babyNumber: Int) -> Unit) {
    if (profile.babyNumbers.size < 2) return
    val resources = LocalResources.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        profile.babyNumbers.forEach { number ->
            FilterChip(
                selected = number == shown,
                onClick = { onChoose(number) },
                label = { Text(babyLabel(resources, profile, number)) },
            )
        }
    }
}
