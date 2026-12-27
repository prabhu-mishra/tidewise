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
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        // Builds for trying things out live beside the real one, with a planner of their own.
        debug { applicationIdSuffix = ".debug" }
        // As fast as the real one, but signed with the key for trying things out.
        create("trial") {
            initWith(getByName("release"))
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}

dependencies { implementation(project(":app")) }
