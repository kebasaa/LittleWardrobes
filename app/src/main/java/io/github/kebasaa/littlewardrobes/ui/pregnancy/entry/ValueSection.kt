package io.github.kebasaa.littlewardrobes.ui.pregnancy.entry

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.growth.numberCharacters

/**
 * The number fields of the mother or of one baby below a title that opens and closes them. They are
 * open from the start if something is entered.
 *
 * @param toCheck the field that stops the entry from being saved, if it is one of these. It gets the
 *   focus, and so comes into view, whenever saving has failed ([failedSaves]).
 * @param isFilled something is entered in [more].
 * @param more further fields below the numbers.
 */
@Composable
internal fun ValueSection(
    title: String,
    values: List<PregnancyValue>,
    texts: Map<PregnancyValue, String>,
    failedSaves: Int,
    toCheck: PregnancyValue?,
    onTextChange: (PregnancyValue, String) -> Unit,
    isFilled: Boolean = false,
    more: @Composable () -> Unit = {},
) {
    var expanded by rememberSaveable { mutableStateOf(isFilled || texts.values.any { it.isNotBlank() }) }
    val showErrors = failedSaves > 0
    val open = expanded || (showErrors && toCheck != null)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(if (open) R.string.pregnancy_hide else R.string.pregnancy_show),
                role = Role.Button,
                onClick = { expanded = !open },
            )
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painter = painterResource(R.drawable.ic_keyboard_arrow_down),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.rotate(if (open) 180f else 0f),
        )
    }
    if (open) {
        values.forEach { value ->
            NumberField(
                value = value,
                text = texts[value].orEmpty(),
                onTextChange = { onTextChange(value, it) },
                isInvalid = showErrors && texts.isInvalid(value),
                focusAfter = if (value == toCheck) failedSaves else 0,
            )
        }
        more()
    }
}

/** @param focusAfter how often saving has failed because of this field; 0: not at all. */
@Composable
private fun NumberField(
    value: PregnancyValue,
    text: String,
    onTextChange: (String) -> Unit,
    isInvalid: Boolean,
    focusAfter: Int,
) {
    val focus = remember { FocusRequester() }
    var focusedAfter by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(focusAfter) {
        // Once for each failed attempt, not while another number is being corrected.
        if (focusAfter > focusedAfter) {
            focusedAfter = focusAfter
            focus.requestFocus()
        }
    }
    OutlinedTextField(
        value = text,
        onValueChange = { onTextChange(numberCharacters(it)) },
        label = { Text(stringResource(value.label)) },
        suffix = { Text(stringResource(value.unit)) },
        isError = isInvalid,
        supportingText = if (isInvalid) {
            {
                Text(
                    text = stringResource(R.string.pregnancy_number_check, stringResource(value.unit)),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        } else {
            null
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (value.isWhole) KeyboardType.Number else KeyboardType.Decimal,
            imeAction = ImeAction.Next,
        ),
        modifier = Modifier
            .focusRequester(focus)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    )
}
