package io.github.kebasaa.littlewardrobes.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R

/**
 * What a form has just removed: the screen it returns to offers to undo it ([UndoRemoval]). The form
 * cannot do that itself, since it closes. The navigation passes it on ([removalFrom],
 * [returnWithRemoval]).
 *
 * @param id of the row, null if there is nothing to undo.
 * @param onHandled the message has gone, with or without undoing.
 */
class Removal(val id: String?, val onHandled: () -> Unit)

/** [content] with the message to undo [removal] at the bottom, above a floating button. */
@Composable
internal fun UndoRemoval(
    removal: Removal,
    message: String,
    onUndo: (id: String) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val messages = remember { SnackbarHostState() }
    val currentRemoval by rememberUpdatedState(removal)
    val currentOnUndo by rememberUpdatedState(onUndo)
    val undo = stringResource(R.string.growth_undo)
    Box(modifier.fillMaxSize()) {
        content()
        SnackbarHost(
            hostState = messages,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 80.dp),
        )
    }
    val canChange = LocalCanChange.current
    LaunchedEffect(removal.id) {
        val id = removal.id ?: return@LaunchedEffect
        // A phone with viewing only removes nothing, and undoes nothing.
        if (!canChange) {
            currentRemoval.onHandled()
            return@LaunchedEffect
        }
        val result = messages.showSnackbar(message, actionLabel = undo, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) currentOnUndo(id)
        currentRemoval.onHandled()
    }
}
