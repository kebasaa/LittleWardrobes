package io.github.kebasaa.littlewardrobes.ui.common

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.unit.dp

/**
 * A button that opens a web page in the browser; the app itself connects only to the household's phones. On a
 * phone without a browser it does nothing.
 *
 * @param outlined for a page that is the point of the screen; without it, it looks like a link within a text.
 */
@Composable
fun LinkButton(text: String, url: String, modifier: Modifier = Modifier, outlined: Boolean = false) {
    val uriHandler = LocalUriHandler.current
    val onClick = { uriHandler.openIfPossible(url) }
    if (outlined) {
        OutlinedButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp)) { Text(text) }
    } else {
        TextButton(onClick = onClick, modifier = modifier) { Text(text) }
    }
}

private fun UriHandler.openIfPossible(url: String) {
    // A phone without a browser has nothing to open it with.
    try {
        openUri(url)
    } catch (e: IllegalArgumentException) {
        // Compose reports a missing browser this way.
    } catch (e: ActivityNotFoundException) {
        // Older versions of Compose let this through.
    }
}
