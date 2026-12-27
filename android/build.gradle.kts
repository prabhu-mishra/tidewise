plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "tidewise.android"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "io.github.prabhumishra.tidewise"
        minSdk = 26
        targetSdk = 37
        versionCode = 1100
        versionName = "0.11.0"
    }
    // The same letters as on the desktop.
    sourceSets["main"].assets.directories.add("../app/src/letters")
    // A build for trying things out lives beside the real one, with a planner of its own.
    buildTypes { debug { applicationIdSuffix = ".debug" } }
}

dependencies { implementation(project(":app")) }
