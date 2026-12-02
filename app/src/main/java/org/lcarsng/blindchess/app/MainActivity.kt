package org.lcarsng.blindchess.app

import android.Manifest
import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.lcarsng.blindchess.app.tile.QuizTile
import org.lcarsng.blindchess.core.quiz.Highscores
import org.lcarsng.blindchess.core.quiz.QuizKind
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.shared.Game
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.Phase
import org.lcarsng.blindchess.shared.QuizActions
import org.lcarsng.blindchess.shared.QuizColors
import org.lcarsng.blindchess.shared.QuizView
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.Settings
import org.lcarsng.blindchess.shared.StartActions
import org.lcarsng.blindchess.shared.StartView
import org.lcarsng.blindchess.shared.LastQuizStore
import org.lcarsng.blindchess.shared.StoredHighscores
import org.lcarsng.blindchess.shared.Tone
import org.lcarsng.blindchess.shared.lastGame
import org.lcarsng.blindchess.vosk.VOSK_MODEL_DE
import org.lcarsng.blindchess.vosk.VoskListener
import org.lcarsng.blindchess.vosk.VoskModel
import org.lcarsng.blindchess.shared.quizView

/** Everything is wired by hand here; the app object lives as long as the process. */
class BlindChessWatchApp : Application() {
    // German on the watch with Vosk: the system recognizer has no offline German here and
    // online it was slower (measured 02.12.2026, issue 6). English stays with the system (offline).
    val game by lazy {
        Game(this) { trace ->
            mapOf(Language.GERMAN to VoskListener(mapOf(Language.GERMAN to VoskModel.fromAssets(this, VOSK_MODEL_DE)), trace = trace))
        }
    }

    override fun onCreate() {
        super.onCreate()
        // The tile shows the last played quiz and its highscore: draw it again when either
        // changes (a highscore also from the phone).
        MainScope().launch {
            combine(StoredHighscores(this@BlindChessWatchApp).all, LastQuizStore(this@BlindChessWatchApp).quiz, ::Pair)
                .distinctUntilChanged().drop(1).collect {
                    QuizTile.requestUpdate(this@BlindChessWatchApp)
                }
        }
    }
}

/**
 * The watch app: a start screen and the quiz screen on the same game as the phone app
 * ([Game]). The back gesture pauses a game and leaves the settings page.
 */
class MainActivity : ComponentActivity() {

    companion object {
        /** Start (or resume) the quiz with this [QuizKind.id] right away (from the tile). */
        const val EXTRA_QUIZ = "quiz"
    }

    private val game get() = (application as BlindChessWatchApp).game
    private var settings = Settings()
    private var waitingToPlay = QuizKind.POSITION
    private var wifi: ConnectivityManager.NetworkCallback? = null

