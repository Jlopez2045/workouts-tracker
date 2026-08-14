package dev.xrob0t.base.core.data.seed

import dev.xrob0t.base.core.data.di.IoDispatcher
import dev.xrob0t.base.core.database.dao.BackupDao
import dev.xrob0t.base.core.database.dao.ExerciseDao
import dev.xrob0t.base.core.database.entity.ExerciseEntity
import dev.xrob0t.base.core.database.entity.ExerciseMuscleEntity
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.core.model.MuscleRole
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.time.Clock
import javax.inject.Inject

/**
 * Puts a usable exercise catalogue in place on first run.
 *
 * An empty catalogue makes the first five minutes of the app hostile: you cannot
 * write a routine until you have typed in every movement you train. Both the
 * apps this competes with ship hundreds of exercises, and starting from nothing
 * is the difference between "try it tonight" and "maybe later".
 *
 * Runs **only when the table is empty**, so it can never fight the user's own
 * edits, and never resurrects something they archived.
 */
class CatalogueSeeder @Inject constructor(
    private val exercises: ExerciseDao,
    private val backup: BackupDao,
    private val clock: Clock,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    suspend fun seedIfEmpty() = withContext(io) {
        if (backup.allExercises().isNotEmpty()) return@withContext

        val now = clock.millis()
        SEED.forEach { seed ->
            exercises.upsertWithMuscles(
                ExerciseEntity(
                    name = seed.name,
                    notes = "",
                    createdAtUtcMillis = now,
                    updatedAtUtcMillis = now,
                ),
                muscles = { id ->
                    seed.primary.map { ExerciseMuscleEntity(id, it, MuscleRole.PRIMARY) } +
                        seed.secondary.map { ExerciseMuscleEntity(id, it, MuscleRole.SECONDARY) }
                },
            )
        }
    }
}

private data class Seed(val name: String, val primary: List<Muscle>, val secondary: List<Muscle> = emptyList())

/**
 * Deliberately compact — the common barbell, dumbbell, machine and bodyweight
 * movements, not an encyclopaedia. A short list a user can read beats a long one
 * they have to search, and anything missing takes ten seconds to add.
 */
