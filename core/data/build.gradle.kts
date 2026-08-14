plugins {
    alias(libs.plugins.base.android.library)
    alias(libs.plugins.base.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.xrob0t.base.core.data"
}

dependencies {
    // `api`, not `implementation`: DataResult and the domain types appear in
    // this module's public signatures, so consumers need them on their compile
    // classpath anyway.
    api(projects.core.model)
    implementation(projects.core.database)
    implementation(projects.core.observability)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
}
