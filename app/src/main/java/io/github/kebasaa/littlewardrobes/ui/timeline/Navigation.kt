package io.github.kebasaa.littlewardrobes.ui.timeline

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.kebasaa.littlewardrobes.ui.common.Removal
import io.github.kebasaa.littlewardrobes.ui.growth.removalFrom
import io.github.kebasaa.littlewardrobes.ui.milestones.milestoneRemovalFrom
import io.github.kebasaa.littlewardrobes.ui.navigation.TimelineRoute
import io.github.kebasaa.littlewardrobes.ui.pregnancy.entryRemovalFrom
import io.github.kebasaa.littlewardrobes.ui.timeline.events.AddEntryButton
import io.github.kebasaa.littlewardrobes.ui.timeline.events.EventFormScreen
import io.github.kebasaa.littlewardrobes.ui.timeline.feed.TimelineScreen
import io.github.kebasaa.littlewardrobes.ui.timeline.photos.ChildPhotoFormScreen
import io.github.kebasaa.littlewardrobes.ui.timeline.photos.ChildPhotosScreen
import io.github.kebasaa.littlewardrobes.ui.timeline.photos.PhotoReminderScreen
import kotlinx.serialization.Serializable

/**
 * Adds photos of a child, or changes the entry [eventId]. A screen that leads here with an ID has to
 * offer the undo of a removal, see [timelineRemovalFrom].
 */
@Serializable
data class ChildPhotoFormRoute(val childId: String, val eventId: String? = null)

/** The photo series of a child, starting at the entry [eventId] or at the newest photo. */
@Serializable
data class ChildPhotosRoute(val childId: String, val eventId: String? = null)

/** Adds another event, or opens [eventId]. For the undo, see [ChildPhotoFormRoute]. */
@Serializable
data class EventFormRoute(val childId: String, val eventId: String? = null)

/** The photo reminder of a child on this phone. */
@Serializable
data class PhotoReminderRoute(val childId: String)

/**
 * The Timeline tab, with the screens of child photos and other events; one line in
 * ui/navigation/AppNavHost.kt. The screens of the other entries belong to their features (`routeOf` in
 * feed/TimelineScreen.kt).
 */
fun NavGraphBuilder.timelineGraph(navController: NavController) {
    val open: (Any) -> Unit = { route -> navController.navigate(route) { launchSingleTop = true } }

    composable<TimelineRoute> { entry ->
        TimelineScreen(
            onOpen = open,
            removals = listOf(
                removalFrom(entry),
                milestoneRemovalFrom(entry),
                timelineRemovalFrom(entry),
                entryRemovalFrom(entry),
            ),
            addButton = { child ->
                AddEntryButton(
                    onAddPhoto = { open(ChildPhotoFormRoute(child.id)) },
                    onAddEvent = { open(EventFormRoute(child.id)) },
                )
            },
        )
    }
    composable<ChildPhotosRoute> { entry ->
        val route = remember(entry) { entry.toRoute<ChildPhotosRoute>() }
        ChildPhotosScreen(
            childId = route.childId,
            eventId = route.eventId,
            onEdit = { eventId -> open(ChildPhotoFormRoute(route.childId, eventId)) },
            onOpenReminder = { open(PhotoReminderRoute(route.childId)) },
            onBack = { navController.navigateUp() },
            removal = timelineRemovalFrom(entry),
        )
    }
    composable<ChildPhotoFormRoute> { entry ->
        ChildPhotoFormScreen(
            onBack = { navController.navigateUp() },
            onRemoved = navController::returnWithRemoval,
            onOpenReminder = { open(PhotoReminderRoute(entry.toRoute<ChildPhotoFormRoute>().childId)) },
        )
    }
    composable<EventFormRoute> {
        EventFormScreen(
            onBack = { navController.navigateUp() },
            onRemoved = navController::returnWithRemoval,
        )
    }
    composable<PhotoReminderRoute> { entry ->
        PhotoReminderScreen(
            childId = entry.toRoute<PhotoReminderRoute>().childId,
            onBack = { navController.navigateUp() },
        )
    }
}

private const val REMOVED_ID = "timeline.removedId"

/** The photo or event that the form which returned to the screen of [entry] has removed, for `UndoRemoval`. */
@Composable
internal fun timelineRemovalFrom(entry: NavBackStackEntry): Removal {
    val ids = remember(entry) { entry.savedStateHandle.getStateFlow<String?>(REMOVED_ID, null) }
    val id by ids.collectAsStateWithLifecycle()
    return Removal(id) { entry.savedStateHandle.set<String?>(REMOVED_ID, null) }
}

/** Closes a form and tells the screen before it that the form has removed the entry [id]. */
private fun NavController.returnWithRemoval(id: String) {
    previousBackStackEntry?.savedStateHandle?.set(REMOVED_ID, id)
    navigateUp()
}
