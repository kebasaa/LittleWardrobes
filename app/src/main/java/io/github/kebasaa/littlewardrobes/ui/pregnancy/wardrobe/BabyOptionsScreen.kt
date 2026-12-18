package io.github.kebasaa.littlewardrobes.ui.pregnancy.wardrobe

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.ui.children.childLabel
import io.github.kebasaa.littlewardrobes.ui.children.rememberToday
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancySectionTitle
import io.github.kebasaa.littlewardrobes.ui.settings.SettingsSwitchRow

/**
 * Gender, size system and the four-season view of an expected baby, all optional. Each choice counts
 * at once, as in Settings.
 */
@Composable
internal fun BabyOptionsScreen(
    childId: String,
    onBack: () -> Unit,
    viewModel: ExpectedBabyViewModel = viewModel(factory = ExpectedBabyViewModel.factory(childId)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LeaveIfHidden(state, onBack)
    SecondaryScreenScaffold(title = stringResource(R.string.pregnancy_wardrobe_options), onBack = onBack) { padding ->
        val (baby, number) = state as? ExpectedBabyState.Shown ?: return@SecondaryScreenScaffold
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = childLabel(LocalResources.current, baby, number, rememberToday()),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Text(
                text = stringResource(R.string.pregnancy_wardrobe_options_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Choice(
                title = R.string.child_form_gender,
                options = listOf(
                    Gender.GIRL to R.string.child_label_girl,
                    Gender.BOY to R.string.child_label_boy,
                    Gender.NEUTRAL to R.string.child_form_gender_neutral,
                ),
                selected = baby.gender,
                onSelect = { viewModel.setGender(it) },
            )
            Choice(
                title = R.string.child_form_sizes,
                options = listOf(
                    SizeSystem.EU to R.string.child_form_sizes_eu,
                    SizeSystem.AGE to R.string.child_form_sizes_age,
                ),
                selected = baby.sizeSystem,
                onSelect = { viewModel.setSizeSystem(it) },
            )
            SettingsSwitchRow(
                title = R.string.child_form_four_seasons,
                summary = R.string.child_form_four_seasons_summary,
                checked = baby.fourSeasons,
                onCheckedChange = { viewModel.setFourSeasons(it) },
            )
        }
    }
}

/** One choice out of a few; each whole row is a radio button. */
@Composable
private fun <T> Choice(
    @StringRes title: Int,
    options: List<Pair<T, Int>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    PregnancySectionTitle(stringResource(title))
    Column(Modifier.selectableGroup()) {
        options.forEach { (value, label) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = value == selected,
                        role = Role.RadioButton,
                        onClick = { onSelect(value) },
                    )
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                // The row handles the click; the button only shows the state.
                RadioButton(selected = value == selected, onClick = null)
                Spacer(Modifier.width(16.dp))
                Text(
                    text = stringResource(label),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
