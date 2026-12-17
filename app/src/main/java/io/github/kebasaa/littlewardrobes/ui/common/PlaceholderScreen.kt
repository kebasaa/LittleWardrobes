package io.github.kebasaa.littlewardrobes.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R

/**
 * Stands in for a feature that a later work package builds. With [onBack] it is a secondary
 * screen with its own top bar; without, it sits inside the app shell's bars (a bottom tab).
 */
@Composable
fun PlaceholderScreen(title: String, onBack: (() -> Unit)? = null) {
    if (onBack == null) {
        PlaceholderMessage(Modifier.fillMaxSize())
    } else {
        SecondaryScreenScaffold(title = title, onBack = onBack) { padding ->
            PlaceholderMessage(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
            )
        }
    }
}

@Composable
private fun PlaceholderMessage(modifier: Modifier) {
    Box(modifier.padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.placeholder_coming),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
