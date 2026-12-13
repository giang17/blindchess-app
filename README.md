# Blind Chess

![Blind Chess — the board in your head, by voice on watch and phone. “This game is a touchstone of the mind.” — Goethe, Götz von Berlichingen](docs/screenshots/banner.png)

<p>
<a href="https://github.com/giang17/blindchess-app/actions/workflows/build.yml"><img src="https://github.com/giang17/blindchess-app/actions/workflows/build.yml/badge.svg" alt="Build"></a>
<a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-blue" alt="License: GPL-3.0"></a>
<img src="https://img.shields.io/badge/Wear%20OS-6%2B-4285F4?logo=wearos&logoColor=white" alt="Wear OS 6+">
<img src="https://img.shields.io/badge/Android-16%2B-3DDC84?logo=android&logoColor=white" alt="Android 16+">
<a href="https://github.com/sponsors/giang17"><img src="https://img.shields.io/badge/sponsor-%E2%9D%A4-db61a2?logo=githubsponsors&logoColor=white" alt="Sponsor"></a>
</p>

A blindfold chess trainer for **Wear OS** and **Android**. The app asks out loud, you answer out
loud: the colour of a square, where a knight can jump, where a bishop can go, where the pieces
stood, where a piece can move. Training for the board in your head, on a walk, with your eyes closed, without looking at a
screen. Answers by button or tap work as well. No account and no internet permission.

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/watch-1-ask.png" width="180" alt="Watch: what colour is e4?"><br><sub>“What colour is the square e4?”</sub></td>
    <td align="center"><img src="docs/screenshots/watch-2-memory-3.png" width="180" alt="Watch: pieces shown one by one"><br><sub>Remember the pieces</sub></td>
    <td align="center"><img src="docs/screenshots/watch-3-moves-done.png" width="180" alt="Watch: squares of a piece, with a mistake"><br><sub>Where can it move?</sub></td>
    <td align="center"><img src="docs/screenshots/watch-4-start.png" width="180" alt="Watch: start list"><br><sub>Choose a quiz</sub></td>
  </tr>
</table>
<table>
  <tr>
    <td align="center"><img src="docs/screenshots/phone-1-ask.png" width="160" alt="Phone: square colour"><br><sub>Square colour</sub></td>
    <td align="center"><img src="docs/screenshots/phone-2-knight.png" width="160" alt="Phone: knight"><br><sub>Knight</sub></td>
    <td align="center"><img src="docs/screenshots/phone-3-memory.png" width="160" alt="Phone: pieces"><br><sub>Pieces</sub></td>
    <td align="center"><img src="docs/screenshots/phone-4-moves-ask.png" width="160" alt="Phone: moves"><br><sub>Moves</sub></td>
    <td align="center"><img src="docs/screenshots/phone-5-best.png" width="160" alt="Phone: new high score"><br><sub>New high score</sub></td>
  </tr>
</table>

<sub>The screenshots show made-up games (debug builds only: start the app with <code>--es demo &lt;screen&gt;</code>, see <code>MainActivity</code>). The colours follow the wallpaper; the phone also comes in light.</sub>

## Quizzes

| Quiz | The app says | You say |
|---|---|---|
| **Square colour** | “What colour is the square e4?” | “white” or “black” |
| **Knight** | “Knight on e4.” | every square the knight can jump to, one by one |
| **Bishop** | “Bishop on c1.” | 6 squares the bishop can reach, any 6 of its 7 to 13 |
| **Pieces** | a few pieces and their squares, one after the other | the square of the piece it asks for |
| **Moves** | a few pieces and their squares | every square a named piece can move to |

A game has rounds, a limited number of mistakes and a time bonus for quick answers. Each quiz keeps
its own high score; phone and watch share it. Buttons for “repeat” and “skip” are on every question
(in the square colour quiz on the watch: “white” and “black” only).

## Features

- **Voice first:** every question is spoken (text-to-speech of the system) and answered by voice.
  Speaking and listening never overlap: a question is one sequence of speak → listen → evaluate → speak.
- **Vibration:** a tick when listening begins, a click for a right answer, a double click for a
  wrong one, a long buzz at the end of a game; buttons that do not answer tap when pressed.
- **Buttons only:** a setting for quiet places. Then nothing is spoken; each text stays on screen
  for its reading time, and squares are named by tapping (on the watch: file, then rank).
- **Watch and phone:** the same game on both, with a layout of its own for the round screen of the
  watch (what is said lies large on a dark veil until the watch listens), a tile on the watch,
  landscape on the phone.
- **Pause** keeps the game on its screen; it resumes with the same question.
- **Languages:** English and German, following the system language.

## Speech recognition

The phone uses the speech recognizer of the system and prefers its on-device model; where the language
is not installed for offline use, the system recognizer may use the network on its own. On the watch,
German is recognised offline with [Vosk](https://alphacephei.com/vosk/) (`vosk-model-small-de-0.15`,
downloaded once at build time and checked against a fixed SHA-256), because the system recognizer
of the watch offers no offline German (measured on a Pixel Watch 5).

