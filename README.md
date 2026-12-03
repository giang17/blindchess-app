# Blind Chess

Blindfold chess trainer with speech input and output for Wear OS and Android phones. Rebuild of an
earlier app; the first goal is the position quiz (name the colour of a square, by voice).

Status: the position quiz is playable by voice and by buttons on the phone and on the watch,
in German and English.

## Modules

| Module | What |
|---|---|
| `core` | pure Kotlin, no Android: board, quiz rules, scoring, speech vocabulary and parser, the speak → listen → evaluate flow as one coroutine (`QuizSession`), finding the start of an answer from sound levels |
| `voice` | Android: text-to-speech, speech recognition and audio focus behind the interfaces of `core` |
| `shared` | Android, for both apps: the game (session, engines, stores), texts, font and style, what a screen shows |
| `app` | Wear OS app: layouts and activity |
| `phone` | phone app: layouts and activity |
| `probe` | measuring tool for the speech engines, debug builds only |

How it works: a question is one sequence of suspending calls (speak, listen, evaluate, speak),
so speaking and listening cannot overlap. Recognition prefers the on-device recognizer and falls
back to the online one where the language is not installed. Answers can also be given by button.

## Build

Needs JDK 25 (e.g. the one bundled with Android Studio) and the Android SDK (`local.properties`).

```bash
./gradlew :core:test assembleDebug
```

Release builds (`assembleRelease`) are shrunk with R8 and signed with one key for both apps. The
key stays outside the repository; its path and passwords come from the environment
(`BLINDCHESS_KEYSTORE`, `BLINDCHESS_KEYSTORE_PASSWORD`, `BLINDCHESS_KEY_ALIAS`,
`BLINDCHESS_KEY_PASSWORD`) or from `local.properties` (`blindchess.keystore`, …; see
`build.gradle.kts`). Without a key the release APKs stay unsigned. The demo screens and the
measuring tool are only in debug builds.

## Font

The font Antonio is licensed under the SIL Open Font License 1.1 (`shared/OFL-Antonio.txt`).

## Chess pieces

The drawings of the pieces (`shared/src/main/res/drawable/piece_*.xml`) are by Cburnett
(Wikimedia Commons, 2006), used under the BSD licence (`shared/LICENSE-chess-pieces.txt`).
