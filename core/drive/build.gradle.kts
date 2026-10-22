plugins {
    alias(libs.plugins.base.android.library)
    alias(libs.plugins.base.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.xrob0t.base.core.drive"
}

dependencies {
    // `api`, not `implementation`: DataResult appears in DriveBackupStore's
    // signatures, so callers need it on their compile classpath anyway.
    api(projects.core.model)
    implementation(projects.core.observability)

    // The vendor SDK is an `implementation` detail on purpose, exactly as
    // `io.sentry` is in `:core:observability`: this is the only module in the
    // build that may name `com.google.android.gms`, and DriveBackupStore is what
    // everything else compiles against. Moving to another remote — S3, WebDAV,
    // a self-hosted box — stays a one-module job.
    implementation(libs.play.services.auth)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
}
