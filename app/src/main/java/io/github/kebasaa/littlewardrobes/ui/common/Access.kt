package io.github.kebasaa.littlewardrobes.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R

/**
 * False on a phone with viewing only (SYNC-15): every add, edit, delete, undo, customise, copy or move, import,
 * birth and household setting is hidden or disabled. "Sync now", export and this phone's own settings stay.
 * `MainActivity` provides it from `AppContainer.access`; shared pieces such as [ActionMenu] and [AddButton] follow it
 * by themselves.
 */
val LocalCanChange = compositionLocalOf { true }

/**
 * A form, or another screen that only changes things, as a route of a feature's navigation: on a phone with
 * viewing only, [ViewingOnlyScreen] stands in for it. That covers a form reached some other way than through the
 * buttons the screens hide, e.g. from a notification.
 */
@Composable
fun ChangeScreen(onBack: () -> Unit, content: @Composable () -> Unit) {
    if (LocalCanChange.current) content() else ViewingOnlyScreen(onBack)
}

/** What a phone with viewing only shows instead of a form: that the changes are made on another phone. */
@Composable
fun ViewingOnlyScreen(onBack: () -> Unit) {
    SecondaryScreenScaffold(title = stringResource(R.string.access_viewing_only_title), onBack = onBack) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.access_viewing_only_text),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
