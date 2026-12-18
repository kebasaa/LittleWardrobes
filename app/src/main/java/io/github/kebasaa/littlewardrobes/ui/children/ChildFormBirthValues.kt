package io.github.kebasaa.littlewardrobes.ui.children

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.growth.formatNumber
import io.github.kebasaa.littlewardrobes.ui.growth.numberCharacters
import io.github.kebasaa.littlewardrobes.ui.growth.parseNumber
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

// What is possible at a birth, chosen wide enough to catch typing errors only. No medical reference.
private val POSSIBLE_WEIGHTS_G = 200..9_999
private val POSSIBLE_LENGTHS_CM = 20.0..70.0

/**
 * The birth weight and the birth length as typed (CHD-09), each of which can be left empty. Shown by
 * [BirthValueFields].
 */
@Serializable
data class BirthValues(
    /** In grams. What can only be kilograms, such as 3.45, is understood too. */
    val weight: String = "",
    /** In centimetres. */
    val length: String = "",
) {
    constructor(weightG: Int?, lengthCm: Double?) : this(
        weight = weightG?.toString().orEmpty(),
        length = lengthCm?.let { formatNumber(it) }.orEmpty(),
    )

    /** "3.45" and "3,45", and also "3.400" with a separator for the thousands. */
    val isWeightInKg: Boolean
        get() {
            val number = parseNumber(weight)
            return number != null && number < 10 && weight.trim().any { !it.isDigit() }
        }

    /** Null if nothing is typed, or nothing possible. */
    val weightG: Int?
        get() {
            val number = parseNumber(weight) ?: return null
            return (if (isWeightInKg) number * 1000 else number).roundToInt().takeIf { it in POSSIBLE_WEIGHTS_G }
        }

    /** To the millimetre. Null if nothing is typed, or nothing possible. */
    val lengthCm: Double?
        get() = parseNumber(length)?.let { (it * 10).roundToInt() / 10.0 }?.takeIf { it in POSSIBLE_LENGTHS_CM }

    val isWeightValid: Boolean get() = weight.isBlank() || weightG != null

    val isLengthValid: Boolean get() = length.isBlank() || lengthCm != null

    val isValid: Boolean get() = isWeightValid && isLengthValid
}

/**
 * The fields for the birth weight and the birth length. For the form of a child, and for "The baby is
 * born" of a pregnancy, there once for each baby.
 *
 * @param showErrors whether to say what cannot be right; not before the first attempt to save.
 * @param hint a line below the fields.
 */
@Composable
internal fun BirthValueFields(
    values: BirthValues,
    onEdit: ((BirthValues) -> BirthValues) -> Unit,
    showErrors: Boolean,
    modifier: Modifier = Modifier,
    hint: String? = null,
) {
    Column(modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        // So that the parents see how a weight in kilograms is understood.
        val grams = values.weightG?.takeIf { values.isWeightInKg }?.let { formatNumber(it.toDouble()) }
        BirthValueField(
            label = R.string.child_form_birth_weight,
            unit = R.string.child_form_grams,
            text = values.weight,
            onTextChange = { text -> onEdit { it.copy(weight = text) } },
            error = R.string.child_form_birth_weight_invalid.takeIf { showErrors && !values.isWeightValid },
            explanation = grams?.let { stringResource(R.string.child_form_birth_weight_is, it) },
            imeAction = ImeAction.Next,
        )
        BirthValueField(
            label = R.string.child_form_birth_length,
            unit = R.string.child_form_centimetres,
            text = values.length,
            onTextChange = { text -> onEdit { it.copy(length = text) } },
            error = R.string.child_form_birth_length_invalid.takeIf { showErrors && !values.isLengthValid },
            explanation = null,
            imeAction = ImeAction.Done,
        )
        if (hint != null) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun BirthValueField(
    @StringRes label: Int,
    @StringRes unit: Int,
    text: String,
    onTextChange: (String) -> Unit,
    @StringRes error: Int?,
    explanation: String?,
    imeAction: ImeAction,
) {
    val below = if (error == null) explanation else stringResource(error)
    OutlinedTextField(
        value = text,
        onValueChange = { onTextChange(numberCharacters(it)) },
        label = { Text(stringResource(label)) },
        suffix = { Text(stringResource(unit)) },
        isError = error != null,
        supportingText = if (below == null) {
            null
        } else {
            {
                Text(
                    text = below,
                    // An explanation changes with every digit and would be read out each time.
                    modifier = if (error == null) {
                        Modifier
                    } else {
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    },
                )
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = imeAction),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    )
}
