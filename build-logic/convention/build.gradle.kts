import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
}

group = "dev.xrob0t.base.buildlogic"

// Must match the JVM that Gradle/AGP run on.
java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

dependencies {
    // `compileOnly` — these plugins are applied by the *consuming* build, not
    // shipped as runtime dependencies of the convention plugins themselves.
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.compose.gradlePlugin)
    compileOnly(libs.ksp.gradlePlugin)
    compileOnly(libs.room.gradlePlugin)
    compileOnly(libs.detekt.gradlePlugin)
}

// Registering plugins by id here is what makes `alias(libs.plugins.base...)`
// work in module build files.
gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "base.android.application"
            implementationClass = "dev.xrob0t.base.convention.AndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "base.android.library"
            implementationClass = "dev.xrob0t.base.convention.AndroidLibraryConventionPlugin"
        }
        register("androidCompose") {
            id = "base.android.compose"
            implementationClass = "dev.xrob0t.base.convention.AndroidComposeConventionPlugin"
        }
        register("androidFeature") {
            id = "base.android.feature"
            implementationClass = "dev.xrob0t.base.convention.AndroidFeatureConventionPlugin"
        }
        register("hilt") {
            id = "base.hilt"
            implementationClass = "dev.xrob0t.base.convention.HiltConventionPlugin"
        }
        register("jvmLibrary") {
            id = "base.jvm.library"
            implementationClass = "dev.xrob0t.base.convention.JvmLibraryConventionPlugin"
        }
        register("room") {
            id = "base.room"
            implementationClass = "dev.xrob0t.base.convention.RoomConventionPlugin"
        }
    }
}
