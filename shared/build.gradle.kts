// What the phone app and the watch app have in common above core and voice: the game (session,
// engines, stores), the texts, and the style (font, colours, boxes, buttons). The layouts differ
// and stay in the apps.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "org.lcarsng.blindchess.shared"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    defaultConfig {
        minSdk = 36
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
    api(project(":core"))
    api(project(":voice"))
    implementation(libs.kotlinx.coroutines.android)
    // Highscore and settings.
    implementation(libs.datastore.preferences)
    // One highscore for phone and watch (Data Layer).
    implementation(libs.play.services.wearable)
    implementation(platform(libs.compose.bom))
    api(libs.ui)
    api(libs.foundation)
}
