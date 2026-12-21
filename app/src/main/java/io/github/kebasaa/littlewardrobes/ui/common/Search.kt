package io.github.kebasaa.littlewardrobes.ui.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import java.text.Normalizer
import java.util.Locale

/** Accents, once they are separated from their letters, and what may be left out of a word. */
private val IGNORED = Regex("[\\p{Mn}'’\\-]")

/** Spaces of any kind, also the one that does not break. */
private val SPACES = Regex("[\\s\\u00A0]+")

/** Without capitals, accents and hyphens, so that "tshirt" finds "T-shirt" and "pique" "piqué". */
internal fun String.forSearch(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(IGNORED, "").lowercase(Locale.ROOT)

/** The words of [query] as [forSearch] makes them; a result has to contain all of them. */
internal fun searchWords(query: String): List<String> =
    query.forSearch().split(SPACES).filter { it.isNotEmpty() }

/**
 * The search above a list: its results change while typing, so "Done" only closes the keyboard.
 *
 * @param placeholder what is searched, e.g. "Search milestones".
 */
@Composable
internal fun SearchField(query: String, onChange: (String) -> Unit, placeholder: String) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
        trailingIcon = if (query.isEmpty()) {
            null
        } else {
            {
                IconButton(onClick = { onChange("") }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_media_close),
                        contentDescription = stringResource(R.string.common_search_clear),
                    )
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    )
}