    private val askForMicrophone =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) game.problem.value = getString(R.string.microphone_needed)
            game.play(waitingToPlay, settings.languageFor(), listen = granted)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Screenshots (debug builds): --es demo ask|wrong|ready|start|paused|settings shows a screen with made-up
        // content, without sound. They need adb, and adb to a watch needs Wi-Fi and a screen
        // that stays on.
        val demo = intent.getStringExtra("demo")
        if (demo != null && applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            setTurnScreenOn(true)
            holdWifi()
            setContent { Themed { DemoScreen(demo) } }
            return
        }
        lifecycleScope.launch {
            // Only on a change of the settings, not on every write to the store (highscore).
            game.settings.settings.distinctUntilChanged().collect {
                settings = it
                // The voice needs 6 to 9 s to load on a watch: start as soon as the app opens.
                game.warmUp(it.languageFor())
            }
        }
        setContent { Themed { App() } }
        // From the tile: start (or resume) its quiz at once.
        if (savedInstanceState == null) QuizKind.of(intent.getStringExtra(EXTRA_QUIZ))?.let(::play)
    }

    override fun onStop() {
        game.pause()
        super.onStop()
    }

    override fun onDestroy() {
        wifi?.let { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it) }
        super.onDestroy()
    }

    private fun play(kind: QuizKind) {
        val listen = settings.listen
        if (!listen || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            game.play(kind, settings.languageFor(), listen)
        } else {
            waitingToPlay = kind
            askForMicrophone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    @Composable
    private fun App() {
        // Only the square colour quiz has screens so far; the knight quiz follows.
        val session by game.position.session.collectAsState()
        val active by game.active.collectAsState()
        val playing by game.playing.collectAsState()
        val result by game.position.result.collectAsState()
        val problem by game.problem.collectAsState()
        val highscores by game.highscores.all.collectAsState(Highscores.NONE)
        val highscore = highscores[QuizKind.POSITION]
        val chosen by game.settings.settings.collectAsState(Settings())

        // A sleeping watch stalls speaking and listening (measured 01.12.2026): stay awake
        // during a game.
        DisposableEffect(playing) {
            if (playing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
        BackHandler(enabled = playing, onBack = game::pause)
        var settingsOpen by remember { mutableStateOf(false) }
        BackHandler(enabled = settingsOpen && !playing) { settingsOpen = false }

        val current = session
        if (current != null && active == QuizKind.POSITION) {
            val quiz by current.state.collectAsState()
            val stage by current.stage.collectAsState()
            WatchQuiz(
                quizView(quiz, stage, chosen.listen),
                QuizActions(white = { game.press(Command.WHITE) }, black = { game.press(Command.BLACK) }),
            )
        } else {
            val quiz = current?.state?.collectAsState()?.value
            val view = StartView(
                highscore = highscore,
                lastGame = lastGame(quiz, result),
                lastGameTone = if (result?.newHighscore == true) Tone.GOOD else Tone.NEUTRAL,
                resumable = quiz != null && !quiz.isFinished,
                listen = chosen.listen,
                problem = problem?.let { stringResource(R.string.voice_error, it) },
            )
            val actions = StartActions(
                play = { play(QuizKind.POSITION) },
                newGame = { game.newGame(QuizKind.POSITION) },
                listen = { lifecycleScope.launch { game.settings.setListen(it) } },
            )
            if (settingsOpen) WatchSettings(view, actions) else WatchStart(view, actions) { settingsOpen = true }
        }
    }

    private fun holdWifi() {
        val callback = object : ConnectivityManager.NetworkCallback() {}
        try {
            val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
            getSystemService(ConnectivityManager::class.java).requestNetwork(request, callback)
            wifi = callback
        } catch (e: SecurityException) {
            // Without the permission of the debug build: no Wi-Fi hold, nothing else changes.
        }
    }
}

/** The colours of the apps on a black ground, as watches have it; a watch reports "light". */
@Composable
private fun Themed(content: @Composable () -> Unit) {
    val colors = QuizColors.of(LocalContext.current, dark = true).copy(outer = Color.Black, card = Color(0xFF101010))
    CompositionLocalProvider(LocalQuizColors provides colors, content = content)
}

/** A screen with made-up content, for screenshots. */
@Composable
private fun DemoScreen(demo: String) {
    if (demo.startsWith("knight-")) return WatchKnightDemoScreen(demo.removePrefix("knight-"))
    if (demo.startsWith("select-")) {
        WatchSelectDemo(demo.removePrefix("select-"))
        return
    }
    val quiz = QuizView(
        square = "e4", round = 2, rounds = 3, points = 25, mistakes = 1, maxMistakes = 3,
        phase = Phase.LISTENING, message = stringResource(R.string.listening), listenLeft = 0.62f,
    )
    when (demo) {
        "wrong" -> WatchQuiz(
            quiz.copy(
                points = 20, mistakes = 2, phase = Phase.FEEDBACK, tone = Tone.BAD, listenLeft = 1f,
                message = stringResource(R.string.wrong_is, "e4", stringResource(R.string.white)),
            ),
        )
        "ready" -> WatchStart(StartView(highscore = 105))
        "settings" -> WatchSettings(StartView(highscore = 105))
        "start" -> WatchStart(StartView(highscore = 105, lastGame = stringResource(R.string.finished_bonus, 95, 20)))
        "paused" -> WatchStart(StartView(highscore = 105, lastGame = stringResource(R.string.paused_at, 25), resumable = true))
        else -> WatchQuiz(quiz)
    }
}
