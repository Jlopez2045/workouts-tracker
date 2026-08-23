package dev.xrob0t.base.convention

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.Project
import org.gradle.kotlin.dsl.assign
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.jetbrains.kotlin.compose.compiler.gradle.ComposeCompilerGradlePluginExtension

/** Compose configuration shared by every module that renders UI. */
internal fun Project.configureAndroidCompose(commonExtension: CommonExtension) {
    // Property access, not the `buildFeatures { }` block — see the note in
    // configureKotlinAndroid about the AGP 9 CommonExtension surface.
    commonExtension.buildFeatures.compose = true

    extensions.configure<ComposeCompilerGradlePluginExtension> {
        // Recomposition traces in Layout Inspector, release builds unaffected.
        includeSourceInformation = true

        // Strong skipping is on by default since Kotlin 2.0; stability config
        // handles the types Compose cannot infer (e.g. kotlinx immutable types).
        stabilityConfigurationFiles.add(
            rootProject.layout.projectDirectory.file("compose-stability.conf"),
        )

        // Uncomment when you need to chase recomposition regressions:
        // reportsDestination = layout.buildDirectory.dir("compose-reports")
        // metricsDestination = layout.buildDirectory.dir("compose-metrics")
    }

    dependencies {
        val bom = libs.findLibrary("androidx-compose-bom").get()
        // The BOM aligns every Compose artifact version — never pin them individually.
        add("implementation", platform(bom))
        add("androidTestImplementation", platform(bom))

        add("implementation", libs.findLibrary("androidx-compose-ui").get())
        add("implementation", libs.findLibrary("androidx-compose-ui-graphics").get())
        add("implementation", libs.findLibrary("androidx-compose-ui-tooling-preview").get())
        add("implementation", libs.findLibrary("androidx-compose-material3").get())

        // `debugImplementation` keeps the tooling/preview runtime out of release APKs.
        add("debugImplementation", libs.findLibrary("androidx-compose-ui-tooling").get())
        add("debugImplementation", libs.findLibrary("androidx-compose-ui-test-manifest").get())

        add("androidTestImplementation", libs.findLibrary("androidx-compose-ui-test-junit4").get())

        // Compose's test artifact still drags in Espresso 3.5, which calls a
        // framework method that no longer exists — every UI test on a current
        // system image dies in `Espresso.onIdle` before it reaches an assertion.
        // Named here so the version is the catalog's decision rather than a
        // transitive accident.
        add("androidTestImplementation", libs.findLibrary("androidx-test-espresso-core").get())
    }
}
