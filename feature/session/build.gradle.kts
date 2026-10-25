plugins {
    alias(libs.plugins.base.android.feature)
}

android {
    namespace = "dev.xrob0t.base.feature.session"
}

dependencies {
    // The alarm at the end of a rest, which has to outlive this screen.
    implementation(projects.core.alarm)
}
