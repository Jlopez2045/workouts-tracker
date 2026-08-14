plugins {
    alias(libs.plugins.base.android.library)
    alias(libs.plugins.base.hilt)
    alias(libs.plugins.base.room)
}

android {
    namespace = "dev.xrob0t.base.core.database"
}

dependencies {
    api(projects.core.model)

    implementation(libs.kotlinx.coroutines.android)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
