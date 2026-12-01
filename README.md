# Blind Chess

Blindfold chess trainer with speech input and output for Wear OS and Android phones. Rebuild of an
earlier app; the first goal is the position quiz (name the colour of a square, by voice).

Status: phase 0 — project skeleton.

## Modules

| Module | What |
|---|---|
| `core` | pure Kotlin, no Android: board, quiz rules, scoring, speech vocabulary, the speak → listen → evaluate flow |
| `app` | Wear OS app (Compose for Wear) |
| `phone` | phone app (Compose, Material 3) |

## Build

Needs JDK 25 (e.g. the one bundled with Android Studio) and the Android SDK (`local.properties`).

```bash
./gradlew :core:test assembleDebug
```
