package dev.xrob0t.base.convention

import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.kotlin.dsl.assign
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

/**
 * A pure-Kotlin module with no Android dependency.
 *
 * Used for `:core:model`. Keeping the domain types off Android means their tests
 * are plain JVM tests — milliseconds, no Robolectric, no emulator — and it makes
 * an accidental `android.*` import in the domain layer a compile error rather
 * than a code-review question.
 */
class JvmLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        with(pluginManager) {
            apply("org.jetbrains.kotlin.jvm")
        }

        configureDetekt()

        val javaVersion = JavaVersion.toVersion(libs.version("jvmTarget"))

        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = javaVersion
            targetCompatibility = javaVersion
        }

        extensions.configure<KotlinJvmProjectExtension> {
            compilerOptions {
                jvmTarget = JvmTarget.fromTarget(libs.version("jvmTarget"))
                allWarningsAsErrors =
                    providers
                        .gradleProperty("base.strict")
                        .map(String::toBoolean)
                        .orElse(false)
            }
        }

        dependencies {
            add("testImplementation", libs.findLibrary("junit").get())
        }
    }
}
