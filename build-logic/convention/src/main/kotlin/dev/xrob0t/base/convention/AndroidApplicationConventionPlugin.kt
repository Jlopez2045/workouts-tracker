package dev.xrob0t.base.convention

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/** Applied by `:app` — the single installable module. */
class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        with(pluginManager) {
            apply("com.android.application")
        }

        extensions.configure<ApplicationExtension> {
            configureKotlinAndroid(this)

            defaultConfig {
                targetSdk = libs.version("targetSdk").toInt()
                versionCode = 1
                versionName = "0.1.0"
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            }

            buildTypes {
                debug {
                    applicationIdSuffix = ".debug"
                    versionNameSuffix = "-debug"
                }
                release {
                    isMinifyEnabled = true
                    isShrinkResources = true
                    proguardFiles(
                        getDefaultProguardFile("proguard-android-optimize.txt"),
                        "proguard-rules.pro",
                    )
                    // Debug signing so `assembleRelease` works out of the box.
                    // Replace with a real signingConfig before shipping.
                    signingConfig = signingConfigs.getByName("debug")
                }

                // Release speed, on the app you already have installed.
                //
                // A debug build is not the app: unminified, `debuggable`, and
                // running under the JIT rather than compiled ahead of time. On a
                // 120Hz screen that difference is the whole frame budget —
                // measured on this project, 11ms a frame against 7ms for the
                // same screen built for release.
                //
                // So this is a release build wearing the debug application id.
                // That is the point of it: same id and same signing key means
                // installing it *replaces* the debug app rather than sitting
                // beside it, and the training log stays where it is. It is how
                // you find out what the app actually feels like, and how any
                // measurement of it is taken.
                create("fast") {
                    initWith(getByName("release"))
                    applicationIdSuffix = ".debug"
                    versionNameSuffix = "-fast"
                    isDebuggable = false
                    signingConfig = signingConfigs.getByName("debug")
                    // Feature modules build debug and release only; this tells
                    // Gradle which of theirs to use for this one.
                    matchingFallbacks += "release"
                }
            }

            packaging {
                resources {
                    excludes += "/META-INF/{AL2.0,LGPL2.1}"
                }
            }
        }
    }
}
