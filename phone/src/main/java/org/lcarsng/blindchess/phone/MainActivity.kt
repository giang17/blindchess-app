package org.lcarsng.blindchess.phone

import android.Manifest
import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.lcarsng.blindchess.core.quiz.Highscores
import org.lcarsng.blindchess.core.quiz.QuizKind
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.shared.Game
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.Settings
import org.lcarsng.blindchess.shared.lastGame
import org.lcarsng.blindchess.shared.quizView
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.Phase
import org.lcarsng.blindchess.shared.QuizActions
import org.lcarsng.blindchess.shared.QuizColors
import org.lcarsng.blindchess.phone.ui.QuizScreen
import org.lcarsng.blindchess.shared.QuizView
import org.lcarsng.blindchess.shared.StartActions
import org.lcarsng.blindchess.phone.ui.StartScreen
import org.lcarsng.blindchess.shared.EndView
import org.lcarsng.blindchess.shared.endView
import org.lcarsng.blindchess.phone.ui.SelectDemo
import org.lcarsng.blindchess.shared.StartView
import org.lcarsng.blindchess.shared.Tone

/** Everything is wired by hand here; the app object lives as long as the process. */
class BlindChessApp : Application() {
    val game by lazy { Game(this) }
}

/**
 * The phone app: a start screen (highscore, settings, start) and the quiz screen. The game
 * itself lives in [Game]; this activity shows it and passes the buttons on.
 */
class MainActivity : ComponentActivity() {

    private val game get() = (application as BlindChessApp).game
    private var settings = Settings()

    private val askForMicrophone =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) game.problem.value = getString(R.string.microphone_needed)
            game.play(QuizKind.POSITION, settings.languageFor(), listen = granted)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Design comparisons and screenshots (debug builds): --es demo ask|wrong|ready|paused|end|best|over shows a
        // screen with made-up content, without sound; also while the phone is locked.
        val demo = intent.getStringExtra("demo")
        if (demo != null && applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            // --es palette light|dark: that palette instead of the one of the system.
            val palette = intent.getStringExtra("palette")
            setContent { Themed(palette) { DemoScreen(demo) } }
            return
        }
        lifecycleScope.launch {
            // Only on a change of the settings, not on every write to the store (highscore).
            game.settings.settings.distinctUntilChanged().collect {
                settings = it
                game.warmUp(it.languageFor())
            }
        }
        setContent { Themed { App() } }
    }

    override fun onStop() {
        game.pause()
        super.onStop()
    }

    private fun play() {
        val listen = settings.listen
        if (!listen || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            game.play(QuizKind.POSITION, settings.languageFor(), listen)
        } else {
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

        // The screen stays on during a game: a sleeping phone would stop it.
        DisposableEffect(playing) {
            if (playing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }

        val current = session
        if (current != null && active == QuizKind.POSITION) {
            val quiz by current.state.collectAsState()
            val stage by current.stage.collectAsState()
            QuizScreen(
                quizView(quiz, stage, chosen.listen),
                QuizActions(
                    white = { game.press(Command.WHITE) },
                    black = { game.press(Command.BLACK) },
                    repeat = { game.press(Command.REPEAT) },
                    skip = { game.press(Command.SKIP) },
                    pause = game::pause,
                ),
            )
        } else {
            val quiz = current?.state?.collectAsState()?.value
            StartScreen(
                StartView(
                    highscore = highscore,
                    lastGame = lastGame(quiz, result),
                    lastGameTone = if (result?.newHighscore == true) Tone.GOOD else Tone.NEUTRAL,
                    resumable = quiz != null && !quiz.isFinished,
                    listen = chosen.listen,
                    problem = problem?.let { stringResource(R.string.voice_error, it) },
                ),
                StartActions(
                    play = ::play,
                    newGame = { game.newGame(QuizKind.POSITION) },
                    listen = { lifecycleScope.launch { game.settings.setListen(it) } },
                ),
                // After a game: its result on top, the large button starts the next one.
                end = endView(quiz, result),
            )
        }
    }
}

@Composable
private fun Themed(palette: String? = null, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors = QuizColors.of(context, dark = palette?.let { it == "dark" })
    // Bars: icons dark on a light palette (the demo can differ from the system), and no light
    // veil of the system behind the navigation bar, so the screen colour reaches the edge.
    val view = LocalView.current
    SideEffect {
        (context as? ComponentActivity)?.window?.let {
            it.isNavigationBarContrastEnforced = false
            WindowCompat.getInsetsController(it, view).apply {
                isAppearanceLightStatusBars = colors.light
                isAppearanceLightNavigationBars = colors.light
            }
        }
    }
    CompositionLocalProvider(LocalQuizColors provides colors, content = content)
}

/** A screen with made-up content, for screenshots. */
@Composable
private fun DemoScreen(demo: String) {
    if (demo.startsWith("knight-")) return org.lcarsng.blindchess.phone.ui.KnightDemoScreen(demo.removePrefix("knight-"))
    if (demo.startsWith("select-")) {
        SelectDemo(demo.removePrefix("select-"))
        return
    }
    val ends = mapOf(
        "end" to EndView(95, 20, 8, 1, 3, newHighscore = false, gameOver = false),
        "best" to EndView(120, 30, 9, 0, 3, newHighscore = true, gameOver = false),
        "over" to EndView(25, 0, 4, 3, 3, newHighscore = false, gameOver = true),
    )
    ends[demo]?.let { end ->
        StartScreen(StartView(highscore = if (end.newHighscore) 120 else 105), end = end)
        return
    }
    val quiz = QuizView(
        square = "e4", round = 2, rounds = 3, points = 25, mistakes = 1, maxMistakes = 3,
        phase = Phase.LISTENING, message = stringResource(R.string.listening), listenLeft = 0.62f,
    )
    when (demo) {
        "wrong" -> QuizScreen(
            quiz.copy(
                points = 20, mistakes = 2, phase = Phase.FEEDBACK, tone = Tone.BAD, listenLeft = 1f,
                message = stringResource(R.string.wrong_is, "e4", stringResource(R.string.white)),
            ),
        )
        "ready" -> StartScreen(StartView(highscore = 105))
        "paused" -> StartScreen(StartView(highscore = 105, lastGame = stringResource(R.string.paused_at, 25), resumable = true))
        else -> QuizScreen(quiz)
    }
}
