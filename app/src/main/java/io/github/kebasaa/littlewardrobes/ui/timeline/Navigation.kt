package io.github.kebasaa.littlewardrobes.ui.timeline

import androidx.compose.runtime.remember
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.kebasaa.littlewardrobes.ui.common.ChangeScreen
import io.github.kebasaa.littlewardrobes.ui.common.RemovalKind
import io.github.kebasaa.littlewardrobes.ui.common.removalFrom
import io.github.kebasaa.littlewardrobes.ui.common.returnWithRemoval
import io.github.kebasaa.littlewardrobes.ui.navigation.TimelineRoute
import io.github.kebasaa.littlewardrobes.ui.timeline.details.EntryScreen
import io.github.kebasaa.littlewardrobes.ui.timeline.events.AddEntryButton
import io.github.kebasaa.littlewardrobes.ui.timeline.events.EventFormScreen
import io.github.kebasaa.littlewardrobes.ui.timeline.feed.TimelineScreen
import io.github.kebasaa.littlewardrobes.ui.timeline.photos.ChildPhotoFormScreen
import io.github.kebasaa.littlewardrobes.ui.timeline.photos.ChildPhotosScreen
import io.github.kebasaa.littlewardrobes.ui.timeline.photos.PhotoReminderScreen
import kotlinx.serialization.Serializable

/**
 * Adds photos of a child, or changes the entry [eventId]. A screen that leads here with an ID has to
 * offer the undo of a removal, see `removalFrom`.
 */
@Serializable
data class ChildPhotoFormRoute(val childId: String, val eventId: String? = null)

/** The photo series of a child, starting at the entry [eventId] or at the newest photo. */
@Serializable
data class ChildPhotosRoute(val childId: String, val eventId: String? = null)

/** Adds another event, or opens [eventId]. For the undo, see [ChildPhotoFormRoute]. */
@Serializable
data class EventFormRoute(val childId: String, val eventId: String? = null)

/**
 * Shows the event [recordId], or with [definitionKey] the record of that milestone, on a phone with viewing only: the
 * forms are closed there.
 */
@Serializable
data class EntryRoute(val childId: String, val recordId: String, val definitionKey: String? = null)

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
                removalFrom(entry, RemovalKind.GROWTH),
                removalFrom(entry, RemovalKind.SHOES),
                removalFrom(entry, RemovalKind.MILESTONE),
                removalFrom(entry, RemovalKind.TIMELINE),
                removalFrom(entry, RemovalKind.PREGNANCY_ENTRY),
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
            removal = removalFrom(entry, RemovalKind.TIMELINE),
        )
    }
    composable<ChildPhotoFormRoute> { entry ->
        ChangeScreen(onBack = { navController.navigateUp() }) {
            ChildPhotoFormScreen(
                onBack = { navController.navigateUp() },
                onRemoved = { navController.returnWithRemoval(RemovalKind.TIMELINE, it) },
                onOpenReminder = { open(PhotoReminderRoute(entry.toRoute<ChildPhotoFormRoute>().childId)) },
            )
        }
    }
    composable<EventFormRoute> {
        ChangeScreen(onBack = { navController.navigateUp() }) {
            EventFormScreen(
                onBack = { navController.navigateUp() },
                onRemoved = { navController.returnWithRemoval(RemovalKind.TIMELINE, it) },
            )
        }
    }
    composable<EntryRoute> { entry ->
        val route = remember(entry) { entry.toRoute<EntryRoute>() }
        EntryScreen(route = route, onBack = { navController.navigateUp() })
    }
    composable<PhotoReminderRoute> { entry ->
        ChangeScreen(onBack = { navController.navigateUp() }) {
            PhotoReminderScreen(
                childId = entry.toRoute<PhotoReminderRoute>().childId,
                onBack = { navController.navigateUp() },
            )
        }
    }
}