The app itself has no internet permission and keeps no recordings.

## Get involved

The project is open source and contributions are welcome — you don't need to write code to help.

- 🐞 **Found a bug, or did it mishear you?** [Report it](https://github.com/giang17/blindchess-app/issues/new?template=bug_report.yml) with your device, Android / Wear OS version and language.
- 💡 **An idea for a quiz?** [Suggest it](https://github.com/giang17/blindchess-app/issues/new?template=feature_request.yml).
- 🧑‍💻 **Want to code?** Read [CONTRIBUTING.md](CONTRIBUTING.md).
- 🌍 **Speak another language?** Translations are welcome (see [CONTRIBUTING.md](CONTRIBUTING.md#translations)).
- ❤️ **Like it?** Star the repo or [sponsor](https://github.com/sponsors/giang17) the work.

## Requirements

- Watch: Wear OS 6 or later (tested on a Pixel Watch 5).
- Phone: Android 16 or later.
- The watch app and the phone app work on their own; installed on both, they share the high scores.

## Install from a release

Download the APKs from the [latest release](https://github.com/giang17/blindchess-app/releases/latest):

| File | Install on |
|---|---|
| `blindchess-<version>-phone.apk` | phone |
| `blindchess-<version>-watch.apk` | watch |

**Phone:** open the APK on the phone and allow the installation, or use
`adb install -r blindchess-<version>-phone.apk`. To get updates automatically, add this
repository to [Obtainium](https://github.com/ImranR98/Obtainium).

**Watch:** Wear OS has no installer for APK files. Install the watch app with `adb` over Wi-Fi as
described in [Install your own build](#install-your-own-build), or with an app on the phone that
installs APKs on a Wear OS watch.

Phone app and watch app must come from the **same source** (both from releases, or both built by
you): they need the same signature to share the high scores. To switch, uninstall both first.
Every release lists the SHA-256 of its signing certificate and can be verified with
`sha256sum -c` and `gh attestation verify`.

## Build

Needs JDK 25 (e.g. the one bundled with Android Studio) and the Android SDK (`local.properties`
with `sdk.dir`, written by Android Studio).

```bash
./gradlew :core:test assembleDebug
```

The first build downloads the German Vosk model (46 MB) into the Gradle home.

Release builds (`assembleRelease`) are shrunk with R8 and signed with one key for both apps. The
key stays outside the repository; its path and passwords come from the environment
(`BLINDCHESS_KEYSTORE`, `BLINDCHESS_KEYSTORE_PASSWORD`, `BLINDCHESS_KEY_ALIAS`,
`BLINDCHESS_KEY_PASSWORD`) or from `local.properties` (`blindchess.keystore`, …; see
`build.gradle.kts`). Without a key the release APKs stay unsigned. The demo screens and the
measuring tool are only in debug builds.

Releases are built on GitHub by `.github/workflows/release.yml` (run by hand), with the key from
the repository secrets.

## Install your own build

You need `adb` (Android SDK platform tools).

**Phone:** turn on developer options and USB debugging, connect the phone, then

```bash
adb install -r phone/build/outputs/apk/debug/phone-debug.apk
```

**Watch:** on the watch, turn on developer options (Settings → System → About, tap the build number
seven times), then Developer options → Wireless debugging. The watch and your computer must be in the
same Wi-Fi network. Pair once with the code shown on the watch ("Pair new device"), then connect:

```bash
adb pair <watch-ip>:<pairing-port>
adb connect <watch-ip>:<port>
adb -s <watch-ip>:<port> install -r app/build/outputs/apk/debug/app-debug.apk
```

The watch app is built for 32-bit ARM only (`armeabi-v7a`; a Pixel Watch 5 runs 32-bit apps only).
For an x86 emulator add `x86_64` to `abiFilters` in `app/build.gradle.kts`.

On first start, allow the microphone.

## Project layout

| Module | What |
|---|---|
| `core` | pure Kotlin, no Android: board, quiz rules, scoring, spoken texts, vocabulary and parsers, the speak → listen → evaluate flow as one coroutine per question, finding the start of an answer from sound levels |
| `voice` | Android: text-to-speech, speech recognition and audio focus behind the interfaces of `core` |
| `vosk` | Android: offline recognition with Vosk (German on the watch) |
| `shared` | Android, for both apps: the game (session, engines, stores), texts, font and style, what a screen shows |
| `app` | Wear OS app: layouts, activity, tile |
| `phone` | phone app: layouts and activity |
| `probe` | measuring tool for the speech engines, debug builds only |

## License

[GNU General Public License v3.0](LICENSE).

- Font **Antonio** by the Antonio Project Authors, SIL Open Font License 1.1 (`shared/OFL-Antonio.txt`).
- Drawings of the chess pieces (`shared/src/main/res/drawable/piece_*.xml`) by Cburnett
  (Wikimedia Commons, 2006), used under the BSD licence (`shared/LICENSE-chess-pieces.txt`).
- Vosk speech model `vosk-model-small-de-0.15` by Alpha Cephei, Apache License 2.0 (downloaded at
  build time, not part of the repository).
