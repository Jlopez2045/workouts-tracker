plugins {
    alias(libs.plugins.base.android.application)
    alias(libs.plugins.base.android.compose)
    alias(libs.plugins.base.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.xrob0t.base"

    defaultConfig {
        applicationId = "dev.xrob0t.base"
        // Custom runner so instrumented tests boot HiltTestApplication instead
        // of MainApplication — that is what lets a test replace a Hilt module.
        testInstrumentationRunner = "dev.xrob0t.base.HiltTestRunner"
    }
}

dependencies {
    implementation(projects.core.designsystem)
    implementation(projects.core.data)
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

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.hilt.android.testing)
    kspAndroidTest(libs.hilt.compiler)
}
