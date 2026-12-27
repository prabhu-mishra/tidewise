plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
    alias(libs.plugins.android.library)
}

kotlin {
    jvmToolchain(21)
    jvm("desktop")
    android {
        namespace = "tidewise.app"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 26
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":core"))
            implementation(libs.compose.runtime)
            implementation(libs.compose.ui)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
        }
        // For everything with a Java virtual machine: files, for now.
        val javaMain by creating { dependsOn(commonMain.get()) }
        androidMain {
            dependsOn(javaMain)
            dependencies { implementation(libs.activity) }
        }
        getByName("desktopMain") {
            dependsOn(javaMain)
            resources.srcDir("src/letters")
        }
        getByName("desktopMain").dependencies {
            implementation(libs.compose.desktop)
            implementation(libs.dbus.core)
            implementation(libs.dbus.socket)
        }
        getByName("desktopTest").dependencies {
            implementation(kotlin("test"))
            implementation(libs.compose.ui.test)
        }
    }
}

// Each test class gets its own process, so they can run side by side.
tasks.withType<Test>().configureEach { maxParallelForks = 4 }

compose.desktop {
    application {
        mainClass = "tidewise.app.MainKt"
        javaHome = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(21) }.get().metadata.installationPath.asFile.path
        nativeDistributions {
            packageName = "tidewise"
            packageVersion = "0.10.0"
            description = "A calm planner that follows your energy"
            licenseFile.set(rootProject.file("LICENSE"))
            // jdk.security.auth is how the D-Bus library finds out who is logged in.
            modules("java.instrument", "jdk.unsupported", "jdk.security.auth")
            linux { iconFile.set(file("src/desktopMain/resources/tidewise.png")) }
        }
    }
}
