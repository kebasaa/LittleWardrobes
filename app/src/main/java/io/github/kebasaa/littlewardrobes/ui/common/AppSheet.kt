package io.github.kebasaa.littlewardrobes.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import kotlinx.coroutines.launch

/**
 * A sheet from the bottom of the screen with a title and a cross: what can be added, an item of the wardrobe.
 *
 * @param onClose the sheet has gone: take it out of the page.
 * @param header in place of the title alone, e.g. with a drawing; the cross stays at its end.
 * @param content gets a function that closes the sheet first and then does something, such as opening a form.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppSheet(
    title: String,
    onClose: () -> Unit,
    header: @Composable (title: String) -> Unit = { SheetTitle(it) },
    content: @Composable ColumnScope.(closeAnd: (() -> Unit) -> Unit) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val closeAnd: (() -> Unit) -> Unit = { action ->
        scope.launch {
            sheetState.hide()
            onClose()
            action()
        }
    }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        dragHandle = null,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, top = 14.dp, end = 20.dp, bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
                Column(
                    Modifier
                        .weight(1f)
                        .padding(top = 8.dp),
                ) {
                    header(title)
                }
                IconButton(onClick = { closeAnd {} }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_media_close),
                        contentDescription = stringResource(R.string.media_close),
                    )
                }
            }
            content(closeAnd)
        }
    }
}

/** The title of an [AppSheet]. */
@Composable
internal fun SheetTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        modifier = modifier.semantics { heading() },
    )
}

/** One of a few things to choose from in an [AppSheet], over its whole width. */
@Composable
internal fun SheetChoice(text: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .heightIn(min = 56.dp)
                .padding(16.dp),
        )
    }
}
