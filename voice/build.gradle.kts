// Speech output and recognition on Android, behind the interfaces Speaker and Listener of :core.
// No quiz logic here: the flow (speak -> listen -> evaluate) lives in core and is tested there.
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "org.lcarsng.blindchess.voice"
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
    api(project(":core"))
    // Dispatchers.Main: SpeechRecognizer must be used on the main thread.
    implementation(libs.kotlinx.coroutines.android)
}
