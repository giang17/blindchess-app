// Wear OS app: thin UI on top of :core (Compose for Wear).
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "org.lcarsng.blindchess"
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
    useLibrary("wear-sdk")
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.ui)
    implementation(libs.foundation)
    implementation(libs.ui.tooling.preview)
    implementation(libs.wear.compose.material3)
    implementation(libs.wear.compose.foundation)
    debugImplementation(libs.ui.tooling)
    // Tile: highscore and a start (Glance Wear with Remote Compose, alpha).
    implementation(libs.glance.wear)
    implementation(libs.glance.wear.core)
    implementation(libs.remote.core)
    implementation(libs.remote.creation.compose)
    // Measuring tool for TTS and speech recognition (phase 0), debug builds only.
    debugImplementation(project(":probe"))
}
