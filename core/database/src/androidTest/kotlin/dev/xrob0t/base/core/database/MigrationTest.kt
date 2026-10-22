package dev.xrob0t.base.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Migrations against the committed schemas. `runMigrationsAndValidate` is the real assertion: it catches a
 * hand-written `ALTER TABLE` that disagrees with the entity, which no unit test can.
 *
 * Uses [SupportSQLiteDatabase], not a driver, because that is how `DatabaseModule` opens the database and
 * what the `Migration` factory these are written with implements.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), WorkoutDatabase::class.java)

    /** Written with version 10's columns, so this tests the migration rather than today's entity. */
    @Test
    fun migrate10To11_keepsExercisesAndAddsAnEmptySetup() {
        helper.createDatabase(TEST_DB, 10).use { db -> db.insertExercise(name = "Cybex Chest Press") }

        val migrated = helper.runMigrationsAndValidate(TEST_DB, 11, true, MIGRATION_10_11)

        migrated.use { db ->
            assertEquals("Cybex Chest Press", db.oneString("SELECT name FROM exercises WHERE id = 1"))
            assertEquals("elbows tucked", db.oneString("SELECT notes FROM exercises WHERE id = 1"))
            // The whole point of the column default: an existing row migrates to
            // "no settings recorded", not to NULL and not to a failure.
            assertEquals("", db.oneString("SELECT setup FROM exercises WHERE id = 1"))
        }
    }

    /** Empty is correct: a back-filled revision would record a change that never happened. */
    @Test
    fun migrate10To11_startsTheSetupLogEmpty() {
        helper.createDatabase(TEST_DB, 10).use { db -> db.insertExercise(name = "Leg Press") }

        val migrated = helper.runMigrationsAndValidate(TEST_DB, 11, true, MIGRATION_10_11)

        migrated.use { db ->
            assertEquals(0L, db.oneLong("SELECT COUNT(*) FROM exercise_setup_revisions"))
        }
    }

    /** The new table takes rows, which validating the schema alone does not prove. */
    @Test
    fun migrate10To11_acceptsSetupRevisions() {
        helper.createDatabase(TEST_DB, 10).use { db -> db.insertExercise(name = "Pendulum Squat") }

        val migrated = helper.runMigrationsAndValidate(TEST_DB, 11, true, MIGRATION_10_11)

        migrated.use { db ->
            db.execSQL(
                """
                INSERT INTO exercise_setup_revisions (exercise_id, setup, reason, recorded_at_utc_millis)
                VALUES (1, 'S:3 H:2', 'first measured', 300)
                """.trimIndent(),
            )
            // Omitting `reason` exercises the column default the entity declares.
            db.execSQL(
                """
                INSERT INTO exercise_setup_revisions (exercise_id, setup, recorded_at_utc_millis)
                VALUES (1, 'S:4 H:2', 400)
                """.trimIndent(),
            )

            assertEquals(
                "S:3 H:2",
                db.oneString("SELECT setup FROM exercise_setup_revisions ORDER BY recorded_at_utc_millis LIMIT 1"),
            )
            assertEquals(
                "",
                db.oneString("SELECT reason FROM exercise_setup_revisions WHERE recorded_at_utc_millis = 400"),
            )
        }
    }

    /** Existing exercises and revisions get no tempo, which is accurate: none was recorded before. */
    @Test
    fun migrate11To12_addsAnEmptyTempoToExercisesAndTheirHistory() {
        helper.createDatabase(TEST_DB, 11).use { db ->
            db.insertExercise(name = "Romanian Deadlift")
            db.execSQL("UPDATE exercises SET setup = 'S:4' WHERE id = 1")
            db.execSQL(
                """
                INSERT INTO exercise_setup_revisions (exercise_id, setup, reason, recorded_at_utc_millis)
                VALUES (1, 'S:4', 'first measured', 300)
                """.trimIndent(),
            )
        }

        val migrated = helper.runMigrationsAndValidate(TEST_DB, 12, true, MIGRATION_11_12)

        migrated.use { db ->
            assertEquals("S:4", db.oneString("SELECT setup FROM exercises WHERE id = 1"))
            assertEquals("", db.oneString("SELECT tempo FROM exercises WHERE id = 1"))
            assertEquals("first measured", db.oneString("SELECT reason FROM exercise_setup_revisions"))
            assertEquals("", db.oneString("SELECT tempo FROM exercise_setup_revisions"))
        }
    }

    /** The whole chain from before setups existed, as a device that skipped a release would run it. */
    @Test
    fun migrate10To12_inOneGo() {
        helper.createDatabase(TEST_DB, 10).use { db -> db.insertExercise(name = "Leg Curl") }

        val migrated = helper.runMigrationsAndValidate(TEST_DB, 12, true, MIGRATION_10_11, MIGRATION_11_12)

        migrated.use { db ->
            assertEquals("Leg Curl", db.oneString("SELECT name FROM exercises WHERE id = 1"))
            assertEquals("", db.oneString("SELECT setup || tempo FROM exercises WHERE id = 1"))
        }
    }

    /** No set logged before calibration existed was one, so null is the true value on every row. */
    @Test
    fun migrate12To13_leavesEveryExistingSetUncalibrated() {
        helper.createDatabase(TEST_DB, 12).use { db ->
            db.execSQL(
                """
                INSERT INTO workout_sessions
                    (id, routine_id, routine_name, started_at_utc_millis, finished_at_utc_millis, notes)
                VALUES (1, NULL, 'Upper A', 100, 200, '')
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO session_steps (id, session_id, position, block_index, round, kind, is_skipped, result_reps)
                VALUES (1, 1, 0, 0, 1, 'WORK', 0, 8)
                """.trimIndent(),
            )
        }

        val migrated = helper.runMigrationsAndValidate(TEST_DB, 13, true, MIGRATION_12_13)

        migrated.use { db ->
            assertEquals("8", db.oneString("SELECT result_reps FROM session_steps"))
            assertEquals(
                "1",
                db.oneString(
                    "SELECT COUNT(*) FROM session_steps " +
                        "WHERE calibration_stop_reps IS NULL AND calibration_predicted_rir IS NULL",
                ),
            )
        }
    }

    private fun SupportSQLiteDatabase.insertExercise(name: String) = execSQL(
        """
        INSERT INTO exercises
            (id, parent_id, name, notes, weight_step_grams, is_archived,
             created_at_utc_millis, updated_at_utc_millis)
        VALUES (1, NULL, '$name', 'elbows tucked', 2500, 0, 100, 200)
        """.trimIndent(),
    )

    private fun SupportSQLiteDatabase.oneString(sql: String): String = query(sql).use { cursor ->
        cursor.moveToFirst()
        cursor.getString(0)
    }

    private fun SupportSQLiteDatabase.oneLong(sql: String): Long = query(sql).use { cursor ->
        cursor.moveToFirst()
        cursor.getLong(0)
    }

    private companion object {
        const val TEST_DB = "migration-test.db"
    }
}
