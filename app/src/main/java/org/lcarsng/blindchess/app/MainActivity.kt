package org.lcarsng.blindchess.app

import android.Manifest
import android.app.Application
import android.content.Intent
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.withStarted
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.lcarsng.blindchess.app.tile.QuizTile
import org.lcarsng.blindchess.core.Piece
import org.lcarsng.blindchess.core.PieceColor
import org.lcarsng.blindchess.core.PieceKind
import org.lcarsng.blindchess.core.quiz.Highscores
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.quiz.QuizKind
import org.lcarsng.blindchess.core.quiz.ReachPiece
import org.lcarsng.blindchess.core.quiz.ReachSession
import org.lcarsng.blindchess.core.speech.Command
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.shared.DemoCaptions
import org.lcarsng.blindchess.shared.Game
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.Phase
import org.lcarsng.blindchess.shared.QuizActions
import org.lcarsng.blindchess.shared.QuizColors
import org.lcarsng.blindchess.shared.QuizView
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.Settings
import org.lcarsng.blindchess.shared.LastQuizStore
import org.lcarsng.blindchess.shared.StoredHighscores
import org.lcarsng.blindchess.shared.Tone
import org.lcarsng.blindchess.vosk.VOSK_MODEL_DE
import org.lcarsng.blindchess.vosk.VoskListener
import org.lcarsng.blindchess.vosk.VoskModel
import org.lcarsng.blindchess.shared.quizView
import org.lcarsng.blindchess.shared.QuizEntry
import org.lcarsng.blindchess.shared.ReachActions
import org.lcarsng.blindchess.shared.ReachView
import org.lcarsng.blindchess.shared.reachView
import org.lcarsng.blindchess.shared.StartPage
import org.lcarsng.blindchess.shared.StartPageActions
import org.lcarsng.blindchess.shared.MemoryActions
import org.lcarsng.blindchess.shared.MemoryDemo
import org.lcarsng.blindchess.shared.memoryView
import org.lcarsng.blindchess.shared.MovesActions
import org.lcarsng.blindchess.shared.MovesDemo
import org.lcarsng.blindchess.shared.movesView
import org.lcarsng.blindchess.shared.startPage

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
            val problem = if (granted) null else getString(R.string.microphone_needed)
            game.play(waitingToPlay, settings.languageFor(), listen = granted, problem = problem)
        }

    /**
     * The demo screen asked for with `--es demo`; null when the task comes back from the recent
     * apps: they keep the start intent, so after a force stop (no [onStop]) the made-up screen
     * came back instead of the app (watch, 04.12.2026).
     */
    private val demoAsked: String?
        get() = intent.getStringExtra("demo")?.takeIf { intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0 }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Screenshots (debug builds): --es demo ask|speak|wrong|ready|start|paused|settings|knight|knight-speak|knight-wrong|memory-ask|memory-speak|memory-wrong|memory-ready|paused-memory|memory-3 (1..5 pieces)|memory-black|memory-ask-king|memory-ask-rook|
        // moves|moves-memorize|moves-ask|moves-speak|moves-done|moves-review|moves-over|moves-ready|paused-moves|
        // bishop|bishop-review|bishop-ready|paused-quiz|paused-knight shows a screen with made-up
        // content, without sound. They need adb, and adb to a watch needs Wi-Fi and a screen
        // that stays on.
        val demo = demoAsked
        if (demo != null && applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            setTurnScreenOn(true)
            holdWifi()
            // --es taps 1: the knight and memory quizzes answered by taps (a game by buttons only);
            // --es step N: file N already picked.
            val byTaps = intent.getStringExtra("taps") != null
            val step = intent.getStringExtra("step")?.toIntOrNull()
            setContent { Themed { CompositionLocalProvider(LocalHighscore provides 120) { DemoScreen(demo, byTaps, step) } } }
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
        // From the tile: start (or resume) its quiz at once, but only once the stored settings are
        // read: before that "buttons only" was ignored, and the watch spoke and listened. Not in
        // the background either, if the app is left while they are read.
        if (savedInstanceState == null) QuizKind.of(intent.getStringExtra(EXTRA_QUIZ))?.let { kind ->
            lifecycleScope.launch {
                settings = game.settings.settings.first()
                withStarted { play(kind) }
            }
        }
    }

    override fun onStop() {
        game.pause()
        // A demo screen must not stay behind: opened again from the launcher, the task would
        // show the made-up screen instead of the app (seen on the watch 02.12.2026).
        if (demoAsked != null) finishAndRemoveTask()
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
        val active by game.active.collectAsState()
        val playing by game.playing.collectAsState()
        val chosen by game.settings.settings.collectAsState(Settings())
        val byVoice by game.byVoice.collectAsState()

        // A sleeping watch stalls speaking and listening (measured 01.12.2026): stay awake
        // during a game.
        DisposableEffect(playing) {
            if (playing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
        var settingsOpen by remember { mutableStateOf(false) }
        BackHandler(enabled = settingsOpen && !playing) { settingsOpen = false }

        val position = game.position.session.collectAsState().value
        val knight = game.knight.session.collectAsState().value
        val bishop = game.bishop.session.collectAsState().value
        val memory = game.memory.session.collectAsState().value
        val moves = game.moves.session.collectAsState().value
        val problem by game.problem.collectAsState()

        // The quiz whose screen is shown: the one playing, and once it is paused (a tap on the
        // middle, back, or leaving the app) still the same, with "resume" in the middle, until
        // "selection" or back again (user 02.12.2026). A problem with speech shows on the start.
        var shown by rememberSaveable { mutableStateOf<QuizKind?>(null) }
        LaunchedEffect(active) { if (active != null) shown = active }
        val pausedKind = shown?.takeIf { active == null && problem == null && game.slot(it).resumable }
        BackHandler(enabled = playing, onBack = game::pause)
        BackHandler(enabled = pausedKind != null) { shown = null }
        fun paused(points: Int) = pausedKind?.let { kind ->
            WatchPaused(
                points,
                resume = { play(kind) },
                newGame = {
                    game.newGame(kind)
                    play(kind)
                },
                leave = { shown = null },
            )
        }

        val highscores by game.highscores.all.collectAsState(null)
        CompositionLocalProvider(LocalHighscore provides (active ?: pausedKind)?.let { highscores?.get(it) }) {
        when {
            (active ?: pausedKind) == QuizKind.POSITION && position != null -> {
                val quiz by position.state.collectAsState()
                val stage by position.stage.collectAsState()
                val caption by position.caption.collectAsState()
                WatchQuiz(
                    quizView(quiz, stage, caption),
                    QuizActions(white = { game.press(Command.WHITE) }, black = { game.press(Command.BLACK) }, pause = game::pause),
                    paused(quiz.points),
                )
            }
            (active ?: pausedKind) == QuizKind.KNIGHT && knight != null -> ReachGame(game, knight, !byVoice) { paused(it) }
            (active ?: pausedKind) == QuizKind.BISHOP && bishop != null -> ReachGame(game, bishop, !byVoice) { paused(it) }
            (active ?: pausedKind) == QuizKind.MEMORY && memory != null -> {
                val quiz by memory.state.collectAsState()
                val stage by memory.stage.collectAsState()
                val caption by memory.caption.collectAsState()
                WatchMemory(
                    memoryView(quiz, stage, caption),
                    MemoryActions(tap = game::tap, repeat = { game.press(Command.REPEAT) }, skip = { game.press(Command.SKIP) }, pause = game::pause),
                    paused(quiz.points),
                    byTaps = !byVoice,
                )
            }
            (active ?: pausedKind) == QuizKind.MOVES && moves != null -> {
                val quiz by moves.state.collectAsState()
                val stage by moves.stage.collectAsState()
                val caption by moves.caption.collectAsState()
                WatchMoves(
                    movesView(quiz, stage, caption),
                    MovesActions(tap = game::tap, repeat = { game.press(Command.REPEAT) }, skip = { game.press(Command.SKIP) }, pause = game::pause),
                    paused(quiz.points),
                    byTaps = !byVoice,
                )
            }
            settingsOpen -> WatchSettings(chosen.listen) { lifecycleScope.launch { game.settings.setListen(it) } }
            else -> WatchStart(
                startPage(game, chosen.listen),
                StartPageActions(play = ::play, newGame = game::newGame),
            ) { settingsOpen = true }
        }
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
private fun DemoScreen(demo: String, byTaps: Boolean = false, step: Int? = null) {
    val colour = QuizEntry(QuizKind.POSITION, stringResource(R.string.quiz_square_colour), 105)
    val knight = QuizEntry(QuizKind.KNIGHT, stringResource(R.string.quiz_knight), 0)
    val bishopEntry = QuizEntry(QuizKind.BISHOP, stringResource(R.string.quiz_bishop), 0)
    val memoryEntry = QuizEntry(QuizKind.MEMORY, stringResource(R.string.quiz_memory), 0)
    val movesEntry = QuizEntry(QuizKind.MOVES, stringResource(R.string.quiz_moves), 0)
    val said = DemoCaptions()
    val quiz = QuizView(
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
        "wrong" -> WatchQuiz(
            quiz.copy(
                points = 20, mistakes = 2, phase = Phase.FEEDBACK, tone = Tone.BAD, listenLeft = 1f,
                caption = said.wrong,
            ),
        )
        "speak" -> WatchQuiz(quiz.copy(phase = Phase.SPEAKING, listenLeft = 1f))
        "ready" -> WatchStart(StartPage(listOf(colour, knight, memoryEntry)))
        "memory-ready" -> WatchStart(StartPage(listOf(memoryEntry, colour, knight)))
        "memory-ask" -> WatchMemory(MemoryDemo.asking().copy(caption = said.memoryAsk), byTaps = byTaps, firstStep = step)
        "memory-speak" -> WatchMemory(MemoryDemo.asking().copy(caption = said.memoryAsk, phase = Phase.SPEAKING, timeLeft = 1f))
        "memory-black" -> WatchMemory(MemoryDemo.blackPieces())
        "memory-ask-king", "memory-ask-rook" -> WatchMemory(
            MemoryDemo.asking(
                Piece(PieceColor.BLACK, if (demo.endsWith("king")) PieceKind.KING else PieceKind.ROOK),
            ),
        )
        "memory-wrong" -> WatchMemory(
            MemoryDemo.asking().copy(
                answer = MemoryDemo.pieces[1].square, tone = org.lcarsng.blindchess.shared.Tone.BAD, timeLeft = 1f,
                phase = Phase.FEEDBACK, mistakes = 2, points = 20, caption = said.memoryWrong,
                wrong = Square.parse("d7"),
            ),
            byTaps = byTaps,
        )
        "paused-memory" -> WatchMemory(MemoryDemo.asking(), paused = WatchPaused(25))
        "moves-ready" -> WatchStart(StartPage(listOf(movesEntry, colour, knight, memoryEntry)))
        "moves" -> WatchMoves(MovesDemo.showing(4).copy(caption = said.movesShown(4)))
        "moves-memorize" -> WatchMoves(MovesDemo.showing(4).copy(caption = said.movesShown(4), looking = true))
        "moves-ask" -> WatchMoves(MovesDemo.asking().copy(caption = said.movesAsk), byTaps = byTaps, firstStep = step)
        "moves-speak" -> WatchMoves(MovesDemo.asking().copy(caption = said.movesAsk, phase = Phase.SPEAKING, timeLeft = 1f))
        "moves-done" -> WatchMoves(MovesDemo.done().copy(caption = said.movesDone))
        "moves-review" -> WatchMoves(MovesDemo.done().copy(caption = said.movesDone, looking = true, timeLeft = 0.6f))
        "moves-over" -> WatchMoves(MovesDemo.done().copy(caption = said.movesOver, mistakes = 3, points = -9))
        "paused-moves" -> WatchMoves(MovesDemo.asking(), paused = WatchPaused(75))
        "settings" -> WatchSettings(true)
        "start" -> WatchStart(StartPage(listOf(colour.copy(note = stringResource(R.string.finished_bonus, 95, 20)), knight, memoryEntry)))
        "paused" -> WatchStart(StartPage(listOf(colour.copy(note = stringResource(R.string.paused_at, 25), resumable = true), knight, memoryEntry)))
        "knight" -> WatchReach(knightView, byTaps = byTaps, firstStep = step)
        "knight-speak" -> WatchReach(knightView.copy(phase = Phase.SPEAKING, tone = Tone.NEUTRAL, timeLeft = 1f))
        "paused-quiz" -> WatchQuiz(quiz.copy(phase = Phase.SPEAKING), paused = WatchPaused(25))
        "paused-knight" -> WatchReach(
            knightView.copy(phase = Phase.SPEAKING, tone = Tone.NEUTRAL),
            paused = WatchPaused(45),
        )
        "knight-wrong" -> WatchReach(
            knightView.copy(points = 42, mistakes = 2, wrong = listOf("b1"), phase = Phase.FEEDBACK, tone = Tone.BAD,
                timeLeft = 1f, caption = said.knightWrong),
            byTaps = byTaps,
        )
        "bishop-ready" -> WatchStart(StartPage(listOf(bishopEntry, colour, knight, memoryEntry, movesEntry)))
        "bishop" -> WatchReach(bishopView, byTaps = byTaps, firstStep = step)
        "bishop-review" -> WatchReach(
            bishopView.copy(
                points = 135, found = listOf("b2", "d2", "e3", "f4", "g5", "h6"), rest = listOf("a3"),
                phase = Phase.FEEDBACK, timeLeft = 0.6f, caption = said.bishopDone, looking = true,
            ),
        )
        else -> {
            // The memory quiz while a round is shown, with 1..5 pieces: memory-3, memory-5.
            val count = Regex("memory-([1-5])").matchEntire(demo)?.groupValues?.get(1)?.toInt()
            if (count != null) {
                WatchMemory(
                    MemoryDemo.showing(count)
                        .copy(caption = said.memoryShown(count)),
                )
            } else {
                WatchQuiz(quiz)
            }
        }
    }
}

/** The knight or bishop quiz of [session]; [byTaps]: answered by taps, without a voice. */
@Composable
private fun ReachGame(game: Game, session: ReachSession, byTaps: Boolean, paused: (points: Int) -> WatchPaused?) {
    val quiz by session.state.collectAsState()
    val stage by session.stage.collectAsState()
    val caption by session.caption.collectAsState()
    WatchReach(
        reachView(quiz, stage, caption),
        ReachActions(tap = game::tap, repeat = { game.press(Command.REPEAT) }, skip = { game.press(Command.SKIP) }, pause = game::pause),
        paused(quiz.points),
        byTaps = byTaps,
    )
}
