package dev.xrob0t.base.core.designsystem.component

import androidx.annotation.StringRes
import dev.xrob0t.base.core.designsystem.R
import dev.xrob0t.base.core.model.Muscle
import dev.xrob0t.base.core.model.MuscleGroup

/**
 * Enum → string resource, for the one vocabulary every feature shares.
 *
 * Here rather than in a feature because the catalogue *names* muscles and the
 * dashboard *reports* on them; a second copy would be twenty-six strings to keep
 * in step, and the first translation would put them out of step for good.
 *
 * The mapping is an exhaustive `when` over a closed set, so adding a [Muscle]
 * fails to compile until its label exists. A derived label
 * (`name.lowercase().replace('_', ' ')`) would have been shorter and would have
 * silently shipped untranslatable English forever.
 */
@StringRes
fun Muscle.labelRes(): Int = when (this) {
    Muscle.UPPER_CHEST -> R.string.muscle_upper_chest
    Muscle.MID_CHEST -> R.string.muscle_mid_chest
    Muscle.LOWER_CHEST -> R.string.muscle_lower_chest
    Muscle.LATS -> R.string.muscle_lats
    Muscle.UPPER_TRAPS -> R.string.muscle_upper_traps
    Muscle.MID_TRAPS -> R.string.muscle_mid_traps
    Muscle.LOWER_TRAPS -> R.string.muscle_lower_traps
    Muscle.RHOMBOIDS -> R.string.muscle_rhomboids
    Muscle.ERECTOR_SPINAE -> R.string.muscle_erector_spinae
    Muscle.FRONT_DELT -> R.string.muscle_front_delt
    Muscle.SIDE_DELT -> R.string.muscle_side_delt
    Muscle.REAR_DELT -> R.string.muscle_rear_delt
    Muscle.ROTATOR_CUFF -> R.string.muscle_rotator_cuff
    Muscle.BICEPS -> R.string.muscle_biceps
    Muscle.TRICEPS -> R.string.muscle_triceps
    Muscle.BRACHIALIS -> R.string.muscle_brachialis
    Muscle.FOREARMS -> R.string.muscle_forearms
    Muscle.QUADS -> R.string.muscle_quads
    Muscle.HAMSTRINGS -> R.string.muscle_hamstrings
    Muscle.GLUTES -> R.string.muscle_glutes
    Muscle.CALVES -> R.string.muscle_calves
    Muscle.ADDUCTORS -> R.string.muscle_adductors
    Muscle.ABDUCTORS -> R.string.muscle_abductors
    Muscle.RECTUS_ABDOMINIS -> R.string.muscle_rectus_abdominis
    Muscle.OBLIQUES -> R.string.muscle_obliques
    Muscle.TRANSVERSE_ABDOMINIS -> R.string.muscle_transverse_abdominis
}

@StringRes
fun MuscleGroup.labelRes(): Int = when (this) {
    MuscleGroup.CHEST -> R.string.muscle_group_chest
    MuscleGroup.BACK -> R.string.muscle_group_back
    MuscleGroup.SHOULDERS -> R.string.muscle_group_shoulders
    MuscleGroup.ARMS -> R.string.muscle_group_arms
    MuscleGroup.LEGS -> R.string.muscle_group_legs
    MuscleGroup.CORE -> R.string.muscle_group_core
}
