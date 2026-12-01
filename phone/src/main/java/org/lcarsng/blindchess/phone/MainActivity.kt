package org.lcarsng.blindchess.phone

import android.Manifest
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.lcarsng.blindchess.core.SquareColor
import org.lcarsng.blindchess.core.quiz.Outcome
import org.lcarsng.blindchess.core.quiz.PositionQuiz
import org.lcarsng.blindchess.core.quiz.QuizSession
import org.lcarsng.blindchess.core.quiz.SessionResult
import org.lcarsng.blindchess.core.quiz.Stage
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.phone.ui.LocalQuizColors
import org.lcarsng.blindchess.phone.ui.Phase
import org.lcarsng.blindchess.phone.ui.QuizActions
import org.lcarsng.blindchess.phone.ui.QuizColors
import org.lcarsng.blindchess.phone.ui.QuizScreen
import org.lcarsng.blindchess.phone.ui.QuizView
import org.lcarsng.blindchess.phone.ui.StartActions
import org.lcarsng.blindchess.phone.ui.StartScreen
import org.lcarsng.blindchess.phone.ui.StartView
import org.lcarsng.blindchess.phone.ui.Tone

/**
 * The phone app: a start screen (highscore, settings, start) and the quiz screen. The game
 * itself lives in [Game]; this activity shows it and passes the buttons on.
 */
class MainActivity : ComponentActivity() {

    private val game get() = (application as BlindChessApp).game
    private var settings = Settings()

    private val askForMicrophone =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) game.problem = getString(R.string.microphone_needed)
            game.play(settings.languageFor(), listen = granted)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Design comparisons and screenshots (debug builds): --es demo ask|wrong|start|paused shows a
        // screen with made-up content, without sound; also while the phone is locked.
        val demo = intent.getStringExtra("demo")
        if (demo != null && applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            setContent { Themed { DemoScreen(demo) } }
            return
        }
        lifecycleScope.launch {
            game.settings.settings.collect {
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
            game.play(settings.languageFor(), listen)
        } else {
            askForMicrophone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    @Composable
    private fun App() {
        val session = game.session
        val highscore by game.highscores.best.collectAsState(0)
        val chosen by game.settings.settings.collectAsState(Settings())

        // The screen stays on during a game: a sleeping phone would stop it.
        DisposableEffect(game.playing) {
            if (game.playing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }

        if (session != null && game.playing) {
            val quiz by session.state.collectAsState()
            val stage by session.stage.collectAsState()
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
            val quiz = session?.state?.collectAsState()?.value
            StartScreen(
                StartView(
                    highscore = highscore,
                    lastGame = lastGame(quiz, game.result),
                    lastGameTone = if (game.result?.newHighscore == true) Tone.GOOD else Tone.NEUTRAL,
                    resumable = quiz != null && !quiz.isFinished,
                    language = chosen.language,
                    listen = chosen.listen,
                    problem = game.problem?.let { stringResource(R.string.voice_error, it) },
                ),
                StartActions(
                    play = ::play,
                    newGame = game::newGame,
                    language = { lifecycleScope.launch { game.settings.setLanguage(it) } },
                    listen = { lifecycleScope.launch { game.settings.setListen(it) } },
                ),
            )
        }
    }
}

@Composable
private fun Themed(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalQuizColors provides QuizColors.of(LocalContext.current), content = content)
}

/** One line about the paused or finished game for the start screen. */
@Composable
private fun lastGame(quiz: PositionQuiz?, result: SessionResult?): String? = when {
    quiz == null -> null
    !quiz.isFinished -> stringResource(R.string.paused_at, quiz.points)
    result?.newHighscore == true -> stringResource(R.string.new_highscore)
    quiz.endedByMistakes -> stringResource(R.string.game_over_with, quiz.score)
    quiz.timeBonus > 0 -> stringResource(R.string.finished_bonus, quiz.score, quiz.timeBonus)
    else -> stringResource(R.string.finished_with, quiz.score)
}

/** The quiz screen for the state of the session. */
@Composable
private fun quizView(quiz: PositionQuiz, stage: Stage, listening: Boolean): QuizView {
    val verdict = quiz.lastVerdict
    // During the feedback the square that was answered stays on screen, not the next one.
    val square = when (stage) {
        is Stage.Asking -> stage.square
        is Stage.Listening -> stage.square
        Stage.Feedback, Stage.Closing -> verdict?.square
        Stage.Idle -> quiz.currentSquare
    } ?: quiz.currentSquare ?: verdict?.square
    val index = quiz.squares.indexOf(square).coerceAtLeast(0)

    var message = stringResource(R.string.asking)
    var tone = Tone.NEUTRAL
    var phase = Phase.SPEAKING
    when (stage) {
        is Stage.Listening -> {
            phase = Phase.LISTENING
            message = stringResource(if (listening) R.string.listening else R.string.answer_now)
        }
        Stage.Feedback, Stage.Closing -> if (verdict != null) {
            phase = if (stage == Stage.Closing) Phase.FINISHED else Phase.FEEDBACK
            val colour = stringResource(if (verdict.square.color == SquareColor.WHITE) R.string.white else R.string.black)
            when (verdict.outcome) {
                Outcome.CORRECT -> {
                    message = stringResource(R.string.correct)
                    tone = Tone.GOOD
                }
                Outcome.WRONG -> {
                    message = stringResource(R.string.wrong_is, verdict.square.toString(), colour)
                    tone = Tone.BAD
                }
                Outcome.NOT_UNDERSTOOD -> message = stringResource(R.string.not_understood)
                Outcome.NO_ANSWER -> message = stringResource(R.string.no_answer)
                Outcome.SKIPPED -> message = stringResource(R.string.skipped_is, verdict.square.toString(), colour)
            }
        }
        else -> Unit
    }
    return QuizView(
        square = square?.toString() ?: "–",
        round = index / quiz.rules.squaresPerRound + 1,
        rounds = quiz.rules.rounds,
        points = quiz.points,
        mistakes = quiz.mistakes,
        maxMistakes = quiz.rules.maxMistakes,
        phase = phase,
        message = message,
        tone = tone,
        listenLeft = listenLeft(stage, listening),
    )
}

/** Share of the listening time that is left; runs down frame by frame while listening. */
@Composable
private fun listenLeft(stage: Stage, listening: Boolean): Float {
    if (stage !is Stage.Listening || !listening) return 1f
    var now by remember(stage) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(stage) {
        while (true) withFrameMillis { now = SystemClock.elapsedRealtime() }
    }
    val total = stage.timeout.inWholeMilliseconds.toFloat()
    return (1f - (now - stage.sinceMillis) / total).coerceIn(0f, 1f)
}

/** A screen with made-up content, for screenshots. */
@Composable
private fun DemoScreen(demo: String) {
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
        "start" -> StartScreen(StartView(highscore = 105, lastGame = stringResource(R.string.finished_bonus, 95, 20)))
        "paused" -> StartScreen(StartView(highscore = 105, lastGame = stringResource(R.string.paused_at, 25), resumable = true))
        else -> QuizScreen(quiz)
    }
}
