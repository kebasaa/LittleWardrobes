package io.github.kebasaa.littlewardrobes.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController

/**
 * What a form has removed, each under a key of its own: the timeline offers the undo of all of them, and each
 * screen calls back its own repository.
 */
enum class RemovalKind(internal val key: String) {
    /** A measurement or a clothing size. */
    GROWTH("growth.removedId"),

    /** A milestone record. */
    MILESTONE("milestones.removedId"),

    /** A child photo or another event of the timeline. */
    TIMELINE("timeline.removedId"),

    /** An entry of a pregnancy. */
    PREGNANCY_ENTRY("pregnancy.removedEntryId"),

    /** A shoe size the parents set. */
    SHOES("shoes.removedId"),
}

/** What the form that returned to the screen of [entry] has removed, for [UndoRemoval]. */
@Composable
fun removalFrom(entry: NavBackStackEntry, kind: RemovalKind): Removal {
    val ids = remember(entry, kind) { entry.savedStateHandle.getStateFlow<String?>(kind.key, null) }
    val id by ids.collectAsStateWithLifecycle()
    return Removal(id) { entry.savedStateHandle.set<String?>(kind.key, null) }
}

/** Closes a form and tells the screen before it that the form has removed the row [id]. */
fun NavController.returnWithRemoval(kind: RemovalKind, id: String) {
    previousBackStackEntry?.savedStateHandle?.set(kind.key, id)
    navigateUp()
}
