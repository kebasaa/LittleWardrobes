package io.github.kebasaa.littlewardrobes.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.domain.children.AgeBasis
import io.github.kebasaa.littlewardrobes.domain.pregnancy.WeekCount
import io.github.kebasaa.littlewardrobes.ui.pregnancy.gestationalAgeText

/**
 * Says that a comparison uses the corrected age of a child born early (GRO-07): "Corrected age: born at 32 weeks + 4
 * days, the age is counted from the due date until 2 years." Nothing for a child whose age is not corrected.
 */
@Composable
fun CorrectedAgeNote(basis: AgeBasis, modifier: Modifier = Modifier) {
    val gestation = basis.gestation ?: return
    val born = gestationalAgeText(LocalResources.current, gestation, WeekCount.COMPLETED)
    Text(
        text = stringResource(R.string.corrected_age_note, born),
        modifier = modifier,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
