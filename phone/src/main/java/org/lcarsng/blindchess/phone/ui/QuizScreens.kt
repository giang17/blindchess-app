package org.lcarsng.blindchess.phone.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lcarsng.blindchess.phone.R

/** What the quiz is doing right now. */
enum class Phase { SPEAKING, LISTENING, FEEDBACK, PAUSED, FINISHED }

/** Colour of a message or a mark. */
enum class Tone { NEUTRAL, GOOD, BAD }

/**
 * What the quiz screen shows: built from the session while playing, made up for design
 * comparisons.
 *
 * @property marks one per square of the game: how it ended, null = still to come
 * @property listenLeft share of the listening time that is left, 1..0
 */
data class QuizView(
    val square: String,
    val round: Int,
    val rounds: Int,
    val points: Int,
    val mistakes: Int,
    val maxMistakes: Int,
    val phase: Phase,
    val message: String,
    val tone: Tone = Tone.NEUTRAL,
    val marks: List<Tone?> = emptyList(),
    val squaresPerRound: Int = 3,
    val listenLeft: Float = 1f,
)

/** What the buttons of the quiz screen do. */
class QuizActions(
    val white: () -> Unit = {},
    val black: () -> Unit = {},
    val repeat: () -> Unit = {},
    val skip: () -> Unit = {},
    val pause: () -> Unit = {},
)

@Composable
private fun tone(tone: Tone): Color = when (tone) {
    Tone.NEUTRAL -> LocalQuizColors.current.dim
    Tone.GOOD -> LocalQuizColors.current.good
    Tone.BAD -> LocalQuizColors.current.bad
}

@Composable
private fun Screen(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(LocalQuizColors.current.outer).safeDrawingPadding().padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun TopBar(actions: QuizActions) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Label(stringResource(R.string.quiz_square_colour).uppercase(), 24.sp, LocalQuizColors.current.accent)
        Spacer(Modifier.weight(1f))
        Pill(stringResource(R.string.pause).uppercase(), onClick = actions.pause)
    }
}

@Composable
private fun SmallButtons(actions: QuizActions) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WidePill(stringResource(R.string.repeat).uppercase(), Modifier.weight(1f), onClick = actions.repeat)
        WidePill(stringResource(R.string.skip).uppercase(), Modifier.weight(1f), onClick = actions.skip)
    }
}

// --- A: figures on top, two large buttons ------------------------------------------------------

@Composable
fun QuizScreenA(view: QuizView, actions: QuizActions = QuizActions()) = Screen {
    TopBar(actions)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Figure(stringResource(R.string.round), "${view.round}/${view.rounds}", Modifier.weight(1f))
        Figure(stringResource(R.string.points), "${view.points}", Modifier.weight(1f))
        Figure(stringResource(R.string.mistakes), "${view.mistakes}/${view.maxMistakes}", Modifier.weight(1f))
    }
    Group(Modifier.fillMaxWidth().weight(1f)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(view.square, 170.sp, weight = FontWeight.SemiBold)
            Label(view.message.uppercase(), 28.sp, tone(view.tone))
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WidePill(stringResource(R.string.white).uppercase(), Modifier.weight(1f), height = 128.dp, size = 44.sp, onClick = actions.white)
        WidePill(stringResource(R.string.black).uppercase(), Modifier.weight(1f), height = 128.dp, size = 44.sp, onClick = actions.black)
    }
    SmallButtons(actions)
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier = Modifier) {
    Group(modifier, pad = 8.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(label.uppercase(), 15.sp, LocalQuizColors.current.dim)
            Label(value, 34.sp)
        }
    }
}

// --- B: the answers are a white and a black square, the game as a row of marks -------------------

@Composable
fun QuizScreenB(view: QuizView, actions: QuizActions = QuizActions()) = Screen {
    TopBar(actions)
    Group(Modifier.fillMaxWidth(), pad = 10.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Marks(view)
            Spacer(Modifier.weight(1f))
            Label("${view.points}", 34.sp)
            Label(" " + stringResource(R.string.points).uppercase(), 15.sp, LocalQuizColors.current.dim)
        }
    }
    Group(Modifier.fillMaxWidth().weight(1f)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(view.square, 150.sp, weight = FontWeight.SemiBold)
            Label(view.message.uppercase(), 28.sp, tone(view.tone))
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Tile(stringResource(R.string.white), Color(0xFFF3F0E8), Color(0xFF16181C), Modifier.weight(1f), actions.white)
        Tile(stringResource(R.string.black), Color(0xFF16181C), Color(0xFFF3F0E8), Modifier.weight(1f), actions.black)
    }
    SmallButtons(actions)
}

/** One mark per square, the rounds set apart; wrong answers stand out. */
@Composable
private fun Marks(view: QuizView) {
    val colors = LocalQuizColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        view.marks.forEachIndexed { i, mark ->
            if (i > 0 && i % view.squaresPerRound == 0) Spacer(Modifier.width(8.dp))
            val shape = RoundedCornerShape(4.dp)
            Box(
                Modifier.size(20.dp).clip(shape)
                    .then(
                        when (mark) {
                            null -> Modifier.border(1.5.dp, colors.line, shape)
                            Tone.GOOD -> Modifier.background(colors.good)
                            Tone.BAD -> Modifier.background(colors.bad)
                            Tone.NEUTRAL -> Modifier.background(colors.dim)
                        },
                    ),
            )
        }
    }
}

@Composable
private fun Tile(text: String, fill: Color, ink: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.aspectRatio(1f).clip(BoxShape).background(fill)
            .border(1.5.dp, LocalQuizColors.current.line, BoxShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Label(text.uppercase(), 40.sp, ink) }
}

// --- C: a ring for the listening time, everything else small -----------------------------------

@Composable
fun QuizScreenC(view: QuizView, actions: QuizActions = QuizActions()) = Screen {
    TopBar(actions)
    val colors = LocalQuizColors.current
    Group(Modifier.fillMaxWidth().weight(1f)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.fillMaxWidth(0.86f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val width = 10.dp.toPx()
                    val inset = width / 2
                    val arc = Size(size.width - width, size.height - width)
                    drawArc(colors.line, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(width))
                    val ring = when (view.tone) {
                        Tone.GOOD -> colors.good
                        Tone.BAD -> colors.bad
                        Tone.NEUTRAL -> colors.accent
                    }
                    drawArc(ring, -90f, 360f * view.listenLeft, false, Offset(inset, inset), arc, style = Stroke(width, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Label(view.square, 150.sp, weight = FontWeight.SemiBold)
                    Label(view.message.uppercase(), 24.sp, tone(view.tone))
                }
            }
            Label(
                "${stringResource(R.string.round)} ${view.round}/${view.rounds}  ·  ${view.points} ${stringResource(R.string.points)}  ·  ${stringResource(R.string.mistakes)} ${view.mistakes}/${view.maxMistakes}".uppercase(),
                20.sp, colors.dim,
            )
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WidePill(stringResource(R.string.white).uppercase(), Modifier.weight(1f), height = 76.dp, size = 34.sp, onClick = actions.white)
        WidePill(stringResource(R.string.black).uppercase(), Modifier.weight(1f), height = 76.dp, size = 34.sp, onClick = actions.black)
    }
    SmallButtons(actions)
}
