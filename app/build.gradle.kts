import io.sentry.android.gradle.extensions.InstrumentationFeature
import io.sentry.android.gradle.instrumentation.logcat.LogcatLevel

plugins {
    alias(libs.plugins.base.android.application)
    alias(libs.plugins.base.android.compose)
    alias(libs.plugins.base.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sentry.android.gradle)
}

/**
 * A DSN is not a credential. It is write-only, it is embedded in every copy of
 * the APK, and anyone holding the app already has it — so it lives in
 * `gradle.properties` as configuration rather than being fetched from a secret
 * store. The env var override is what lets a fork report to its own project
 * without editing a tracked file.
 */
val sentryDsn: Provider<String> = providers.environmentVariable("SENTRY_DSN")
    .orElse(providers.gradleProperty("sentry.dsn"))
    .orElse("")

/**
 * An org auth token, which *is* a credential — env var only, never a file in the
 * tree. Absent locally: uploads are skipped and the build still succeeds, which
 * is the difference between a release step and a chore every contributor pays.
 */
val sentryAuthToken: Provider<String> = providers.environmentVariable("SENTRY_AUTH_TOKEN")
val canUploadToSentry: Provider<Boolean> = sentryAuthToken.map(String::isNotBlank).orElse(false)

android {
    namespace = "dev.xrob0t.base"

    defaultConfig {
        applicationId = "dev.xrob0t.base"
        // Custom runner so instrumented tests boot HiltTestApplication instead
        // of MainApplication — that is what lets a test replace a Hilt module.
        testInstrumentationRunner = "dev.xrob0t.base.HiltTestRunner"

        buildConfigField("String", "SENTRY_DSN", "\"${sentryDsn.get()}\"")
    }

    buildFeatures {
        // Off by default in AGP 9. Enabled for exactly one field: the DSN has to
        // reach runtime somehow, and a constant in Kotlin source would be the
        // one piece of deploy configuration that needs a code change to alter.
        buildConfig = true
    }
}

sentry {
    org = "memyselfi-0g"
    projectName = "kotlin"
    authToken = sentryAuthToken

    // Release builds are minified, so a stack trace without this is a list of
    // one-letter method names. Gated on the token: no token, no upload, no
    // failed build.
    includeProguardMapping = true
    autoUploadProguardMapping = canUploadToSentry

    // Ships the surrounding source lines with each frame, so an issue is
    // readable in the browser without checking out the matching commit.
    includeSourceContext = canUploadToSentry
    autoUploadSourceContext = canUploadToSentry

    // Bytecode instrumentation. This is where most of the tracing comes from
    // and none of it is code anyone has to write or remember to write:
    //   DATABASE — a span per Room query, which is every read this app makes.
    //   FILE_IO  — backup export/import and the link-preview thumbnail cache.
    //   COMPOSE  — navigation breadcrumbs and per-screen transactions.
    // OKHTTP is absent because the one network call is a HttpURLConnection.
    tracingInstrumentation {
        enabled = true
        features = setOf(
            InstrumentationFeature.DATABASE,
            InstrumentationFeature.FILE_IO,
            InstrumentationFeature.COMPOSE,
        )

        // Rewrites android.util.Log calls into Sentry structured logs. WARNING
        // and above only — debug logging in a loop would be its own outage.
        logcat {
            enabled = true
            minLevel = LogcatLevel.WARNING
        }
    }

    // Versions come from libs.versions.toml like every other dependency. Left on,
    // the plugin injects its own SDK version and the catalog quietly stops being
    // the single source of truth.
    autoInstallation { enabled = false }

    // Build-time usage analytics, sent to Sentry's own project. Off: this build
    // reports on the app, not on itself.
    telemetry = false
}

dependencies {
    implementation(projects.core.designsystem)
    implementation(projects.core.data)
    implementation(projects.core.observability)
    implementation(projects.feature.dashboard)
    implementation(projects.feature.exercises)
    implementation(projects.feature.routines)
    implementation(projects.feature.session)
    implementation(projects.feature.notes)
    implementation(projects.feature.settings)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    // `:app` is the composition root and the only module allowed to name the
    // vendor directly — here for the navigation controller wrapper, which has to
    // sit at the NavHost and nowhere else.
    implementation(libs.sentry.android)
    implementation(libs.sentry.compose.android)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.hilt.android.testing)
    // RestAlarmTest drives the alarm directly; `:app` itself reaches it only through `:feature:session`.
    androidTestImplementation(projects.core.alarm)
    kspAndroidTest(libs.hilt.compiler)
}
