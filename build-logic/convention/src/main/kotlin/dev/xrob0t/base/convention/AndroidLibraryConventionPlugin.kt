package dev.xrob0t.base.convention

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/** Baseline for every non-app module. */
class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        with(pluginManager) {
            apply("com.android.library")
        }

        extensions.configure<LibraryExtension> {
            configureKotlinAndroid(this)

            defaultConfig {
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
                // Library modules must not declare targetSdk — the app decides.
                consumerProguardFiles("consumer-rules.pro")
            }

            testOptions {
                unitTests {
                    // Android framework stubs return sane defaults instead of throwing.
                    isReturnDefaultValues = true
                    isIncludeAndroidResources = true
                }
            }
        }
    }
}
