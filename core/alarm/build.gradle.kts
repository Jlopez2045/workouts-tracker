plugins {
    alias(libs.plugins.base.android.library)
    alias(libs.plugins.base.hilt)
}

android {
    namespace = "dev.xrob0t.base.core.alarm"
}

dependencies {
    // `api`: RunningRest appears in RestAlarm's signature.
    api(projects.core.model)
    implementation(projects.core.observability)

    // ActivityResultContract, for the tone picker.
    implementation(libs.androidx.activity)
    implementation(libs.kotlinx.coroutines.android)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
