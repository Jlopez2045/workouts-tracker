plugins {
    alias(libs.plugins.base.android.library)
    alias(libs.plugins.base.hilt)
}

android {
    namespace = "dev.xrob0t.base.core.observability"
}

dependencies {
    // The vendor SDK is an `implementation` detail on purpose: this is the only
    // module in the build that may name `io.sentry`, and Telemetry is what
    // everything else compiles against. Swapping backends stays a one-module job.
    implementation(libs.sentry.android)

    implementation(libs.kotlinx.coroutines.android)
}
