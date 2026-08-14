plugins {
    alias(libs.plugins.base.android.feature)
}

android {
    namespace = "dev.xrob0t.base.feature.exercises"
}

// Everything else comes from the `base.android.feature` convention plugin.
// Copy this module as the template for new features.
