plugins {
    alias(libs.plugins.base.android.library)
    alias(libs.plugins.base.hilt)
}

android {
    namespace = "dev.xrob0t.base.core.health"
}

dependencies {
    // `api`: DataResult and the body types appear in BodySource's signatures.
    api(projects.core.model)
    implementation(projects.core.observability)

    // The vendor SDK is an implementation detail, as play-services-auth is in
    // `:core:drive`: this is the only module that may name
    // `androidx.health.connect`, and BodySource is what everything else sees.
    // The permission contract crosses the boundary as androidx.activity's type.
    implementation(libs.health.connect.client)

    implementation(libs.kotlinx.coroutines.android)
}
