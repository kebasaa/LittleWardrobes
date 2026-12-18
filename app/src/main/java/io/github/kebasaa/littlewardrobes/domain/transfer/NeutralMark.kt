package io.github.kebasaa.littlewardrobes.domain.transfer

/**
 * How many pieces of a line of clothing the parents marked as neutral (XFER-08). Those are suggested for a younger
 * sibling of any gender.
 *
 * @property count null if all pieces are neutral, however many there are. Never set without the mark.
 */
data class NeutralMark(val isMarked: Boolean, val count: Int? = null) {
    init {
        require(isMarked || count == null) { "A number without the mark" }
    }

    /** How many of [have] pieces are neutral. */
    fun piecesOf(have: Int): Int = if (isMarked) minOf(count ?: have, have) else 0

    /** Whether all of [have] pieces are neutral. For a mere wish, without any, whether it is marked. */
    fun coversAll(have: Int): Boolean = isMarked && (count == null || count >= have)

    /**
     * The mark of two merged lines, with [have] and [otherHave] pieces: the neutral ones are added up. A line
     * without any pieces is a mere wish and does not count beside one with some; two wishes are neutral only if
     * both are.
     */
    fun together(have: Int, other: NeutralMark, otherHave: Int): NeutralMark = when {
        have > 0 && otherHave == 0 -> this
        have == 0 && otherHave > 0 -> other
        have == 0 -> if (isMarked && other.isMarked) All else None
        else -> of(piecesOf(have) + other.piecesOf(otherHave), have + otherHave)
    }

    companion object {
        val None = NeutralMark(isMarked = false)
        val All = NeutralMark(isMarked = true)

        /** The mark for [pieces] neutral ones of [have]. */
        fun of(pieces: Int, have: Int): NeutralMark = when {
            pieces <= 0 -> None
            pieces >= have -> All
            else -> NeutralMark(isMarked = true, count = pieces)
        }
    }
}
