package io.github.kebasaa.littlewardrobes.ui.prediction

import io.github.kebasaa.littlewardrobes.data.repo.SizeStatus
import io.github.kebasaa.littlewardrobes.domain.prediction.LineCount
import io.github.kebasaa.littlewardrobes.domain.prediction.SizeBasis
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlot
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots

/**
 * A yes/no question about an outgrown size (PRED-07): whether to move what is still wanted there to the size
 * in use now or, if nothing is wanted there any more, whether to take the size out of the wardrobe.
 */
data class OutgrownQuestion(
    val size: SizeSlot,
    /** The size in use now. */
    val current: SizeSlot,
    /** How many pieces are still wanted in [size]. */
    val wantedCount: Int,
    /** How many pieces the family has in [size]. */
    val haveCount: Int,
) {
    val isAboutMoving: Boolean get() = wantedCount > 0
}

/**
 * The question to ask, about the largest outgrown size with clothes in it: that one was in use last. Null if
 * there is nothing to ask. Never from the age alone: that is too rough to call the clothes a child may be
 * wearing outgrown.
 *
 * @param answered the sizes not to ask about again.
 */
internal fun outgrownQuestion(
    slots: SizeSlots,
    status: SizeStatus,
    lines: List<LineCount>,
    answered: Set<String>,
): OutgrownQuestion? {
    val basis = status.prediction?.basis
    if (basis == null || basis == SizeBasis.Age) return null
    return slots.all.take(slots.indexOf(status.current.key))
        .asReversed()
        .filter { it.key !in answered }
        .firstNotNullOfOrNull { questionAbout(it, status, lines) }
}

/** The question about [size] with the numbers of now. Null if it is not outgrown, or has no clothes in it. */
internal fun questionAbout(size: SizeSlot, status: SizeStatus, lines: List<LineCount>): OutgrownQuestion? {
    val inSize = lines.filter { it.sizeKey == size.key }
    if (inSize.isEmpty() || size.euSize >= status.current.euSize) return null
    return OutgrownQuestion(
        size = size,
        current = status.current,
        wantedCount = inSize.sumOf { (it.want - it.have).coerceAtLeast(0) },
        haveCount = inSize.sumOf { it.have },
    )
}
