package dev.xrob0t.base.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import dev.xrob0t.base.core.database.dao.BackupDao
import dev.xrob0t.base.core.database.dao.ExerciseDao
import dev.xrob0t.base.core.database.dao.NoteDao
import dev.xrob0t.base.core.database.dao.RoutineDao
import dev.xrob0t.base.core.database.dao.SessionDao
import dev.xrob0t.base.core.database.entity.EffortKind
import dev.xrob0t.base.core.database.entity.ExerciseEntity
import dev.xrob0t.base.core.database.entity.ExerciseMuscleEntity
import dev.xrob0t.base.core.database.entity.ExerciseSetupRevisionEntity
import dev.xrob0t.base.core.database.entity.LoadKind
import dev.xrob0t.base.core.database.entity.NoteEntity
import dev.xrob0t.base.core.database.entity.NoteExerciseEntity
import dev.xrob0t.base.core.database.entity.NoteTagEntity
import dev.xrob0t.base.core.database.entity.RoutineBlockEntity
import dev.xrob0t.base.core.database.entity.RoutineEntity
import dev.xrob0t.base.core.database.entity.RoutineStepEntity
import dev.xrob0t.base.core.database.entity.SessionStepEntity
import dev.xrob0t.base.core.database.entity.StepKind
import dev.xrob0t.base.core.database.entity.WorkoutSessionEntity
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.core.model.MuscleRole
import dev.xrob0t.base.core.model.WorkSetType

/**
 * Enums are stored by `name`, not by ordinal.
 *
 * Ordinals are positional: inserting a muscle in the middle of the enum would
 * silently relabel every existing row. Names cost a few bytes and are stable.
 */
object ExerciseConverters {
    @TypeConverter fun muscleToString(value: Muscle): String = value.name

    @TypeConverter fun stringToMuscle(value: String): Muscle = Muscle.valueOf(value)

    @TypeConverter fun roleToString(value: MuscleRole): String = value.name

    @TypeConverter fun stringToRole(value: String): MuscleRole = MuscleRole.valueOf(value)
}

/** Discriminators for the sealed step, rep and load types. */
object RoutineConverters {
    @TypeConverter fun workSetTypeToString(value: WorkSetType?): String? = value?.name

    @TypeConverter fun stringToWorkSetType(value: String?): WorkSetType? = value?.let(WorkSetType::valueOf)

    @TypeConverter fun stepKindToString(value: StepKind): String = value.name

    @TypeConverter fun stringToStepKind(value: String): StepKind = StepKind.valueOf(value)

    @TypeConverter fun effortKindToString(value: EffortKind?): String? = value?.name

    @TypeConverter fun stringToEffortKind(value: String?): EffortKind? = value?.let(EffortKind::valueOf)

    @TypeConverter fun loadKindToString(value: LoadKind?): String? = value?.name

    @TypeConverter fun stringToLoadKind(value: String?): LoadKind? = value?.let(LoadKind::valueOf)
}

@Database(
    entities = [
        ExerciseEntity::class,
        ExerciseMuscleEntity::class,
        ExerciseSetupRevisionEntity::class,
        RoutineEntity::class,
        RoutineBlockEntity::class,
        RoutineStepEntity::class,
        WorkoutSessionEntity::class,
        SessionStepEntity::class,
        NoteEntity::class,
        NoteTagEntity::class,
        NoteExerciseEntity::class,
    ],
    version = 12,
    exportSchema = true,
)
@TypeConverters(ExerciseConverters::class, RoutineConverters::class)
abstract class WorkoutDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao

    abstract fun routineDao(): RoutineDao

    abstract fun backupDao(): BackupDao

    abstract fun sessionDao(): SessionDao

    abstract fun noteDao(): NoteDao

    companion object {
        const val NAME = "workout.db"
    }
}
