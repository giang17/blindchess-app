// Measuring tool for the speech engines on watch and phone (phase 0). Debug builds only; started
// with adb, writes one JSON line per measurement to logcat (tag BlindChessProbe).
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "org.lcarsng.blindchess.probe"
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
}

dependencies {
    // Mode "session" plays the quiz with the real engines.
    implementation(project(":voice"))
    implementation(project(":vosk"))
}
