package org.lcarsng.blindchess.phone

import android.Manifest
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.lcarsng.blindchess.core.HighscoreStore
import org.lcarsng.blindchess.core.quiz.Outcome
import org.lcarsng.blindchess.core.quiz.PositionQuiz
import org.lcarsng.blindchess.core.quiz.QuizSession
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.phone.ui.LocalQuizColors
import org.lcarsng.blindchess.phone.ui.Phase
import org.lcarsng.blindchess.phone.ui.QuizColors
import org.lcarsng.blindchess.phone.ui.QuizScreenA
import org.lcarsng.blindchess.phone.ui.QuizScreenB
import org.lcarsng.blindchess.phone.ui.QuizScreenC
import org.lcarsng.blindchess.phone.ui.QuizView
import org.lcarsng.blindchess.phone.ui.Tone
import org.lcarsng.blindchess.voice.AndroidListener
import org.lcarsng.blindchess.voice.AudioFocus
import org.lcarsng.blindchess.voice.ElapsedRealtimeClock
import org.lcarsng.blindchess.voice.TtsSpeaker
import org.lcarsng.blindchess.voice.VoiceException
import java.util.Locale

/**
 * Test screen of phase 2: plays the position quiz by voice and shows the state. The real phone
 * interface (design, answer buttons, stored highscore, settings) follows in phase 3.
 *
 * The quiz runs as one coroutine. Pause and leaving the app cancel it; the state stays in the
 * session, and "resume" asks the current square again.
 */
class MainActivity : ComponentActivity() {

    private val language =
        if (Locale.getDefault().language == "de") Language.GERMAN else Language.ENGLISH

    private lateinit var speaker: TtsSpeaker
    private lateinit var listener: AndroidListener
    private lateinit var focus: AudioFocus
    private val highscores = MemoryHighscores()

    private var session by mutableStateOf<QuizSession?>(null)
    private var playing by mutableStateOf<Job?>(null)
    private var problem by mutableStateOf<String?>(null)
    private var highscore by mutableIntStateOf(0)

    private val askForMicrophone =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) play() else problem = getString(R.string.microphone_needed)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val trace = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        // Design comparisons (debug builds): --es demo ask|wrong --es variant A|B|C shows a layout
        // with made-up content, without sound.
        val demo = intent.getStringExtra("demo")
        if (trace && demo != null) {
            // Screenshots by adb also work while the phone is locked; nothing gets unlocked.
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            setContent { DemoScreen(demo, intent.getStringExtra("variant") ?: "A") }
            return
        }
        speaker = TtsSpeaker(this, language, trace = trace)
        listener = AndroidListener(this, ElapsedRealtimeClock, trace = trace)
        focus = AudioFocus(this, trace = trace)
        // Load the voice now, so the first question is not late.
        lifecycleScope.launch {
            try {
                speaker.warmUp()
            } catch (e: VoiceException) {
                problem = getString(R.string.voice_error, e.message)
            }
        }
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    TestScreen(
                        quiz = session?.state?.collectAsState()?.value,
                        playing = playing != null,
                        highscore = highscore,
                        problem = problem,
                        onPlay = ::onPlayPressed,
                        onPause = ::pause,
                        onNewGame = { session = null },
                    )
                }
            }
        }
    }

    override fun onStop() {
        pause()
        super.onStop()
    }

    override fun onDestroy() {
        if (::listener.isInitialized) listener.close()
        if (::speaker.isInitialized) speaker.close()
        super.onDestroy()
    }

    private fun onPlayPressed() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            play()
        } else {
            askForMicrophone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun play() {
        if (playing != null) return
        problem = null
        val current = session?.takeUnless { it.state.value.isFinished }
            ?: QuizSession(PositionQuiz.start(), speaker, listener, ElapsedRealtimeClock, highscores, language)
                .also { session = it }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Lazy, so `playing` is set before the coroutine can end.
        val job = lifecycleScope.launch(start = CoroutineStart.LAZY) {
            try {
                // Music pauses for the game and gets the focus back when it ends or is paused.
                focus.hold { current.run() }
                highscore = highscores.best()
            } catch (e: VoiceException) {
                problem = getString(R.string.voice_error, e.message)
            } finally {
                playing = null
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        playing = job
        job.start()
    }

    private fun pause() {
        playing?.cancel()
    }
}

/** A layout variant with made-up content, for screenshots. */
@Composable
private fun DemoScreen(demo: String, variant: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val wrong = demo == "wrong"
    val view = QuizView(
        square = "e4", round = 2, rounds = 3,
        points = if (wrong) 20 else 25, mistakes = if (wrong) 2 else 1, maxMistakes = 3,
        phase = if (wrong) Phase.FEEDBACK else Phase.LISTENING,
        message = if (wrong) stringResource(R.string.wrong_is, "e4", stringResource(R.string.white)) else stringResource(R.string.listening),
        tone = if (wrong) Tone.BAD else Tone.NEUTRAL,
        marks = listOf(Tone.GOOD, Tone.GOOD, Tone.BAD, Tone.GOOD) + (if (wrong) listOf(Tone.BAD) else listOf(null)) + List(4) { null },
        listenLeft = if (wrong) 1f else 0.62f,
    )
    CompositionLocalProvider(LocalQuizColors provides QuizColors.of(context)) {
        when (variant) {
            "B" -> QuizScreenB(view)
            "C" -> QuizScreenC(view)
            else -> QuizScreenA(view)
        }
    }
}

/** Highscore for the test screen; phase 3 stores it with DataStore. */
private class MemoryHighscores : HighscoreStore {
    private var best = 0

    override suspend fun best() = best

    override suspend fun save(score: Int) {
        best = score
    }
}

@Composable
private fun TestScreen(
    quiz: PositionQuiz?,
    playing: Boolean,
    highscore: Int,
    problem: String?,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onNewGame: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.test_screen_note), style = MaterialTheme.typography.bodySmall)

        if (quiz != null) {
            val rules = quiz.rules
            Text(stringResource(R.string.status_round, quiz.round, rules.rounds, quiz.squareInRound, rules.squaresPerRound))
            Text(
                quiz.currentSquare?.toString() ?: "–",
                style = MaterialTheme.typography.displayLarge,
            )
            Text(stringResource(R.string.status_score, quiz.points, quiz.mistakes, rules.maxMistakes, quiz.skipped))
            quiz.lastVerdict?.let { verdict ->
                Text(stringResource(R.string.status_last, verdict.square.toString(), stringResource(label(verdict.outcome))))
            }
            if (quiz.isFinished) {
                Text(
                    stringResource(R.string.status_finished, quiz.score, quiz.timeBonus),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        Text(stringResource(R.string.status_highscore, highscore))
        problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (playing) {
                Button(onClick = onPause) { Text(stringResource(R.string.pause)) }
            } else {
                val resumable = quiz != null && !quiz.isFinished
                Button(onClick = onPlay) { Text(stringResource(if (resumable) R.string.resume else R.string.start)) }
                if (resumable) {
                    OutlinedButton(onClick = onNewGame) { Text(stringResource(R.string.new_game)) }
                }
            }
        }
    }
}

private fun label(outcome: Outcome): Int = when (outcome) {
    Outcome.CORRECT -> R.string.outcome_correct
    Outcome.WRONG -> R.string.outcome_wrong
    Outcome.NOT_UNDERSTOOD -> R.string.outcome_not_understood
    Outcome.NO_ANSWER -> R.string.outcome_no_answer
    Outcome.SKIPPED -> R.string.outcome_skipped
}
