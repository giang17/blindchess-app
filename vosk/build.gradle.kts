// Offline speech recognition with Vosk (German on the watch, where the system recognizer has no
// offline German). Its own module, so the phone app does not carry the native libraries.
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "org.lcarsng.blindchess.vosk"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    defaultConfig {
        minSdk = 36
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    api(project(":voice"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.vosk.android)
}
