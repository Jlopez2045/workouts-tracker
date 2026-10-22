plugins {
    alias(libs.plugins.base.android.feature)
}

android {
    namespace = "dev.xrob0t.base.feature.dashboard"
}

dependencies {
    implementation(libs.vico.compose)
}

// Everything else comes from the `base.android.feature` convention plugin.
