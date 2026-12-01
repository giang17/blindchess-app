// Phone app: thin UI on top of :core (Compose, Material 3).
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "org.lcarsng.blindchess.phone"
    compileSdk {
        // 37.2: Compose libraries from BOM 2026.11 require at least 37.1.
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        // Same id on watch and phone (for a later Data Layer link). Differs on purpose from the
        // old app (net.lcarsng.blindchess), so both can stay installed side by side.
        applicationId = "org.lcarsng.blindchess"
        minSdk = 36
        targetSdk = 37
        versionCode = 1
        versionName = "0.1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":voice"))
    implementation(libs.core.ktx)
    // Highscore and settings.
    implementation(libs.datastore.preferences)
    implementation(libs.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.ui)
    implementation(libs.foundation)
    implementation(libs.ui.tooling.preview)
    implementation(libs.material3)
    debugImplementation(libs.ui.tooling)
    // Measuring tool for TTS and speech recognition (phase 0), debug builds only.
    debugImplementation(project(":probe"))
}
