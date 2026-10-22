package dev.xrob0t.base.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import dev.xrob0t.base.core.database.entity.ExerciseEntity
import dev.xrob0t.base.core.database.entity.ExerciseMuscleEntity
import dev.xrob0t.base.core.database.entity.ExerciseSetupRevisionEntity
import dev.xrob0t.base.core.database.entity.NoteEntity
import dev.xrob0t.base.core.database.entity.NoteExerciseEntity
import dev.xrob0t.base.core.database.entity.NoteTagEntity
import dev.xrob0t.base.core.database.entity.RoutineBlockEntity
import dev.xrob0t.base.core.database.entity.RoutineEntity
import dev.xrob0t.base.core.database.entity.RoutineStepEntity
import dev.xrob0t.base.core.database.entity.SessionStepEntity
import dev.xrob0t.base.core.database.entity.WorkoutSessionEntity

/**
 * Whole-database read and replace, for backup and restore.
 *
 * Deliberately row-shaped rather than domain-shaped: a backup's job is to bring
 * back exactly what was there, including ids and timestamps that the domain
 * types do not carry. The other DAOs stay the only way the *app* touches data.
 */
@Dao
// One read, one insert and one delete per table, and there are eleven tables. The
// count is the schema's, not a design's: splitting it would put the halves of a
// restore in two DAOs and so in two transactions, which is the one thing this
// must never be.
@Suppress("TooManyFunctions")
interface BackupDao {
    @Query("SELECT * FROM exercises ORDER BY id")
    suspend fun allExercises(): List<ExerciseEntity>

    @Query("SELECT * FROM exercise_muscles ORDER BY exercise_id")
    suspend fun allExerciseMuscles(): List<ExerciseMuscleEntity>

    @Query("SELECT * FROM exercise_setup_revisions ORDER BY exercise_id, recorded_at_utc_millis, id")
    suspend fun allSetupRevisions(): List<ExerciseSetupRevisionEntity>

    @Query("SELECT * FROM routines ORDER BY id")
    suspend fun allRoutines(): List<RoutineEntity>

    @Query("SELECT * FROM routine_blocks ORDER BY id")
    suspend fun allBlocks(): List<RoutineBlockEntity>

    @Query("SELECT * FROM routine_steps ORDER BY id")
    suspend fun allSteps(): List<RoutineStepEntity>

    @Query("SELECT * FROM workout_sessions ORDER BY id")
    suspend fun allSessions(): List<WorkoutSessionEntity>

    @Query("SELECT * FROM session_steps ORDER BY id")
    suspend fun allSessionSteps(): List<SessionStepEntity>

    @Query("SELECT * FROM notes ORDER BY id")
    suspend fun allNotes(): List<NoteEntity>

    @Query("SELECT * FROM note_tags ORDER BY note_id, tag")
    suspend fun allNoteTags(): List<NoteTagEntity>

    @Query("SELECT * FROM note_exercises ORDER BY note_id, position")
    suspend fun allNoteExercises(): List<NoteExerciseEntity>

    /**
     * Every table, read inside one transaction.
     *
     * Separate reads could otherwise straddle a workout being finished, and
     * a backup that holds a session without its sets is a backup that restores
     * into something that never happened.
     */
    @Transaction
    suspend fun readAll() = BackupTables(
        exercises = allExercises(),
        muscles = allExerciseMuscles(),
        setupRevisions = allSetupRevisions(),
        routines = allRoutines(),
        blocks = allBlocks(),
        steps = allSteps(),
        sessions = allSessions(),
        sessionSteps = allSessionSteps(),
        notes = allNotes(),
        noteTags = allNoteTags(),
        noteExercises = allNoteExercises(),
    )

    /**
     * Restores a backup, replacing everything.
     *
     * One transaction, so a malformed or truncated file cannot leave half the
     * old data and half the new.
     *
     * The order is dictated by the foreign keys, not by preference. Sessions and
     * notes come out first because their rows hold `RESTRICT` and `CASCADE`
     * references *to* exercises — an exercise cannot be deleted while a set that
     * used it is still on file. Then routines, then exercises. Going back in,
     * everything is reversed: exercises exist before anything points at them.
     */
    @Transaction
    suspend fun replaceAll(rows: BackupTables) {
        deleteSessions()
        deleteNotes()
        deleteRoutines()
        deleteExercises()

        insertExercises(rows.exercises)
        insertExerciseMuscles(rows.muscles)
        insertSetupRevisions(rows.setupRevisions)
        insertRoutines(rows.routines)
        insertBlocks(rows.blocks)
        insertSteps(rows.steps)
        insertSessions(rows.sessions)
        insertSessionSteps(rows.sessionSteps)
        insertNotes(rows.notes)
        insertNoteTags(rows.noteTags)
        insertNoteExercises(rows.noteExercises)
    }

    /** Cascades to blocks and steps. */
    @Query("DELETE FROM routines")
    suspend fun deleteRoutines()

    /** Cascades to muscle rows. */
    @Query("DELETE FROM exercises")
    suspend fun deleteExercises()

    @Insert
    suspend fun insertExercises(rows: List<ExerciseEntity>)

    @Insert
    suspend fun insertExerciseMuscles(rows: List<ExerciseMuscleEntity>)

    @Insert
    suspend fun insertSetupRevisions(rows: List<ExerciseSetupRevisionEntity>)

    @Insert
    suspend fun insertRoutines(rows: List<RoutineEntity>)

    @Insert
    suspend fun insertBlocks(rows: List<RoutineBlockEntity>)

    @Insert
    suspend fun insertSteps(rows: List<RoutineStepEntity>)

    /** Cascades to session steps. */
    @Query("DELETE FROM workout_sessions")
    suspend fun deleteSessions()

    /** Cascades to tags and to the exercises a note names. */
    @Query("DELETE FROM notes")
    suspend fun deleteNotes()

    @Insert
    suspend fun insertSessions(rows: List<WorkoutSessionEntity>)

    @Insert
    suspend fun insertSessionSteps(rows: List<SessionStepEntity>)

    @Insert
    suspend fun insertNotes(rows: List<NoteEntity>)

    @Insert
    suspend fun insertNoteTags(rows: List<NoteTagEntity>)

    @Insert
    suspend fun insertNoteExercises(rows: List<NoteExerciseEntity>)
}

/**
 * Every table a restore writes, in one parameter.
 *
 * Eleven lists is past the point where a parameter list is readable, and past
 * the point where passing them in the wrong order would still be a compile
 * error.
 */
data class BackupTables(
    val exercises: List<ExerciseEntity>,
    val muscles: List<ExerciseMuscleEntity>,
    val setupRevisions: List<ExerciseSetupRevisionEntity>,
    val routines: List<RoutineEntity>,
    val blocks: List<RoutineBlockEntity>,
    val steps: List<RoutineStepEntity>,
    val sessions: List<WorkoutSessionEntity>,
    val sessionSteps: List<SessionStepEntity>,
    val notes: List<NoteEntity>,
    val noteTags: List<NoteTagEntity>,
    val noteExercises: List<NoteExerciseEntity>,
)
