pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Blind Chess"
// core: pure Kotlin (no Android) -- board, quiz rules, scoring, speech vocabulary, quiz flow.
include(":core")
// voice: Android speech output and recognition behind the interfaces of core.
include(":voice")
include(":vosk")
// shared: game, texts and style for the phone and the watch app.
include(":shared")
// app: Wear OS, phone: handheld. Both thin UIs on top of core.
include(":app")
include(":phone")
// probe: measuring tool for speech engines on watch and phone (debug builds only).
include(":probe")
