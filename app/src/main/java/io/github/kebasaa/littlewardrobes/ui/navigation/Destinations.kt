package io.github.kebasaa.littlewardrobes.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.kebasaa.littlewardrobes.R
import io.github.kebasaa.littlewardrobes.ui.about.AboutRoute
import io.github.kebasaa.littlewardrobes.ui.settings.SettingsRoute
import kotlinx.serialization.Serializable

// Routes of the shell's entry points. They live here because the bottom bar and the overflow
// menu navigate to them; the feature that owns the screen registers the composable for its
// route in its own graph (and its inner routes in its own package). Until then AppNavHost
// shows a placeholder.

@Serializable data object WardrobeRoute

@Serializable data object TimelineRoute

@Serializable data object GrowthRoute

@Serializable data object MilestonesRoute

@Serializable data object StorageRoute

@Serializable data object HouseholdRoute

@Serializable data object BackupRoute

/** The bottom bar (work_plan.md B2 "Main navigation", NAV-04). The first is the start. */
enum class TopLevelDestination(
    val route: Any,
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
) {
    WARDROBE(WardrobeRoute, R.string.nav_wardrobe, R.drawable.ic_nav_wardrobe),
    TIMELINE(TimelineRoute, R.string.nav_timeline, R.drawable.ic_nav_timeline),
    GROWTH(GrowthRoute, R.string.nav_growth, R.drawable.ic_nav_growth),
    MILESTONES(MilestonesRoute, R.string.nav_milestones, R.drawable.ic_nav_milestones),
}

/** The top bar's overflow menu, in menu order. */
enum class OverflowDestination(val route: Any, @StringRes val labelRes: Int) {
    STORAGE(StorageRoute, R.string.menu_storage),
    HOUSEHOLD(HouseholdRoute, R.string.menu_household),
    BACKUP(BackupRoute, R.string.menu_backup),
    SETTINGS(SettingsRoute, R.string.menu_settings),
    ABOUT(AboutRoute, R.string.menu_about),
}
