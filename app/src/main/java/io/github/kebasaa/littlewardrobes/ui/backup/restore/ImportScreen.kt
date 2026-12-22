package io.github.kebasaa.littlewardrobes.ui.backup.restore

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

/**
 * The import by itself, from the welcome screen: a new phone has nothing to export. Once the result was read, it
 * leads back, where the imported profiles are then.
 */
@Composable
internal fun ImportScreen(onReview: () -> Unit, onBack: () -> Unit) {
    SecondaryScreenScaffold(title = stringResource(R.string.backup_import_welcome), onBack = onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            ImportSection(onReview = onReview, onFinished = onBack)
        }
    }
}
