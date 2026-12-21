package io.github.kebasaa.littlewardrobes.ui.inventory.customise

import androidx.annotation.StringRes
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.data.db.Gender

// Clothes without the neutral mark count as those of the child's gender (XFER-08), so taking the mark away
// makes them girls' or boys' clothes. A neutral child's clothes all count as neutral: the mark is not offered
// there, but one that came along with a copy or move can be taken away.

/** On the button that takes the mark away. */
@StringRes
internal fun backToGenderText(gender: Gender): Int = when (gender) {
    Gender.GIRL -> R.string.suggestion_neutral_to_girl
    Gender.BOY -> R.string.suggestion_neutral_to_boy
    Gender.NEUTRAL -> R.string.suggestion_neutral_remove
}

/** On the button of a marked line with several pieces, which opens the question how many are neutral. */
@StringRes
internal fun neutralOrText(gender: Gender): Int =
    if (gender == Gender.GIRL) R.string.suggestion_neutral_or_girl else R.string.suggestion_neutral_or_boy

/** After the mark was taken away. */
@StringRes
internal fun isOfGenderText(gender: Gender): Int = when (gender) {
    Gender.GIRL -> R.string.suggestion_neutral_now_girl
    Gender.BOY -> R.string.suggestion_neutral_now_boy
    Gender.NEUTRAL -> R.string.suggestion_neutral_removed
}
