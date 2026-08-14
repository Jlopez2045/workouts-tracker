package dev.xrob0t.base.core.model

/** Coarse grouping used for filtering, and later for weekly volume per region. */
enum class MuscleGroup {
    CHEST,
    BACK,
    SHOULDERS,
    ARMS,
    LEGS,
    CORE,
}

/**
 * The closed set of muscles an exercise can target.
 *
 * A fixed enum rather than a user-editable table on purpose: every exercise maps
 * onto the same vocabulary, so "weekly volume for lats" is a real aggregate. With
 * free text, "lats" and "latissimus" silently become two different muscles and
 * every statistic built on top is quietly wrong.
 *
 * Adding one later is an enum constant plus a migration — cheap. Merging two
 * misspelled duplicates after a year of training data is not.
 */
enum class Muscle(val group: MuscleGroup) {
    // Chest
    UPPER_CHEST(MuscleGroup.CHEST),
    MID_CHEST(MuscleGroup.CHEST),
    LOWER_CHEST(MuscleGroup.CHEST),

    // Back
    LATS(MuscleGroup.BACK),
    UPPER_TRAPS(MuscleGroup.BACK),
    MID_TRAPS(MuscleGroup.BACK),
    LOWER_TRAPS(MuscleGroup.BACK),
    RHOMBOIDS(MuscleGroup.BACK),
    ERECTOR_SPINAE(MuscleGroup.BACK),

    // Shoulders
    FRONT_DELT(MuscleGroup.SHOULDERS),
    SIDE_DELT(MuscleGroup.SHOULDERS),
    REAR_DELT(MuscleGroup.SHOULDERS),
    ROTATOR_CUFF(MuscleGroup.SHOULDERS),

    // Arms
    BICEPS(MuscleGroup.ARMS),
    TRICEPS(MuscleGroup.ARMS),
    BRACHIALIS(MuscleGroup.ARMS),
    FOREARMS(MuscleGroup.ARMS),

    // Legs
    QUADS(MuscleGroup.LEGS),
    HAMSTRINGS(MuscleGroup.LEGS),
    GLUTES(MuscleGroup.LEGS),
    CALVES(MuscleGroup.LEGS),
    ADDUCTORS(MuscleGroup.LEGS),
    ABDUCTORS(MuscleGroup.LEGS),

    // Core
    RECTUS_ABDOMINIS(MuscleGroup.CORE),
    OBLIQUES(MuscleGroup.CORE),
    TRANSVERSE_ABDOMINIS(MuscleGroup.CORE),
    ;

    companion object {
        /** Muscles bucketed by region, in declaration order — drives the picker UI. */
        val byGroup: Map<MuscleGroup, List<Muscle>> by lazy {
            entries.groupBy(Muscle::group)
        }
    }
}

/** Whether a muscle is the target of an exercise or merely assisting. */
enum class MuscleRole {
    PRIMARY,
    SECONDARY,
}
