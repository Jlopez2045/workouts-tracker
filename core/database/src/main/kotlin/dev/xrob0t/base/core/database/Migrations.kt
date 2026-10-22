package dev.xrob0t.base.core.database

import androidx.room.migration.Migration
import androidx.sqlite.execSQL

/**
 * 1 → 2: adds routines.
 *
 * Purely additive — three new tables, nothing touched on `exercises`. Written by
 * hand rather than destructively recreated, because by now the database holds
 * exercises that exist nowhere else. `MigrationTest` runs this against the
 * committed `schemas/1.json` and fails if the result does not match `2.json`.
 */
val MIGRATION_1_2 = Migration(1, 2) { connection ->
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `routines` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `name` TEXT NOT NULL,
            `notes` TEXT NOT NULL,
            `is_archived` INTEGER NOT NULL,
            `created_at_utc_millis` INTEGER NOT NULL,
            `updated_at_utc_millis` INTEGER NOT NULL
        )
        """.trimIndent(),
    )
    connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_routines_name` ON `routines` (`name`)")

    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `routine_entries` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `routine_id` INTEGER NOT NULL,
            `exercise_id` INTEGER NOT NULL,
            `position` INTEGER NOT NULL,
            `superset_group` INTEGER,
            `rest_seconds` INTEGER NOT NULL,
            `notes` TEXT NOT NULL,
            FOREIGN KEY(`routine_id`) REFERENCES `routines`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`exercise_id`) REFERENCES `exercises`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_routine_entries_routine_id` ON `routine_entries` (`routine_id`)",
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_routine_entries_exercise_id` ON `routine_entries` (`exercise_id`)",
    )

    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `planned_sets` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `entry_id` INTEGER NOT NULL,
            `position` INTEGER NOT NULL,
            `type` TEXT NOT NULL,
            `rep_kind` TEXT NOT NULL,
            `rep_min` INTEGER,
            `rep_max` INTEGER,
            `rep_seconds` INTEGER,
            `load_kind` TEXT NOT NULL,
            `load_grams` INTEGER,
            `load_percent` INTEGER,
            `load_rpe` REAL,
            `rest_override_seconds` INTEGER,
            FOREIGN KEY(`entry_id`) REFERENCES `routine_entries`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL("CREATE INDEX IF NOT EXISTS `index_planned_sets_entry_id` ON `planned_sets` (`entry_id`)")
}

/**
 * 2 → 3: rest becomes a first-class step.
 *
 * This one is not additive — it changes what the data *means*. Before, rest was
 * implicit: `routine_entries.rest_seconds` applied in every gap between sets.
 * Now rest is an explicit `routine_steps` row, so the migration has to
 * **materialise those implicit gaps**, or every existing routine would silently
 * lose its rest.
 *
 * The interleave: old set at position p becomes a work step at `p * 2`, and
 * every set after the first gets a rest step at `p * 2 - 1`. Positions are
 * renumbered on the next save anyway; what matters here is the order.
 */
val MIGRATION_2_3 = Migration(2, 3) { connection ->
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `routine_steps` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `entry_id` INTEGER NOT NULL,
            `position` INTEGER NOT NULL,
            `kind` TEXT NOT NULL,
            `work_type` TEXT,
            `rep_kind` TEXT,
            `rep_min` INTEGER,
            `rep_max` INTEGER,
            `rep_seconds` INTEGER,
            `load_kind` TEXT,
            `load_grams` INTEGER,
            `load_percent` INTEGER,
            `load_rpe` REAL,
            `rest_seconds` INTEGER,
            FOREIGN KEY(`entry_id`) REFERENCES `routine_entries`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL("CREATE INDEX IF NOT EXISTS `index_routine_steps_entry_id` ON `routine_steps` (`entry_id`)")

    // Every old set becomes a work step at an even position.
    connection.execSQL(
        """
        INSERT INTO `routine_steps`
            (entry_id, position, kind, work_type, rep_kind, rep_min, rep_max, rep_seconds,
             load_kind, load_grams, load_percent, load_rpe, rest_seconds)
        SELECT entry_id, position * 2, 'WORK', type, rep_kind, rep_min, rep_max, rep_seconds,
               load_kind, load_grams, load_percent, load_rpe, NULL
        FROM `planned_sets`
        """.trimIndent(),
    )

    // Each gap between consecutive sets becomes a real rest step, taking its
    // duration from the entry's old implicit rest (or the per-set override).
    connection.execSQL(
        """
        INSERT INTO `routine_steps` (entry_id, position, kind, rest_seconds)
        SELECT s.entry_id,
               s.position * 2 - 1,
               'REST',
               COALESCE(s.rest_override_seconds, e.rest_seconds)
        FROM `planned_sets` s
        JOIN `routine_entries` e ON e.id = s.entry_id
        WHERE s.position > 0
          AND COALESCE(s.rest_override_seconds, e.rest_seconds) > 0
        """.trimIndent(),
    )

    connection.execSQL("DROP TABLE `planned_sets`")

    // `rest_seconds` on the entry survives, renamed, as a template for newly
    // inserted rest steps — it is no longer consulted when performing.
    connection.execSQL(
        "ALTER TABLE `routine_entries` RENAME COLUMN `rest_seconds` TO `default_rest_seconds`",
    )
}

/**
 * 3 → 4: an entry (one exercise) becomes a block (a repeatable run of steps),
 * and the exercise moves onto the step.
 *
 * This is what makes supersets, circuits, mechanical drop sets and intervals
 * expressible without a type each — see `RoutineBlock` for the table of shapes.
 *
 * **Known loss:** old supersets were separate entries stapled together by
 * `superset_group`, each with its own independent step list. Merging them into
 * one block would mean guessing how to interleave lists of differing lengths, so
 * each entry becomes its own single-exercise block and the grouping is dropped.
 * Routines still list the same exercises in the same order; supersets need
 * re-marking. Deliberate, and cheap only because no released version exists.
 */
val MIGRATION_3_4 = Migration(3, 4) { connection ->
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `routine_blocks` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `routine_id` INTEGER NOT NULL,
            `position` INTEGER NOT NULL,
            `rounds` INTEGER NOT NULL,
            `rest_between_rounds_seconds` INTEGER NOT NULL,
            `label` TEXT NOT NULL,
            `default_rest_seconds` INTEGER NOT NULL,
            FOREIGN KEY(`routine_id`) REFERENCES `routines`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_routine_blocks_routine_id` ON `routine_blocks` (`routine_id`)",
    )

    // Block ids are the old entry ids, so the steps below can be rehomed by id.
    connection.execSQL(
        """
        INSERT INTO `routine_blocks`
            (id, routine_id, position, rounds, rest_between_rounds_seconds, label, default_rest_seconds)
        SELECT id, routine_id, position, 1, default_rest_seconds, '', default_rest_seconds
        FROM `routine_entries`
        """.trimIndent(),
    )

    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `routine_steps_new` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `block_id` INTEGER NOT NULL,
            `position` INTEGER NOT NULL,
            `kind` TEXT NOT NULL,
            `exercise_id` INTEGER,
            `work_type` TEXT,
            `effort_kind` TEXT,
            `effort_reps_min` INTEGER,
            `effort_reps_max` INTEGER,
            `effort_seconds` INTEGER,
            `effort_metres` INTEGER,
            `effort_kcal` INTEGER,
            `load_kind` TEXT,
            `load_grams` INTEGER,
            `load_percent` INTEGER,
            `load_rpe` REAL,
            `rest_seconds` INTEGER,
            FOREIGN KEY(`block_id`) REFERENCES `routine_blocks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`exercise_id`) REFERENCES `exercises`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
    )

    // Each step inherits the exercise its old entry carried — the one piece of
    // information that has to be copied down rather than moved.
    connection.execSQL(
        """
        INSERT INTO `routine_steps_new`
            (id, block_id, position, kind, exercise_id, work_type, effort_kind,
             effort_reps_min, effort_reps_max, effort_seconds, effort_metres, effort_kcal,
             load_kind, load_grams, load_percent, load_rpe, rest_seconds)
        SELECT s.id, s.entry_id, s.position, s.kind,
               CASE WHEN s.kind = 'WORK' THEN e.exercise_id ELSE NULL END,
               s.work_type, s.rep_kind,
               s.rep_min, s.rep_max, s.rep_seconds, NULL, NULL,
               s.load_kind, s.load_grams, s.load_percent, s.load_rpe, s.rest_seconds
        FROM `routine_steps` s
        JOIN `routine_entries` e ON e.id = s.entry_id
        """.trimIndent(),
    )

    connection.execSQL("DROP TABLE `routine_steps`")
    connection.execSQL("ALTER TABLE `routine_steps_new` RENAME TO `routine_steps`")
    connection.execSQL("CREATE INDEX IF NOT EXISTS `index_routine_steps_block_id` ON `routine_steps` (`block_id`)")
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_routine_steps_exercise_id` ON `routine_steps` (`exercise_id`)",
    )
    connection.execSQL("DROP TABLE `routine_entries`")
}

/**
 * 4 → 5: blocks carry coaching notes again.
 *
 * `routine_entries.notes` existed from schema 1 and was dropped by 3 → 4, which
 * had no column to put it in. Purely additive, and empty for every existing row —
 * the old values are gone, not recoverable.
 */
val MIGRATION_4_5 = Migration(4, 5) { connection ->
    connection.execSQL("ALTER TABLE `routine_blocks` ADD COLUMN `notes` TEXT NOT NULL DEFAULT ''")
}

/**
 * 5 → 6: RPE becomes RIR, and the `FAILURE` set type goes away.
 *
 * The two changes are one decision. RIR and RPE carry identical information
 * (`RIR = 10 - RPE`), so only one may be stored — and RIR is the better
 * primitive because its zero point is meaningful: `RIR 0` *is* "to failure",
 * which makes a `FAILURE` set type a second way to say the same thing, free to
 * contradict the load beside it.
 *
 * The values are converted, not just the column renamed — an untouched `8.0`
 * would silently flip from "two in reserve" to "two short of failure minus
 * three", which is the kind of quiet corruption a rename invites.
 */
val MIGRATION_5_6 = Migration(5, 6) { connection ->
    connection.execSQL("ALTER TABLE `routine_steps` RENAME COLUMN `load_rpe` TO `load_rir`")

    // Invert before relabelling, so the WHERE still selects the rows to convert.
    connection.execSQL("UPDATE `routine_steps` SET `load_rir` = 10.0 - `load_rir` WHERE `load_kind` = 'RPE'")
    connection.execSQL("UPDATE `routine_steps` SET `load_kind` = 'RIR' WHERE `load_kind` = 'RPE'")

    // FAILURE never shipped, but an unmapped name would crash `valueOf` on read,
    // so it is folded into WORKING rather than left to fail at runtime.
    connection.execSQL("UPDATE `routine_steps` SET `work_type` = 'WORKING' WHERE `work_type` = 'FAILURE'")
}

/**
 * 6 → 7: workout sessions.
 *
 * Purely additive — two new tables, nothing existing touched. This is the half
 * of the app that records what happened, kept structurally separate from the
 * routines that prescribe it.
 *
 * `routine_id` is `SET NULL`: a session must survive the deletion of the plan it
 * came from, which is why the routine's name is copied onto the session row.
 */
val MIGRATION_6_7 = Migration(6, 7) { connection ->
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `workout_sessions` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `routine_id` INTEGER,
            `routine_name` TEXT NOT NULL,
            `started_at_utc_millis` INTEGER NOT NULL,
            `finished_at_utc_millis` INTEGER,
            `notes` TEXT NOT NULL,
            FOREIGN KEY(`routine_id`) REFERENCES `routines`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
        )
        """.trimIndent(),
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_workout_sessions_routine_id` ON `workout_sessions` (`routine_id`)",
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_workout_sessions_started_at_utc_millis` " +
            "ON `workout_sessions` (`started_at_utc_millis`)",
    )

    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `session_steps` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `session_id` INTEGER NOT NULL,
            `position` INTEGER NOT NULL,
            `block_index` INTEGER NOT NULL,
            `round` INTEGER NOT NULL,
            `kind` TEXT NOT NULL,
            `exercise_id` INTEGER,
            `prescribed_exercise_id` INTEGER,
            `work_type` TEXT,
            `effort_kind` TEXT,
            `effort_reps_min` INTEGER,
            `effort_reps_max` INTEGER,
            `effort_seconds` INTEGER,
            `effort_metres` INTEGER,
            `effort_kcal` INTEGER,
            `load_kind` TEXT,
            `load_grams` INTEGER,
            `load_percent` INTEGER,
            `load_rir` REAL,
            `rest_seconds` INTEGER,
            `result_reps` INTEGER,
            `result_seconds` INTEGER,
            `result_grams` INTEGER,
            `result_rir` REAL,
            `completed_at_utc_millis` INTEGER,
            `rest_actual_seconds` INTEGER,
            `is_skipped` INTEGER NOT NULL DEFAULT 0,
            FOREIGN KEY(`session_id`) REFERENCES `workout_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`exercise_id`) REFERENCES `exercises`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
    )
    connection.execSQL("CREATE INDEX IF NOT EXISTS `index_session_steps_session_id` ON `session_steps` (`session_id`)")
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_session_steps_exercise_id` ON `session_steps` (`exercise_id`)",
    )
}

