# Contributing to Blind Chess

Contributions are welcome: bug reports, ideas for quizzes, translations, fixes and features.

## Before you start

- For a bug or an idea, open an [issue](https://github.com/giang17/blindchess-app/issues/new/choose) first.
- For a larger change, describe it in an issue before writing code, so that the approach can be agreed on.
- Small fixes (typos, obvious bugs) can go straight to a pull request.

## Build and test

Requirements and build steps are in the [README](README.md#build). Before opening a pull request, run

```bash
./gradlew :core:test assembleDebug
```

The same command runs automatically for every pull request.

## Where things are

| Module | Content |
|---|---|
| `core` | pure Kotlin, no Android: board, quiz rules, scoring, spoken texts, vocabulary and parsers, the session that speaks, listens and evaluates; all unit tests live here |
| `voice` | Android: text-to-speech, speech recognition and audio focus behind the interfaces of `core` |
| `vosk` | Android: offline recognition with Vosk (German on the watch); the model is downloaded at build time |
| `shared` | Android, for both apps: the game (session, engines, stores), texts, font and style, what a screen shows |
| `app` | Wear OS app: layouts, activity, tile |
| `phone` | phone app: layouts and activity |
| `probe` | measuring tool for the speech engines, debug builds only |

Two rules keep the project testable:

- **`core` stays pure Kotlin.** No Android import in `core`; Android parts hang on its interfaces
  (`Speaker`, `Listener`).
- **A question is a sequence, not a set of callbacks.** Each turn is one coroutine
  (speak → listen → evaluate → speak). No flags, no debouncing, no `delay` to synchronise, and no
  code that looks at the spoken text to decide what happens next.

What both apps need goes into `shared`; the apps themselves only hold layouts.

## Adding a quiz

Look at an existing quiz, e.g. the knight and bishop quiz: rules in `core/…/quiz/ReachQuiz.kt`,
spoken texts per language in `ReachPhrases.kt`, the flow in `ReachSession.kt`, tests in
`core/src/test/…/quiz/`. The screens follow in `shared` (`ReachView.kt`) and in both apps.

## Translations

There are two kinds of texts:

- **Screen texts** in `shared/src/main/res/values-*/strings.xml` (and `app`, `phone`).
- **Spoken texts and the words the app listens for**, in Kotlin: `Vocabulary` (`core/…/speech/`) and
  the `*Phrases` classes (`core/…/quiz/`), one instance per language.

A new language needs both, plus a speech recognizer for it on the device. Current languages:
English, German. The app follows the system language.

## Style

- Kotlin with the official code style (Android Studio default); comments in English.
- Keep pull requests focused on one topic; describe what you tested (device or emulator, Android /
  Wear OS version, language).

## Privacy

Never attach voice recordings to issues or pull requests. If the app misheard you, write down what
you said and what it understood.

## License

By submitting a pull request you agree that your contribution is licensed under the
[GNU General Public License v3.0](LICENSE), like the rest of the project.
