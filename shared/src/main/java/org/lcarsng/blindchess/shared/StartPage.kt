package org.lcarsng.blindchess.shared

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import org.lcarsng.blindchess.core.quiz.Highscores
import org.lcarsng.blindchess.core.quiz.QuizKind

/**
 * One quiz on the start page (phase 5, user 02.12.2026: phone variant B, watch variant A of the
 * matrices 2026-12-02_*-auswahl-varianten.png in the documentation repository).
 *
 * @property note the paused or finished game of this quiz since the app opened; null if none
 * @property end the game of this quiz that just finished; null if none
 */
data class QuizEntry(
    val kind: QuizKind,
    val name: String,
    val highscore: Int,
    val note: String? = null,
    val noteTone: Tone = Tone.NEUTRAL,
    val resumable: Boolean = false,
    val end: EndView? = null,
)

/**
 * The start page: the quizzes, the one played last first (the phone shows it as the large
 * start, the watch on top), the setting for answers and a problem with speech.
 */
data class StartPage(
    val entries: List<QuizEntry>,
    val listen: Boolean = true,
    val problem: String? = null,
)

class StartPageActions(
    val play: (QuizKind) -> Unit = {},
    val newGame: (QuizKind) -> Unit = {},
    val listen: (Boolean) -> Unit = {},
)

/** The start page for the state of [game]. */
@Composable
fun startPage(game: Game, listen: Boolean): StartPage {
    val highscores by game.highscores.all.collectAsState(Highscores.NONE)
    val last by game.lastQuiz.quiz.collectAsState(QuizKind.POSITION)
    val problem by game.problem.collectAsState()

    val positionQuiz = game.position.session.collectAsState().value?.state?.collectAsState()?.value
    val positionResult by game.position.result.collectAsState()
    val knightQuiz = game.knight.session.collectAsState().value?.state?.collectAsState()?.value
    val knightResult by game.knight.result.collectAsState()
    val bishopQuiz = game.bishop.session.collectAsState().value?.state?.collectAsState()?.value
    val bishopResult by game.bishop.result.collectAsState()
    val memoryQuiz = game.memory.session.collectAsState().value?.state?.collectAsState()?.value
    val memoryResult by game.memory.result.collectAsState()
    val movesQuiz = game.moves.session.collectAsState().value?.state?.collectAsState()?.value
    val movesResult by game.moves.result.collectAsState()

    val position = QuizEntry(
        QuizKind.POSITION, stringResource(R.string.quiz_square_colour), highscores[QuizKind.POSITION],
        note = lastGame(positionQuiz, positionResult),
        noteTone = if (positionResult?.newHighscore == true) Tone.GOOD else Tone.NEUTRAL,
        resumable = positionQuiz != null && !positionQuiz.isFinished,
        end = endView(positionQuiz, positionResult),
    )
    val knight = QuizEntry(
        QuizKind.KNIGHT, stringResource(R.string.quiz_knight), highscores[QuizKind.KNIGHT],
        note = lastGame(knightQuiz, knightResult),
        noteTone = if (knightResult?.newHighscore == true) Tone.GOOD else Tone.NEUTRAL,
        resumable = knightQuiz != null && !knightQuiz.isFinished,
        end = endView(knightQuiz, knightResult),
    )
    val bishop = QuizEntry(
        QuizKind.BISHOP, stringResource(R.string.quiz_bishop), highscores[QuizKind.BISHOP],
        note = lastGame(bishopQuiz, bishopResult),
        noteTone = if (bishopResult?.newHighscore == true) Tone.GOOD else Tone.NEUTRAL,
        resumable = bishopQuiz != null && !bishopQuiz.isFinished,
        end = endView(bishopQuiz, bishopResult),
    )
    val memory = QuizEntry(
        QuizKind.MEMORY, stringResource(R.string.quiz_memory), highscores[QuizKind.MEMORY],
        note = lastGame(memoryQuiz, memoryResult),
        noteTone = if (memoryResult?.newHighscore == true) Tone.GOOD else Tone.NEUTRAL,
        resumable = memoryQuiz != null && !memoryQuiz.isFinished,
        end = endView(memoryQuiz, memoryResult),
    )
    val moves = QuizEntry(
        QuizKind.MOVES, stringResource(R.string.quiz_moves), highscores[QuizKind.MOVES],
        note = lastGame(movesQuiz, movesResult),
        noteTone = if (movesResult?.newHighscore == true) Tone.GOOD else Tone.NEUTRAL,
        resumable = movesQuiz != null && !movesQuiz.isFinished,
        end = endView(movesQuiz, movesResult),
    )
    return StartPage(
        entries = listOf(position, knight, bishop, memory, moves).sortedBy { if (it.kind == last) 0 else 1 },
        listen = listen,
        problem = problem?.let { stringResource(R.string.voice_error, it) },
    )
}

/** The name of [kind], as on the start page and the tile. */
@StringRes
fun quizName(kind: QuizKind): Int = when (kind) {
    QuizKind.POSITION -> R.string.quiz_square_colour
    QuizKind.KNIGHT -> R.string.quiz_knight
    QuizKind.BISHOP -> R.string.quiz_bishop
    QuizKind.MEMORY -> R.string.quiz_memory
    QuizKind.MOVES -> R.string.quiz_moves
}