/**
 * 7 → 8: a per-exercise weight increment.
 *
 * Additive and nullable. Null means "use the default", so existing rows keep
 * behaving exactly as they did and the default can be changed later without a
 * data migration — which a `NOT NULL DEFAULT 2500` column would have prevented.
 */
val MIGRATION_7_8 = Migration(7, 8) { connection ->
    connection.execSQL("ALTER TABLE `exercises` ADD COLUMN `weight_step_grams` INTEGER")
}

/**
 * 8 → 9: notes.
 *
 * A note is a page of the user's own writing — a cue that finally worked, a
 * programme to try, a study worth remembering — so it is its own table rather
 * than more columns on an exercise. Tags and related exercises are junction
 * rows for the reason junctions exist: a note has many of each, and asking "what
 * did I write about the pendulum squat" has to be a query rather than a scan of
 * every note's text.
 *
 * `body` holds Markdown. Storing the marks rather than a parse tree keeps the
 * note readable in a backup, greppable, and portable to anywhere else the user
 * might paste it.
 *
 * The link to an exercise is `CASCADE`: it is a reference, not a record, and a
 * dangling one would render as a blank chip. The note itself survives.
 */
val MIGRATION_8_9 = Migration(8, 9) { connection ->
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `notes` (
            `id` INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
            `title` TEXT NOT NULL,
            `body` TEXT NOT NULL,
            `is_pinned` INTEGER NOT NULL DEFAULT 0,
            `created_at_utc_millis` INTEGER NOT NULL,
            `updated_at_utc_millis` INTEGER NOT NULL
        )
        """.trimIndent(),
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_notes_updated_at_utc_millis` ON `notes` (`updated_at_utc_millis`)",
    )

    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `note_tags` (
            `note_id` INTEGER NOT NULL,
            `tag` TEXT NOT NULL,
            PRIMARY KEY(`note_id`, `tag`),
            FOREIGN KEY(`note_id`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL("CREATE INDEX IF NOT EXISTS `index_note_tags_tag` ON `note_tags` (`tag`)")

    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `note_exercises` (
            `note_id` INTEGER NOT NULL,
            `exercise_id` INTEGER NOT NULL,
            `position` INTEGER NOT NULL DEFAULT 0,
            PRIMARY KEY(`note_id`, `exercise_id`),
            FOREIGN KEY(`note_id`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`exercise_id`) REFERENCES `exercises`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_note_exercises_exercise_id` ON `note_exercises` (`exercise_id`)",
    )
}

/**
 * Writes every set out in full, and retires `rounds`.
 *
 * A block used to be a step list plus a multiplier, which made all repetitions
 * identical by construction: the third set of a superset could not ask for a
 * harder RIR than the first, and a rest could not happen once at the end without
 * also happening after every round. Both were real limits people hit.
 *
 * So the multiplier is expanded here, once, into the steps it always stood for.
 * The direction matters — expanding is lossless, and every routine performs
 * exactly as it did before, because this is precisely what `toSessionSteps` did
 * at the moment a workout started. The rest between rounds becomes what it
 * already was in a session: an ordinary rest step in the gaps.
 *
 * Sessions are untouched. They were snapshotted flat already, so history needs
 * nothing done to it.
 */
val MIGRATION_9_10 = Migration(9, 10) { connection ->
    // Positions leave room for the between-rounds rest, so a round occupies its
    // steps plus that gap — exactly the layout a session was expanded into.
    connection.execSQL(
        """
        CREATE TEMP TABLE `block_shape` AS
        SELECT
            b.id AS block_id,
            b.rounds AS rounds,
            b.rest_between_rounds_seconds AS gap,
            (SELECT COUNT(*) FROM `routine_steps` s WHERE s.block_id = b.id) AS per_round,
            (SELECT COUNT(*) FROM `routine_steps` s WHERE s.block_id = b.id)
                + (CASE WHEN b.rest_between_rounds_seconds > 0 THEN 1 ELSE 0 END) AS stride
        FROM `routine_blocks` b
        """.trimIndent(),
    )

    // Rounds counted from 2: the first round is the rows already stored, and
    // their positions are already right.
    connection.execSQL(
        """
        CREATE TEMP TABLE `round_seq` AS
        WITH RECURSIVE seq(n) AS (
            SELECT 1
            UNION ALL
            SELECT n + 1 FROM seq WHERE n < (SELECT IFNULL(MAX(rounds), 1) FROM `block_shape`)
        )
        SELECT n FROM seq
        """.trimIndent(),
    )

    // Materialised first: inserting into `routine_steps` while selecting from it
    // risks reading rows this same statement is writing.
    connection.execSQL(
        """
        CREATE TEMP TABLE `expanded_steps` AS
        SELECT
            s.block_id AS block_id,
            (r.n - 1) * sh.stride + s.position AS position,
            s.kind AS kind, s.exercise_id AS exercise_id, s.work_type AS work_type,
            s.effort_kind AS effort_kind, s.effort_reps_min AS effort_reps_min,
            s.effort_reps_max AS effort_reps_max, s.effort_seconds AS effort_seconds,
            s.effort_metres AS effort_metres, s.effort_kcal AS effort_kcal,
            s.load_kind AS load_kind, s.load_grams AS load_grams,
            s.load_percent AS load_percent, s.load_rir AS load_rir,
            s.rest_seconds AS rest_seconds
        FROM `routine_steps` s
        JOIN `block_shape` sh ON sh.block_id = s.block_id
        JOIN `round_seq` r ON r.n <= sh.rounds AND r.n > 1
        """.trimIndent(),
    )

    connection.execSQL(
        """
        INSERT INTO `routine_steps` (
            `block_id`, `position`, `kind`, `exercise_id`, `work_type`,
            `effort_kind`, `effort_reps_min`, `effort_reps_max`, `effort_seconds`,
            `effort_metres`, `effort_kcal`, `load_kind`, `load_grams`,
            `load_percent`, `load_rir`, `rest_seconds`
        )
        SELECT
            `block_id`, `position`, `kind`, `exercise_id`, `work_type`,
            `effort_kind`, `effort_reps_min`, `effort_reps_max`, `effort_seconds`,
            `effort_metres`, `effort_kcal`, `load_kind`, `load_grams`,
            `load_percent`, `load_rir`, `rest_seconds`
        FROM `expanded_steps`
        """.trimIndent(),
    )

    // One rest in each gap, so `rounds - 1` of them, and none after the last.
    connection.execSQL(
        """
        INSERT INTO `routine_steps` (`block_id`, `position`, `kind`, `rest_seconds`)
        SELECT sh.block_id, (r.n - 1) * sh.stride + sh.per_round, 'REST', sh.gap
        FROM `block_shape` sh
        JOIN `round_seq` r ON r.n <= sh.rounds - 1
        WHERE sh.gap > 0
        """.trimIndent(),
    )

    connection.execSQL("DROP TABLE `expanded_steps`")
    connection.execSQL("DROP TABLE `round_seq`")
    connection.execSQL("DROP TABLE `block_shape`")

    // SQLite cannot drop a column in every version Room supports, so the table
    // is rebuilt without them.
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `routine_blocks_new` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `routine_id` INTEGER NOT NULL,
            `position` INTEGER NOT NULL,
            `label` TEXT NOT NULL,
            `notes` TEXT NOT NULL DEFAULT '',
            `default_rest_seconds` INTEGER NOT NULL,
            FOREIGN KEY(`routine_id`) REFERENCES `routines`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        INSERT INTO `routine_blocks_new` (`id`, `routine_id`, `position`, `label`, `notes`, `default_rest_seconds`)
        SELECT `id`, `routine_id`, `position`, `label`, `notes`, `default_rest_seconds` FROM `routine_blocks`
        """.trimIndent(),
    )
    connection.execSQL("DROP TABLE `routine_blocks`")
    connection.execSQL("ALTER TABLE `routine_blocks_new` RENAME TO `routine_blocks`")
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_routine_blocks_routine_id` ON `routine_blocks` (`routine_id`)",
    )
}

/**
 * 10 → 11: machine setup and its revision log. Additive. The log starts empty: back-filling a revision
 * for a setup nobody typed would record a change that never happened.
 */
val MIGRATION_10_11 = Migration(10, 11) { connection ->
    connection.execSQL("ALTER TABLE `exercises` ADD COLUMN `setup` TEXT NOT NULL DEFAULT ''")

    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `exercise_setup_revisions` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `exercise_id` INTEGER NOT NULL,
            `setup` TEXT NOT NULL,
            `reason` TEXT NOT NULL DEFAULT '',
            `recorded_at_utc_millis` INTEGER NOT NULL,
            FOREIGN KEY(`exercise_id`) REFERENCES `exercises`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
    )
    connection.execSQL(
        """
        CREATE INDEX IF NOT EXISTS `index_exercise_setup_revisions_exercise_id_recorded_at_utc_millis`
        ON `exercise_setup_revisions` (`exercise_id`, `recorded_at_utc_millis`)
        """.trimIndent(),
    )
}

/**
 * 11 → 12: tempo. Additive; a separate migration because 10 → 11 has already run on a device, and an
 * edited migration leaves that device with a schema no build can open.
 */
val MIGRATION_11_12 = Migration(11, 12) { connection ->
    connection.execSQL("ALTER TABLE `exercises` ADD COLUMN `tempo` TEXT NOT NULL DEFAULT ''")
    connection.execSQL("ALTER TABLE `exercise_setup_revisions` ADD COLUMN `tempo` TEXT NOT NULL DEFAULT ''")
}

/**
 * 12 → 13: calibration sets. Additive and nullable — no set logged before this
 * was a calibration, so null is the true value for every existing row, not a
 * placeholder.
 */
val MIGRATION_12_13 = Migration(12, 13) { connection ->
    connection.execSQL("ALTER TABLE `session_steps` ADD COLUMN `calibration_stop_reps` INTEGER")
    connection.execSQL("ALTER TABLE `session_steps` ADD COLUMN `calibration_predicted_rir` REAL")
}
