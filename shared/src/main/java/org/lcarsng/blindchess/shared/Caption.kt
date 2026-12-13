package org.lcarsng.blindchess.shared

import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.quiz.MemoryPhrases
import org.lcarsng.blindchess.core.quiz.MovesPhrases
import org.lcarsng.blindchess.core.quiz.Phrases
import org.lcarsng.blindchess.core.speech.Language

/**
 * What is spoken, as text in the line under the square, knight, bishop or piece: the question
 * while the player answers, the feedback, the round, the result. It takes the place of the short message
 * in capitals (user 03.12.2026: variant A of the matrix 2026-12-03_handy-text-varianten.png in the
 * documentation repository; rejected: B, a box of its own above the buttons, and C, one under the
 * figures). Written as spoken, in the colour of the verdict, [lines] lines high so the screen
 * does not jump between a short and a long text.
 */
@Composable
fun CaptionLine(caption: String?, tone: Tone, size: TextUnit, modifier: Modifier = Modifier, lines: Int = 2) {
    val color = if (tone == Tone.NEUTRAL) LocalQuizColors.current.text else toneColor(tone)
    val height = with(LocalDensity.current) { (size * 1.15f * lines).toDp() }
    Label(caption ?: "", size, color, modifier = modifier.heightIn(min = height))
}

/** Spoken texts as they come in a game, for the made-up screens (`--es demo`), in the language of the system. */
class DemoCaptions(private val language: Language = Settings().languageFor()) {
    private val german = language == Language.GERMAN
    private fun said(de: String, en: String) = if (german) de else en

    /** The question for e4. */
    val ask = Phrases.of(language).question(Square(4, 3))
    val wrong = said("Falsch, e4 ist weiß. Runde 2 geschafft, 20 Punkte.", "Wrong, e4 is white. Round 2 done, 20 points.")
    val knight = said("Springer auf e4. Gefunden: c3, d6 und f2. Noch 5.", "Knight on e4. Found: c3, d6 and f2. 5 left.")
    val knightWrong = said("Falsch: b1. Noch 5.", "Wrong: b1. 5 left.")
    val bishop = said("Läufer auf c1. Gefunden: d2, e3 und b2. Noch 3.", "Bishop on c1. Found: d2, e3 and b2. 3 to go.")
    val bishopDone = said("Richtig: h6. 6 gefunden.", "Correct: h6. 6 found.")

    /** The announcement of the last of [MemoryDemo.pieces] shown. */
    fun memoryShown(count: Int) = MemoryPhrases.of(language).announce(MemoryDemo.pieces[count - 1])

    /** The question for the black queen. */
    val memoryAsk = MemoryPhrases.of(language).question(MemoryDemo.pieces[1].piece)
    val memoryWrong = said("Falsch, sie stand auf d8.", "Wrong, it was on d8.")

    /** The announcement of the last of [MovesDemo.pieces] shown. */
    fun movesShown(count: Int) = MovesPhrases.of(language).announce(MovesDemo.pieces[count - 1])

    val movesAsk = said("Richtig: d2. Noch 1.", "Correct: d2. 1 to go.")
    val movesDone = said("Falsch: f4. Verpasst: e3.", "Wrong: f4. Missed: e3.")
    val movesOver = said(
        "Spiel vorbei nach 3 Fehlern. -9 Punkte. Im Schnitt 0,4 Sekunden je Antwort.",
        "Game over after 3 mistakes. -9 points. On average 0.4 seconds per answer.",
    )
}
