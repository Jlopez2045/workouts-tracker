package dev.xrob0t.base.convention

import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType

/**
 * Access to the root `gradle/libs.versions.toml` from inside a convention plugin.
 *
 * Precompiled plugin classes cannot use the generated `libs` accessor, so this
 * is the supported way to keep versions in exactly one place.
 */
internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.version(alias: String): String = findVersion(alias)
    .orElseThrow { IllegalStateException("Missing version '$alias' in libs.versions.toml") }
    .requiredVersion
