package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.ChildOrigin

/**
 * Which colour each child and each pregnancy has (work_plan.md B2 "Branding"), by its ID: 0 for the first profile of
 * the household, 1 for the second, and so on. `LookColors.profile` turns the number into colours.
 *
 * Nothing is stored. The numbers follow the order in which the profiles were added, which their IDs tell (UUID version
 * 7 begins with the time), so they are the same on every phone and stay when the parents sort the list or archive a
 * child. A baby that began as a pregnancy has an ID made from that of the pregnancy, so there the pregnancy's counts:
 * the child keeps the colour that the pregnancy had. With several babies, each has its own, and the pregnancy has
 * that of the first.
 */
internal fun profileColorNumbers(origins: List<ChildOrigin>): Map<String, Int> {
    val inOrder = origins.sortedWith(
        compareBy<ChildOrigin> { it.addedWith }.thenBy { it.babyIndex ?: 0 }.thenBy { it.id },
    )
    val numbers = mutableMapOf<String, Int>()
    inOrder.forEachIndexed { index, origin ->
        numbers[origin.id] = index
        val pregnancyId = origin.pregnancyId
        if (pregnancyId != null && origin.addedWith == pregnancyId) numbers.putIfAbsent(pregnancyId, index)
    }
    return numbers
}

/** The ID that tells when the profile was added: its own, or that of the pregnancy it began as. */
private val ChildOrigin.addedWith: String get() = if (id.beginsWithTime()) id else pregnancyId ?: id

/** Whether this is a UUID of version 7, e.g. "018f0c5e-2b1a-7…". */
private fun String.beginsWithTime(): Boolean = getOrNull(UUID_VERSION_POSITION) == '7'

private const val UUID_VERSION_POSITION = 14
