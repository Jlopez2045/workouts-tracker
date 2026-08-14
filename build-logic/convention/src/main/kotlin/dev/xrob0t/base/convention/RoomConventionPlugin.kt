package dev.xrob0t.base.convention

import androidx.room.gradle.RoomExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * Room via KSP, with schema export switched on.
 *
 * The exported JSON schemas are committed. They are what lets Room verify a
 * migration against the previous schema at build time instead of discovering the
 * mismatch as a crash on a device holding the only copy of your training history.
 */
class RoomConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        with(pluginManager) {
            apply("androidx.room")
            apply("com.google.devtools.ksp")
        }

        extensions.configure<RoomExtension> {
            schemaDirectory("$projectDir/schemas")
        }

        dependencies {
            add("implementation", libs.findLibrary("room-runtime").get())
            add("ksp", libs.findLibrary("room-compiler").get())
            // Bundled SQLite: the same engine version on every device and in
            // tests, instead of whatever the OS image happens to ship.
            add("implementation", libs.findLibrary("sqlite-bundled").get())
        }
    }
}
