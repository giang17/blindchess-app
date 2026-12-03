import com.android.build.api.dsl.ApplicationExtension
import java.util.Properties

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
}

/**
 * Release builds of the watch app and the phone app: shrunk and optimized with R8, signed with
 * one key for both (same applicationId, and a later Data Layer link needs the same signature).
 *
 * The key never goes into the repository. Its four values come from the environment or, for
 * local builds, from local.properties (not committed):
 *
 *     BLINDCHESS_KEYSTORE            blindchess.keystore            path to the key store
 *     BLINDCHESS_KEYSTORE_PASSWORD   blindchess.keystorePassword
 *     BLINDCHESS_KEY_ALIAS           blindchess.keyAlias
 *     BLINDCHESS_KEY_PASSWORD        blindchess.keyPassword         (PKCS12: same as the store)
 *
 * Without a key store the release build stays unsigned (and cannot be installed).
 */
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}

fun releaseValue(env: String, property: String): String? =
    (System.getenv(env) ?: localProperties.getProperty(property))?.takeIf { it.isNotBlank() }

val releaseKeystore = releaseValue("BLINDCHESS_KEYSTORE", "blindchess.keystore")

subprojects {
    plugins.withId("com.android.application") {
        extensions.configure<ApplicationExtension> {
            if (releaseKeystore != null) {
                signingConfigs.create("release") {
                    storeFile = file(releaseKeystore)
                    storePassword = releaseValue("BLINDCHESS_KEYSTORE_PASSWORD", "blindchess.keystorePassword")
                    keyAlias = releaseValue("BLINDCHESS_KEY_ALIAS", "blindchess.keyAlias")
                    keyPassword = releaseValue("BLINDCHESS_KEY_PASSWORD", "blindchess.keyPassword")
                }
            }
            buildTypes.getByName("release") {
                if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
                // Measured on the watch (03.12.2026): the debug build drops 15–21 % of the frames
                // when scrolling the start list, the R8 build under 3 %.
                isMinifyEnabled = true
                isShrinkResources = true
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            }
        }
    }
}