private val SEED = listOf(
    // Chest
    Seed("Barbell Bench Press", listOf(Muscle.MID_CHEST), listOf(Muscle.TRICEPS, Muscle.FRONT_DELT)),
    Seed("Incline Barbell Bench Press", listOf(Muscle.UPPER_CHEST), listOf(Muscle.TRICEPS, Muscle.FRONT_DELT)),
    Seed("Dumbbell Bench Press", listOf(Muscle.MID_CHEST), listOf(Muscle.TRICEPS, Muscle.FRONT_DELT)),
    Seed("Incline Dumbbell Press", listOf(Muscle.UPPER_CHEST), listOf(Muscle.TRICEPS, Muscle.FRONT_DELT)),
    Seed("Cable Fly", listOf(Muscle.MID_CHEST)),
    Seed("Pec Deck", listOf(Muscle.MID_CHEST)),
    Seed("Dips", listOf(Muscle.LOWER_CHEST), listOf(Muscle.TRICEPS)),
    Seed("Push-Up", listOf(Muscle.MID_CHEST), listOf(Muscle.TRICEPS)),

    // Back
    Seed("Deadlift", listOf(Muscle.ERECTOR_SPINAE, Muscle.GLUTES), listOf(Muscle.LATS, Muscle.HAMSTRINGS)),
    Seed("Pull-Up", listOf(Muscle.LATS), listOf(Muscle.BICEPS)),
    Seed("Chin-Up", listOf(Muscle.LATS), listOf(Muscle.BICEPS)),
    Seed("Lat Pulldown", listOf(Muscle.LATS), listOf(Muscle.BICEPS)),
    Seed("Barbell Row", listOf(Muscle.MID_TRAPS, Muscle.LATS), listOf(Muscle.BICEPS)),
    Seed("Seated Cable Row", listOf(Muscle.MID_TRAPS, Muscle.LATS), listOf(Muscle.BICEPS)),
    Seed("Dumbbell Row", listOf(Muscle.LATS, Muscle.MID_TRAPS), listOf(Muscle.BICEPS)),
    Seed("T-Bar Row", listOf(Muscle.MID_TRAPS, Muscle.LATS), listOf(Muscle.BICEPS)),
    Seed("Face Pull", listOf(Muscle.REAR_DELT), listOf(Muscle.MID_TRAPS)),
    Seed("Barbell Shrug", listOf(Muscle.UPPER_TRAPS)),
    Seed("Back Extension", listOf(Muscle.ERECTOR_SPINAE), listOf(Muscle.GLUTES)),

    // Shoulders
    Seed("Overhead Press", listOf(Muscle.FRONT_DELT), listOf(Muscle.TRICEPS, Muscle.SIDE_DELT)),
    Seed("Seated Dumbbell Press", listOf(Muscle.FRONT_DELT), listOf(Muscle.TRICEPS, Muscle.SIDE_DELT)),
    Seed("Lateral Raise", listOf(Muscle.SIDE_DELT)),
    Seed("Cable Lateral Raise", listOf(Muscle.SIDE_DELT)),
    Seed("Reverse Pec Deck", listOf(Muscle.REAR_DELT)),
    Seed("Cable External Rotation", listOf(Muscle.ROTATOR_CUFF)),

    // Legs
    Seed("Back Squat", listOf(Muscle.QUADS, Muscle.GLUTES), listOf(Muscle.ERECTOR_SPINAE, Muscle.ADDUCTORS)),
    Seed("Front Squat", listOf(Muscle.QUADS), listOf(Muscle.GLUTES, Muscle.ERECTOR_SPINAE)),
    Seed("Leg Press", listOf(Muscle.QUADS, Muscle.GLUTES)),
    Seed("Hack Squat", listOf(Muscle.QUADS), listOf(Muscle.GLUTES)),
    Seed("Bulgarian Split Squat", listOf(Muscle.QUADS, Muscle.GLUTES)),
    Seed("Walking Lunge", listOf(Muscle.QUADS, Muscle.GLUTES)),
    Seed("Romanian Deadlift", listOf(Muscle.HAMSTRINGS, Muscle.GLUTES), listOf(Muscle.ERECTOR_SPINAE)),
    Seed("Leg Curl", listOf(Muscle.HAMSTRINGS)),
    Seed("Leg Extension", listOf(Muscle.QUADS)),
    Seed("Hip Thrust", listOf(Muscle.GLUTES), listOf(Muscle.HAMSTRINGS)),
    Seed("Standing Calf Raise", listOf(Muscle.CALVES)),
    Seed("Seated Calf Raise", listOf(Muscle.CALVES)),
    Seed("Hip Abduction", listOf(Muscle.ABDUCTORS)),

    // Arms
    Seed("Barbell Curl", listOf(Muscle.BICEPS), listOf(Muscle.FOREARMS)),
    Seed("Dumbbell Curl", listOf(Muscle.BICEPS), listOf(Muscle.FOREARMS)),
    Seed("Hammer Curl", listOf(Muscle.BRACHIALIS, Muscle.BICEPS), listOf(Muscle.FOREARMS)),
    Seed("Preacher Curl", listOf(Muscle.BICEPS)),
    Seed("Cable Triceps Pushdown", listOf(Muscle.TRICEPS)),
    Seed("Overhead Triceps Extension", listOf(Muscle.TRICEPS)),
    Seed("Close-Grip Bench Press", listOf(Muscle.TRICEPS), listOf(Muscle.MID_CHEST)),
    Seed("Wrist Curl", listOf(Muscle.FOREARMS)),

    // Core
    Seed("Plank", listOf(Muscle.RECTUS_ABDOMINIS)),
    Seed("Hanging Leg Raise", listOf(Muscle.RECTUS_ABDOMINIS), listOf(Muscle.OBLIQUES)),
    Seed("Cable Crunch", listOf(Muscle.RECTUS_ABDOMINIS)),
    Seed("Russian Twist", listOf(Muscle.OBLIQUES), listOf(Muscle.RECTUS_ABDOMINIS)),
)
