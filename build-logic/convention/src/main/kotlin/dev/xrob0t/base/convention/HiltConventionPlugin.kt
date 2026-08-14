package dev.xrob0t.base.convention

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/**
 * Hilt via KSP (not kapt) — KSP is roughly 2x faster and is the only supported
 * annotation processor path going forward.
 */
class HiltConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.google.devtools.ksp")

        dependencies {
            add("ksp", libs.findLibrary("hilt-compiler").get())
        }

        // The Hilt Gradle plugin is only needed where components are generated —
        // i.e. the module holding @HiltAndroidApp. Library modules just need the
        // runtime + compiler, which keeps their builds faster.
        pluginManager.withPlugin("com.android.application") {
            pluginManager.apply("com.google.dagger.hilt.android")
        }

        dependencies {
            add("implementation", libs.findLibrary("hilt-android").get())
        }
    }
}
