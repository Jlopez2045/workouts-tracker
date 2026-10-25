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

    // The Drive backup destination. `api` because `SettingsUiState` carries a
    // `DriveBackup` for the restore picker, so `:app` needs the type to resolve
    // this module. `:core:drive` is still the only module that names
    // `com.google.android.gms`; this screen sees two interfaces and a token.
    api(projects.core.drive)

    // The rest alarm's sound, chosen here and played by the alarm.
    implementation(projects.core.alarm)
}
