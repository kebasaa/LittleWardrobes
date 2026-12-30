package io.github.kebasaa.littlewardrobes.ui.support

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.common.LinkButton
import io.github.kebasaa.littlewardrobes.ui.common.SecondaryScreenScaffold

/**
 * The donation pages. Donations are voluntary and unlock nothing, and the app never asks for one by itself: this
 * screen opens only from the menu and from About. It changes no data, so a phone with viewing only has it too.
 */
@Composable
fun SupportScreen(onBack: () -> Unit) {
    SecondaryScreenScaffold(title = stringResource(R.string.menu_support), onBack = onBack) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
        ) {
            Text(text = stringResource(R.string.support_free), style = MaterialTheme.typography.titleMedium)
            Text(text = stringResource(R.string.support_voluntary), style = MaterialTheme.typography.bodyLarge)
            DonationPage.entries.forEach { page ->
                LinkButton(
                    text = stringResource(page.labelRes),
                    url = page.url,
                    modifier = Modifier.fillMaxWidth(),
                    outlined = true,
                )
            }
            Text(
                text = stringResource(R.string.support_opens_browser),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
