plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
}

kotlin {
    jvmToolchain(21)
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            implementation(project(":core"))
            implementation(libs.compose.runtime)
            implementation(libs.compose.ui)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
        }
        getByName("desktopMain").dependencies {
            implementation(libs.compose.desktop)
        }
        getByName("desktopTest").dependencies {
            implementation(kotlin("test"))
            implementation(libs.compose.ui.test)
        }
    }
}

compose.desktop {
    application {
        mainClass = "tidewise.app.MainKt"
        nativeDistributions {
            packageName = "tidewise"
            packageVersion = "0.1.0"
            description = "A calm planner that follows your energy"
            licenseFile.set(rootProject.file("LICENSE"))
        }
    }
}
