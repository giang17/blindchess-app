package org.lcarsng.blindchess.phone

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import org.lcarsng.blindchess.core.quiz.QuizKind
import org.lcarsng.blindchess.core.quiz.ReachPiece
import org.lcarsng.blindchess.core.quiz.ReachSession
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.phone.ui.ReachScreen
import org.lcarsng.blindchess.phone.ui.MemoryScreen
import org.lcarsng.blindchess.phone.ui.MovesScreen
import org.lcarsng.blindchess.phone.ui.Paused
import org.lcarsng.blindchess.phone.ui.QuizScreen
import org.lcarsng.blindchess.phone.ui.StartScreen
import org.lcarsng.blindchess.shared.DemoCaptions
import org.lcarsng.blindchess.shared.EndView
import org.lcarsng.blindchess.shared.Game
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.MemoryActions
import org.lcarsng.blindchess.shared.MemoryDemo
import org.lcarsng.blindchess.shared.memoryView
import org.lcarsng.blindchess.shared.MovesActions
import org.lcarsng.blindchess.shared.MovesDemo
import org.lcarsng.blindchess.shared.movesView
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.shared.Phase
import org.lcarsng.blindchess.shared.QuizActions
import org.lcarsng.blindchess.shared.QuizColors
import org.lcarsng.blindchess.shared.QuizEntry
import org.lcarsng.blindchess.shared.ReachActions
import org.lcarsng.blindchess.shared.ReachView
import org.lcarsng.blindchess.shared.reachView
import org.lcarsng.blindchess.shared.QuizView
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.Settings
import org.lcarsng.blindchess.shared.StartPage
import org.lcarsng.blindchess.shared.StartPageActions
import org.lcarsng.blindchess.shared.Tone
import org.lcarsng.blindchess.shared.quizView
import org.lcarsng.blindchess.shared.startPage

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
            val problem = if (granted) null else getString(R.string.microphone_needed)
            game.play(waitingToPlay, settings.languageFor(), listen = granted, problem = problem)
        }

    /** The quiz to start once the microphone is allowed. */
    private var waitingToPlay = QuizKind.POSITION

    /**
     * The demo screen asked for with `--es demo`; null when the task comes back from the recent
     * apps: they keep the start intent, so after a force stop (no [onStop]) the made-up screen
     * came back instead of the app (watch, 04.12.2026).
     */
    private val demoAsked: String?
        get() = intent.getStringExtra("demo")?.takeIf { intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0 }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Design comparisons and screenshots (debug builds): --es demo ask|wrong|ready|paused|end|best|over|
        // knight|knight-wrong|knight-ready|paused-quiz|paused-knight|bishop|bishop-review|bishop-ready|
        // memory|memory-5|memory-ask|memory-wrong|memory-ready|paused-memory|
        // moves|moves-ask|moves-done|moves-ready|paused-moves shows a screen with made-up content,
        // without sound; also while the phone is locked.
        val demo = demoAsked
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
        // Turning the phone stops the activity too; the game goes on in the new one.
        if (!isChangingConfigurations) game.pause()
        // A demo screen must not stay behind: opened again from the launcher, the task would
        // show the made-up screen instead of the app (seen on the watch 02.12.2026).
        if (demoAsked != null) finishAndRemoveTask()
        super.onStop()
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
        val active by game.active.collectAsState()
        val playing by game.playing.collectAsState()
        val chosen by game.settings.settings.collectAsState(Settings())

        // The screen stays on during a game: a sleeping phone would stop it.
        DisposableEffect(playing) {
            if (playing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }

        val position = game.position.session.collectAsState().value
        val knight = game.knight.session.collectAsState().value
        val bishop = game.bishop.session.collectAsState().value
        val memory = game.memory.session.collectAsState().value
        val moves = game.moves.session.collectAsState().value
        val problem by game.problem.collectAsState()

        // The quiz whose screen is shown: the one playing, and once it is paused (by the button
        // or by leaving the app) still the same, with "resume" in the middle, until "selection"
        // or back (user 02.12.2026). A problem with speech is shown on the start page.
        var shown by rememberSaveable { mutableStateOf<QuizKind?>(null) }
        LaunchedEffect(active) { if (active != null) shown = active }
        val pausedKind = shown?.takeIf { active == null && problem == null && game.slot(it).resumable }
        BackHandler(enabled = pausedKind != null) { shown = null }
        fun paused(points: Int) = pausedKind?.let { kind -> Paused(points, resume = { play(kind) }, leave = { shown = null }) }

        when (active ?: pausedKind) {
            QuizKind.POSITION if position != null -> {
                val quiz by position.state.collectAsState()
                val stage by position.stage.collectAsState()
                val caption by position.caption.collectAsState()
                QuizScreen(
                    quizView(quiz, stage, caption),
                    QuizActions(
                        white = { game.press(Command.WHITE) },
                        black = { game.press(Command.BLACK) },
                        repeat = { game.press(Command.REPEAT) },
                        skip = { game.press(Command.SKIP) },
                        pause = game::pause,
                    ),
                    paused(quiz.points),
                )
            }
            QuizKind.KNIGHT if knight != null -> ReachGame(game, knight) { paused(it) }
            QuizKind.BISHOP if bishop != null -> ReachGame(game, bishop) { paused(it) }
            QuizKind.MEMORY if memory != null -> {
                val quiz by memory.state.collectAsState()
                val stage by memory.stage.collectAsState()
                val caption by memory.caption.collectAsState()
                MemoryScreen(
                    memoryView(quiz, stage, caption),
                    MemoryActions(
                        tap = game::tap,
                        repeat = { game.press(Command.REPEAT) },
                        skip = { game.press(Command.SKIP) },
                        pause = game::pause,
                    ),
                    paused(quiz.points),
                )
            }
            QuizKind.MOVES if moves != null -> {
                val quiz by moves.state.collectAsState()
                val stage by moves.stage.collectAsState()
                val caption by moves.caption.collectAsState()
                MovesScreen(
                    movesView(quiz, stage, caption),
                    MovesActions(
                        tap = game::tap,
                        repeat = { game.press(Command.REPEAT) },
                        skip = { game.press(Command.SKIP) },
                        pause = game::pause,
                    ),
                    paused(quiz.points),
                )
            }
            else -> StartScreen(
                startPage(game, chosen.listen),
                StartPageActions(
                    play = ::play,
                    newGame = game::newGame,
                    listen = { lifecycleScope.launch { game.settings.setListen(it) } },
                ),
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
    val colour = QuizEntry(QuizKind.POSITION, stringResource(R.string.quiz_square_colour), 105)
    val knight = QuizEntry(QuizKind.KNIGHT, stringResource(R.string.quiz_knight), 0)
    val bishopEntry = QuizEntry(QuizKind.BISHOP, stringResource(R.string.quiz_bishop), 0)
    val memoryEntry = QuizEntry(QuizKind.MEMORY, stringResource(R.string.quiz_memory), 0)
    val movesEntry = QuizEntry(QuizKind.MOVES, stringResource(R.string.quiz_moves), 0)
    val ends = mapOf(
        "end" to EndView(95, 20, 8, 1, 3, newHighscore = false, gameOver = false),
        "best" to EndView(120, 30, 9, 0, 3, newHighscore = true, gameOver = false),
        "over" to EndView(25, 0, 4, 3, 3, newHighscore = false, gameOver = true),
    )
    ends[demo]?.let { end ->
        StartScreen(StartPage(listOf(colour.copy(highscore = if (end.newHighscore) 120 else 105, end = end), knight, memoryEntry)))
        return
    }
    val said = DemoCaptions()
    val square = QuizView(
        square = "e4", round = 2, rounds = 3, points = 25, mistakes = 1, maxMistakes = 3,
        phase = Phase.LISTENING, listenLeft = 0.62f,
        caption = said.ask,
    )
    val knightView = ReachView(
        piece = ReachPiece.KNIGHT, square = "e4", round = 2, rounds = 3, points = 45, mistakes = 1, maxMistakes = 3,
        found = listOf("c3", "d6", "f2"), wrong = emptyList(),
        phase = Phase.LISTENING, tone = Tone.GOOD, timeLeft = 0.62f,
        caption = said.knight,
    )
    // The bishop on c1 reaches a3, b2, d2, e3, f4, g5 and h6.
    val bishopView = knightView.copy(
        piece = ReachPiece.BISHOP, square = "c1", found = listOf("b2", "d2", "e3"), caption = said.bishop,
    )
    when (demo) {
        "wrong" -> QuizScreen(
            square.copy(
                points = 20, mistakes = 2, phase = Phase.FEEDBACK, tone = Tone.BAD, listenLeft = 1f,
                caption = said.wrong,
            ),
        )
        "ready" -> StartScreen(StartPage(listOf(colour, knight, memoryEntry)))
        "memory-ready" -> StartScreen(StartPage(listOf(memoryEntry, colour, knight)))
        "memory" -> MemoryScreen(
            MemoryDemo.showing(3).copy(caption = said.memoryShown(3)),
        )
        "memory-5" -> MemoryScreen(MemoryDemo.showing(5).copy(caption = said.memoryShown(5)))
        "memory-ask" -> MemoryScreen(
            MemoryDemo.asking().copy(caption = said.memoryAsk),
        )
        "memory-wrong" -> MemoryScreen(
            MemoryDemo.asking().copy(
                pieces = listOf(MemoryDemo.pieces[1]), answer = MemoryDemo.pieces[1].square, wrong = Square.parse("d7"),
                phase = Phase.FEEDBACK, tone = Tone.BAD, timeLeft = 1f, mistakes = 2, points = 20,
                caption = said.memoryWrong,
            ),
        )
        "paused-memory" -> MemoryScreen(MemoryDemo.asking().copy(phase = Phase.SPEAKING, timeLeft = 1f), paused = Paused(25))
        "moves-ready" -> StartScreen(StartPage(listOf(movesEntry, colour, knight, memoryEntry)))
        "moves" -> MovesScreen(MovesDemo.showing(4).copy(caption = said.movesShown(4)))
        "moves-ask" -> MovesScreen(MovesDemo.asking().copy(caption = said.movesAsk))
        "moves-done" -> MovesScreen(MovesDemo.done().copy(caption = said.movesDone))
        "paused-moves" -> MovesScreen(MovesDemo.asking().copy(phase = Phase.SPEAKING, timeLeft = 1f), paused = Paused(75))
        "paused" -> StartScreen(StartPage(listOf(colour.copy(note = stringResource(R.string.paused_at, 25), resumable = true), knight, memoryEntry)))
        "knight-ready" -> StartScreen(StartPage(listOf(knight, colour, memoryEntry)))
        "knight" -> ReachScreen(knightView)
        "paused-quiz" -> QuizScreen(square.copy(phase = Phase.SPEAKING, listenLeft = 1f), paused = Paused(25))
        "paused-knight" -> ReachScreen(
            knightView.copy(phase = Phase.SPEAKING, tone = Tone.NEUTRAL, timeLeft = 1f),
            paused = Paused(45),
        )
        "knight-wrong" -> ReachScreen(
            knightView.copy(points = 42, mistakes = 2, wrong = listOf("b1"), phase = Phase.FEEDBACK, tone = Tone.BAD,
                timeLeft = 1f,
                caption = said.knightWrong),
        )
        "bishop-ready" -> StartScreen(StartPage(listOf(bishopEntry, colour, knight, memoryEntry, movesEntry)))
        "bishop" -> ReachScreen(bishopView)
        "bishop-review" -> ReachScreen(
            bishopView.copy(
                points = 135, found = listOf("b2", "d2", "e3", "f4", "g5", "h6"), rest = listOf("a3"),
                phase = Phase.FEEDBACK, timeLeft = 0.6f, caption = said.bishopDone, looking = true,
            ),
        )
        else -> QuizScreen(square)
    }
}

/** The knight or bishop quiz of [session], with "resume" in the middle while [paused] gives one. */
@Composable
private fun ReachGame(game: Game, session: ReachSession, paused: (points: Int) -> Paused?) {
    val quiz by session.state.collectAsState()
    val stage by session.stage.collectAsState()
    val caption by session.caption.collectAsState()
    ReachScreen(
        reachView(quiz, stage, caption),
        ReachActions(
            tap = game::tap,
            repeat = { game.press(Command.REPEAT) },
            skip = { game.press(Command.SKIP) },
            pause = game::pause,
        ),
        paused(quiz.points),
    )
}
