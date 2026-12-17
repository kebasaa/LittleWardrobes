package io.github.kebasaa.littlewardrobes.ui.settings.appearance

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.theme.ThemeMode
import io.github.kebasaa.littlewardrobes.ui.theme.dynamicColorAvailable
import io.github.kebasaa.littlewardrobes.ui.theme.systemHasDarkMode

/** Settings > Appearance: theme mode (System default / Light / Dark) and dynamic colour. */
@Composable
fun AppearanceSection(viewModel: AppearanceViewModel = viewModel(factory = AppearanceViewModel.Factory)) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val current = settings ?: return
    AppearanceSectionContent(
        settings = current,
        onThemeModeChange = viewModel::setThemeMode,
        onDynamicColorChange = viewModel::setDynamicColor,
    )
}

@Composable
fun AppearanceSectionContent(
    settings: AppearanceSettings,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        SectionHeader(R.string.appearance_title)
        Text(
            text = stringResource(R.string.appearance_theme),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Column(Modifier.selectableGroup()) {
            ThemeMode.entries.forEach { mode ->
                ThemeModeRow(
                    mode = mode,
                    selected = settings.themeMode == mode,
                    onSelect = { onThemeModeChange(mode) },
                )
            }
        }
        DynamicColorRow(
            checked = settings.dynamicColor,
            onCheckedChange = onDynamicColorChange,
        )
    }
}

@Composable
private fun SectionHeader(@StringRes title: Int) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun ThemeModeRow(mode: ThemeMode, selected: Boolean, onSelect: () -> Unit) {
    val label = when (mode) {
        ThemeMode.SYSTEM -> R.string.theme_system
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 16.dp),
    ) {
        // The row handles the click; the button only shows the state.
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
            if (mode == ThemeMode.SYSTEM && !systemHasDarkMode()) {
                Text(
                    text = stringResource(R.string.theme_system_no_dark_mode),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DynamicColorRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val available = dynamicColorAvailable()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .toggleable(
                value = checked && available,
                enabled = available,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.dynamic_color), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stringResource(
                    if (available) R.string.dynamic_color_summary else R.string.dynamic_color_unavailable,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked && available, onCheckedChange = null, enabled = available)
    }
}
