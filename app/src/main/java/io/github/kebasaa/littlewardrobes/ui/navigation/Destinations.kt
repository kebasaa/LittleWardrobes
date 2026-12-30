package io.github.kebasaa.littlewardrobes.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.about.AboutRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.PregnancyRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.tabs.PregnancyGrowthRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.tabs.PregnancyMilestonesRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.tabs.PregnancyWardrobeRoute
import io.github.kebasaa.littlewardrobes.ui.settings.SettingsRoute
import io.github.kebasaa.littlewardrobes.ui.support.SupportRoute
import kotlinx.serialization.Serializable

// Routes of the shell's entry points. They live here because the bottom bar and the overflow
// menu navigate to them; the feature that owns the screen registers the composable for its
// route in its own graph (and its inner routes in its own package). Until then AppNavHost
// shows a placeholder.

@Serializable data object WardrobeRoute

@Serializable data object TimelineRoute

@Serializable data object GrowthRoute

@Serializable data object MilestonesRoute

@Serializable data object HouseholdRoute

@Serializable data object BackupRoute

/**
 * The bottom bar (work_plan.md B2 "Main navigation", NAV-04). A child opens on the first.
 *
 * @param route the tab of a child.
 * @param pregnancyRoute the same tab of a pregnancy (B11), which opens on its timeline. These are routes
 *   of their own, so that what the bottom bar remembers of one profile never opens for the other kind.
 */
enum class TopLevelDestination(
    val route: Any,
    val pregnancyRoute: Any,
    @param:StringRes val labelRes: Int,
    @param:DrawableRes val iconRes: Int,
) {
    WARDROBE(WardrobeRoute, PregnancyWardrobeRoute, R.string.nav_wardrobe, R.drawable.ic_nav_wardrobe),
    TIMELINE(TimelineRoute, PregnancyRoute, R.string.nav_timeline, R.drawable.ic_nav_timeline),
    GROWTH(GrowthRoute, PregnancyGrowthRoute, R.string.nav_growth, R.drawable.ic_nav_growth),
    MILESTONES(
        MilestonesRoute,
        PregnancyMilestonesRoute,
        R.string.nav_milestones,
        R.drawable.ic_nav_milestones,
    ),
}

/** The screens in the top bar's overflow menu, in menu order. */
enum class OverflowDestination(val route: Any, @param:StringRes val labelRes: Int) {
    HOUSEHOLD(HouseholdRoute, R.string.menu_household),
    BACKUP(BackupRoute, R.string.menu_backup),
    SETTINGS(SettingsRoute, R.string.menu_settings),
    SUPPORT(SupportRoute, R.string.menu_support),
    ABOUT(AboutRoute, R.string.menu_about),
}
