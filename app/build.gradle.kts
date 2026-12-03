// Wear OS app: thin UI on top of :core (Compose for Wear).
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.zip.ZipFile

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
        // The release workflow sets both (-PversionCode, -PversionName) for both apps.
        versionCode = (findProperty("versionCode") as String?)?.toInt() ?: 1
        versionName = (findProperty("versionName") as String?) ?: "0.1"
        // Vosk brings its native library for four ABIs (about 10 MB each). The watch runs 32-bit
        // apps only (Pixel Watch 5: ro.product.cpu.abilist armeabi-v7a,armeabi; an arm64-only
        // APK fails with INSTALL_FAILED_NO_MATCHING_ABIS, measured 02.12.2026).
        ndk {
            abiFilters += "armeabi-v7a"
        }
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
    // German speech recognition on the watch (offline).
    implementation(project(":vosk"))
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

/**
 * German speech model for Vosk (`vosk-model-small-de-0.15`, Apache 2.0, 46 MB): downloaded once
 * into the Gradle home, checked against a fixed SHA-256 and unpacked into the assets of the
 * watch app; the app copies it to its files on first use. The model is not in the repository.
 */
abstract class VoskModelTask : DefaultTask() {
    @get:Input
    abstract val url: Property<String>

    @get:Input
    abstract val sha256: Property<String>

    /** The downloaded zip; outside the build directory, so `clean` does not download it again. */
    @get:Internal
    abstract val zip: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun unpack() {
        val zip = zip.get().asFile
        if (!zip.isFile || sha256(zip) != sha256.get()) {
            zip.parentFile.mkdirs()
            val part = File(zip.path + ".part")
            logger.lifecycle("Downloading ${url.get()}")
            URI(url.get()).toURL().openStream().use { input -> part.outputStream().use { input.copyTo(it) } }
            val actual = sha256(part)
            check(actual == sha256.get()) { "SHA-256 of ${url.get()} is $actual, expected ${sha256.get()}" }
            Files.move(part.toPath(), zip.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        val out = outputDir.get().asFile
        out.deleteRecursively()
        out.mkdirs()
        val root = out.canonicalPath + File.separator
        ZipFile(zip).use { archive ->
            archive.entries().asSequence().filter { !it.isDirectory }.forEach { entry ->
                val target = File(out, entry.name).canonicalFile
                check(target.path.startsWith(root)) { "zip entry outside the target: ${entry.name}" }
                target.parentFile.mkdirs()
                archive.getInputStream(entry).use { input -> target.outputStream().use { input.copyTo(it) } }
            }
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

val voskModel = tasks.register<VoskModelTask>("voskModel") {
    // Same name as VOSK_MODEL_DE in :vosk (the directory inside the zip).
    url.set("https://alphacephei.com/vosk/models/vosk-model-small-de-0.15.zip")
    // Checked 02.12.2026: download from alphacephei.com, files identical to the copy of the old
    // project (2025).
    sha256.set("b7e53c90b1f0a38456f4cd62b366ecd58803cd97cd42b06438e2c131713d5e43")
    zip.set(File(gradle.gradleUserHomeDir, "caches/blindchess/vosk-model-small-de-0.15.zip"))
    outputDir.set(layout.buildDirectory.dir("generated/vosk-model"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(voskModel, VoskModelTask::outputDir)
    }
}
