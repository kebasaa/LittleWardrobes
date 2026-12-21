package io.github.kebasaa.littlewardrobes.ui.common

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.kebasaa.littlewardrobes.R

/**
 * The floating button over a list that has entries already.
 *
 * It does not use the variant of Material 3 with `text` and `icon`: that one hides the text from TalkBack
 * (and from tests), which leaves a button without a name.
 *
 * Nothing is shown on a phone with viewing only ([LocalCanChange]).
 */
@Composable
internal fun AddButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (!LocalCanChange.current) return
    ExtendedFloatingActionButton(onClick = onClick, modifier = modifier) {
        Icon(painterResource(R.drawable.ic_add), contentDescription = null)
        Spacer(Modifier.width(12.dp))
        Text(text)
    }
}
