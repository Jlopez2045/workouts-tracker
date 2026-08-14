package dev.xrob0t.base.convention

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.kotlin.dsl.assign
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

/**
 * Baseline Android + Kotlin configuration shared by every module.
 *
 * If you find yourself copying a setting between two `build.gradle.kts` files,
 * it belongs here instead.
 *
 * Note the property access (`defaultConfig.minSdk`) rather than the block form
 * (`defaultConfig { }`): as of AGP 9 the lambda-accepting DSL functions are
 * declared on ApplicationExtension/LibraryExtension, while CommonExtension —
 * the type both share — exposes only the getters.
 */
internal fun Project.configureKotlinAndroid(commonExtension: CommonExtension) {
    configureDetekt()

    with(commonExtension) {
        // AGP 9 has built-in Kotlin support: applying `org.jetbrains.kotlin.android`
        // is now an error, and this flag replaces it.
        enableKotlin = true

        compileSdk = libs.version("compileSdk").toInt()
        buildToolsVersion = libs.version("buildTools")
        defaultConfig.minSdk = libs.version("minSdk").toInt()

        val javaVersion = JavaVersion.toVersion(libs.version("jvmTarget"))
        compileOptions.sourceCompatibility = javaVersion
        compileOptions.targetCompatibility = javaVersion

        // A lint error fails the build. Suppress deliberately and in writing,
        // via lint.xml or @Suppress — never by lowering the bar globally.
        lint.warningsAsErrors = true
        lint.abortOnError = true
        lint.checkDependencies = true
        lint.baseline = file("lint-baseline.xml").takeIf { it.exists() }
    }

    extensions.configure<KotlinAndroidProjectExtension> {
        compilerOptions {
            jvmTarget = JvmTarget.fromTarget(libs.version("jvmTarget"))

            // Warnings become errors in CI so they cannot accumulate. Locally the
            // build stays usable — pass -Pbase.strict=true to reproduce CI.
            allWarningsAsErrors =
                providers
                    .gradleProperty("base.strict")
                    .map(String::toBoolean)
                    .orElse(false)

            // Treat @Nullable/@NonNull from Java interop as real nullability
            // instead of permissive platform types.
            freeCompilerArgs.add("-Xjsr305=strict")
        }
    }

    dependencies {
        add("implementation", libs.findLibrary("androidx-core-ktx").get())
        add("testImplementation", libs.findLibrary("junit").get())
        add("testImplementation", libs.findLibrary("kotlinx-coroutines-test").get())
        add("testImplementation", libs.findLibrary("turbine").get())
    }
}
