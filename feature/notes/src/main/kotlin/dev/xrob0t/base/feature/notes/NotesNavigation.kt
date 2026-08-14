package dev.xrob0t.base.feature.notes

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

/** Null for a new note, an id for an existing one. */
@Serializable
@SerialName("note-edit")
data class NoteEditRoute(val noteId: Long? = null)

fun NavGraphBuilder.notesSection(navController: NavController) {
    composable<NotesRoute> {
        NotesScreen(
            onOpenNote = { navController.navigate(NoteEditRoute(it.value)) },
            onNewNote = { navController.navigate(NoteEditRoute()) },
        )
    }

    composable<NotesForExerciseRoute> {
        NotesScreen(
            onOpenNote = { navController.navigate(NoteEditRoute(it.value)) },
            onNewNote = { navController.navigate(NoteEditRoute()) },
        )
    }

    composable<NoteEditRoute> {
        NoteEditScreen(onDone = { navController.popBackStack() })
    }
}
