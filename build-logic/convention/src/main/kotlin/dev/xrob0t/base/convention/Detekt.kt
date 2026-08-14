package dev.xrob0t.base.convention

import io.gitlab.arturbosch.detekt.Detekt
import io.gitlab.arturbosch.detekt.extensions.DetektExtension
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType

/**
 * Static analysis for every module.
 *
 * ktlint (via Spotless) only checks formatting. Nothing was measuring the limits
 * `AGENTS.md` sets — functions under 50 lines, cyclomatic complexity under 10 —
 * so they were aspirations. This makes them build failures.
 */
internal fun Project.configureDetekt() {
    pluginManager.apply("io.gitlab.arturbosch.detekt")

    extensions.configure<DetektExtension> {
        buildUponDefaultConfig = true
        config.setFrom(rootProject.layout.projectDirectory.file("config/detekt.yml"))
        baseline = file("detekt-baseline.xml").takeIf { it.exists() }
        parallel = true
        // Type resolution is deliberately off: it requires a full compile
        // classpath per module and roughly triples analysis time, for rules this
        // project does not use.
        ignoreFailures = false
    }

    tasks.withType<Detekt>().configureEach {
        reports {
            html.required.set(true)
            xml.required.set(false)
            sarif.required.set(false)
            txt.required.set(false)
        }
    }
}
