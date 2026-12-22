package io.github.kebasaa.littlewardrobes.ui.navigation

/** What the "+" of the bottom bar offers for a child (work_plan.md B2 "Main navigation"). */
internal enum class ChildAddChoice { CLOTHES, PHOTO, MEASUREMENT, MILESTONE, SIZE, OTHER }

/** The same for a pregnancy: clothes for the baby, and the kinds of entries. */
internal enum class PregnancyAddChoice { CLOTHES, ULTRASOUND, CHECKUP, TEST, OTHER }

/** All choices for a child, with the one that fits the open tab first: that one is shown larger. */
internal fun childAddChoices(tab: TopLevelDestination): List<ChildAddChoice> = ChildAddChoice.entries.startingWith(
    when (tab) {
        TopLevelDestination.WARDROBE -> ChildAddChoice.CLOTHES
        TopLevelDestination.TIMELINE -> ChildAddChoice.PHOTO
        TopLevelDestination.GROWTH -> ChildAddChoice.MEASUREMENT
        TopLevelDestination.MILESTONES -> ChildAddChoice.MILESTONE
    },
)

/** All choices for a pregnancy, with the one that fits the open tab first. */
internal fun pregnancyAddChoices(tab: TopLevelDestination): List<PregnancyAddChoice> =
    PregnancyAddChoice.entries.startingWith(
        when (tab) {
            TopLevelDestination.WARDROBE -> PregnancyAddChoice.CLOTHES
            TopLevelDestination.TIMELINE, TopLevelDestination.GROWTH, TopLevelDestination.MILESTONES ->
                PregnancyAddChoice.ULTRASOUND
        },
    )

private fun <T> List<T>.startingWith(first: T): List<T> = listOf(first) + filter { it != first }
