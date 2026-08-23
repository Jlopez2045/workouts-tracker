package dev.xrob0t.base.feature.notes

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dev.xrob0t.base.feature.notes.edit.NoteEditScreen
import dev.xrob0t.base.feature.notes.list.NotesScreen
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The Notes tab. */
@Serializable
@SerialName("notes")
data object NotesRoute

/**
 * The notes written about one exercise.
 *
 * A route of its own rather than a parameter on [NotesRoute], because that one
 * is a bottom-bar tab: a tab whose identity carried an argument would no longer
 * compare equal to itself in the navigation bar's selected-state logic.
 *
 * The property name must match `NotesViewModel.EXERCISE_ARG`.
 */
@Serializable
@SerialName("notes-for-exercise")
data class NotesForExerciseRoute(val exerciseId: Long)

/**
 * The editor: an existing note by [noteId], or a new one.
 *
 * A new note can arrive with something already in it — a file the user opened,
 * shared, or picked, or text another app sent over. Those are carried as route
 * arguments rather than handed over in a singleton, so an import survives
 * rotation and process death the same way an id does.
 *
 * [importUri] is read once, on arrival; [importText] is the content itself,
 * which is safe here because it reached this process through a Binder
 * transaction already and so is bounded by the same limit the saved state is.
 */
@Serializable
@SerialName("note-edit")
data class NoteEditRoute(
    val noteId: Long? = null,
    val importUri: String? = null,
    val importText: String? = null,
    /** A shared link's page title, when the sender offered one. */
    val importTitle: String? = null,
)

fun NavGraphBuilder.notesSection(navController: NavController) {
    // The tab and the filtered view are the same screen reached two ways, so
    // they are wired once: a difference between them here would be a bug, not a
    // feature.
    composable<NotesRoute> { NotesList(navController) }

    composable<NotesForExerciseRoute> { NotesList(navController) }

    composable<NoteEditRoute> {
        NoteEditScreen(onDone = { navController.popBackStack() })
    }
}

@Composable
private fun NotesList(navController: NavController) {
    NotesScreen(
        onOpenNote = { navController.navigate(NoteEditRoute(it.value)) },
        onNewNote = { navController.navigate(NoteEditRoute()) },
        onOpenFile = { navController.navigate(NoteEditRoute(importUri = it)) },
    )
}
