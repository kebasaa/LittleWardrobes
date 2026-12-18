package io.github.kebasaa.littlewardrobes.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyRecordsRoute
import io.github.kebasaa.littlewardrobes.ui.settings.appearance.AppearanceSection
import io.github.kebasaa.littlewardrobes.ui.settings.backup.GoogleBackupSection
import io.github.kebasaa.littlewardrobes.ui.settings.notifications.SizeRemindersSection
import io.github.kebasaa.littlewardrobes.ui.settings.pregnancies.PregnanciesSection

/**
 * The Settings screen: one section per settings package. Extension point: a work package
 * with its own settings (e.g. ui/settings/notifications/) adds one line here.
 *
 * @param onOpen shows the screen of a route, for a section that leads to a screen of its own.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit, onOpen: (route: Any) -> Unit) {
    SecondaryScreenScaffold(title = stringResource(R.string.settings_title), onBack = onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            AppearanceSection()
            SizeRemindersSection()
            PregnanciesSection(onOpenRecords = { onOpen(PregnancyRecordsRoute) })
            GoogleBackupSection()
        }
    }
}
