package io.github.kebasaa.littlewardrobes.ui.pregnancy.tabs

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyProfile
import io.github.kebasaa.littlewardrobes.ui.common.TextTabs
import io.github.kebasaa.littlewardrobes.ui.pregnancy.babyLabel

/** The baby a tab shows: the [chosen] one, if the pregnancy (still) counts it, else the first. */
internal fun shownBaby(profile: PregnancyProfile, chosen: Int?): Int =
    profile.babyNumbers.firstOrNull { it == chosen } ?: profile.babyNumbers.first()

/** Which baby a tab shows; nothing if there is only one. */
@Composable
internal fun BabyChoice(profile: PregnancyProfile, shown: Int, onChoose: (babyNumber: Int) -> Unit) {
    if (profile.babyNumbers.size < 2) return
    val resources = LocalResources.current
    TextTabs(
        options = profile.babyNumbers,
        selected = shown,
        onSelect = onChoose,
        modifier = Modifier.fillMaxWidth(),
    ) { number -> babyLabel(resources, profile, number) }
}
