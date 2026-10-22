plugins {
    alias(libs.plugins.base.android.feature)
}

android {
    namespace = "dev.xrob0t.base.feature.dashboard"
}

dependencies {
    implementation(libs.vico.compose)

    // The context strip's body data. Through `BodySource`, never Health Connect
    // directly: `:core:health` is the only module that names it.
    implementation(projects.core.health)
}

// Everything else comes from the `base.android.feature` convention plugin.
