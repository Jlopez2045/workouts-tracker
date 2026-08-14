plugins {
    alias(libs.plugins.base.android.feature)
}

android {
    namespace = "dev.xrob0t.base.feature.settings"
}

dependencies {
    // The only feature that touches telemetry, and only to offer the switch.
    // Deliberately not added to the feature convention plugin: reporting belongs
    // at the data edge, and putting it within reach of every screen is how
    // ad-hoc logging starts.
    implementation(projects.core.observability)
}
