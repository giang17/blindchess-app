package org.lcarsng.blindchess.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import org.lcarsng.blindchess.core.quiz.QuizKind
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.Pill
import org.lcarsng.blindchess.shared.QuizEntry
import org.lcarsng.blindchess.shared.QuizSymbol
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.StartPage
import org.lcarsng.blindchess.shared.StartPageActions
import org.lcarsng.blindchess.shared.Tone
import org.lcarsng.blindchess.shared.toneColor
import org.lcarsng.blindchess.shared.withTap

// --- Start: one button per quiz, the one played last on top; the settings on a page of their
// own (user 02.12.2026: variant A of the matrix 2026-12-02_uhr-auswahl-varianten.png in the
// documentation repository). Since 03.12.2026 a scrolling list, so that more quizzes fit:
// towards the edge the buttons narrow and fade (Material 3 transformation; variant B of
// 2026-12-03_uhr-start-liste-varianten.png). The buttons look like the app list of the watch:
// a round symbol on the left, the name beside it, a dark tone of the accent; the name as small
// and in the colour of "new" and "settings", height and symbol as in the matrix (user 03.12.2026: variant A
// of 2026-12-03_uhr-start-knoepfe-varianten.png, then smaller text; rejected: B, filled). -----

/** One line of the start list. */
private sealed interface StartItem {
    data class Note(val parts: List<String>, val tone: Tone) : StartItem
    data class Problem(val text: String) : StartItem
    data class Quiz(val kind: QuizKind, val name: String) : StartItem
    data class NewGame(val kind: QuizKind) : StartItem
    data object Settings : StartItem
}

/** The lines of the page: what just happened, a button per quiz, "new" for a paused game, the settings. */
private fun lines(page: StartPage, title: String): List<StartItem> = buildList {
    val first: QuizEntry = page.entries.first()
    // "Paused · 25 points" → one line per part, larger than a single line would allow. Without
    // a game to tell of, the name of the app heads the list, as "Apps" in the app list: the
    // first button then does not start at the edge, where the list narrows it.
    val note = first.note?.uppercase()?.split(" · ", ", ") ?: listOf(title.uppercase())
    add(StartItem.Note(note, if (first.note != null) first.noteTone else Tone.NEUTRAL))
    page.problem?.let { add(StartItem.Problem(it)) }
    page.entries.forEach { add(StartItem.Quiz(it.kind, it.name.uppercase())) }
    if (first.resumable) add(StartItem.NewGame(first.kind))
    add(StartItem.Settings)
}

/** The start: a button per quiz, under them "new" for a paused game and the settings. */
@Composable
fun WatchStart(
    page: StartPage,
    actions: StartPageActions = StartPageActions(),
    openSettings: () -> Unit = {},
) = Watch {
    val d = maxWidth
    val title = stringResource(org.lcarsng.blindchess.R.string.app_name)
    val lines = remember(page, title) { lines(page, title) }
    val spec = rememberTransformationSpec()
    TransformingLazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = d * 0.1f, bottom = d * 0.14f),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        lines.forEach { line ->
            item {
                StartLine(line, d, actions, openSettings, SurfaceTransformation(spec), Modifier.transformedHeight(this, spec))
            }
        }
    }
}

@Composable
private fun StartLine(
    line: StartItem,
    d: Dp,
    actions: StartPageActions,
    openSettings: () -> Unit,
    morph: SurfaceTransformation,
    modifier: Modifier,
) {
    val colors = LocalQuizColors.current
    // Text and the small buttons only fade and shrink; the quiz buttons also narrow.
    val content = Modifier.graphicsLayer { with(morph) { applyContentTransformation() } }
    when (line) {
        is StartItem.Note -> Column(modifier.then(content).width(d * 0.7f).padding(bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            line.parts.forEach { Label(it, 16.sp, toneColor(line.tone)) }
        }
        is StartItem.Problem -> Label(line.text, 11.sp, colors.bad, modifier = modifier.then(content).width(d * 0.7f))
        is StartItem.Quiz -> QuizButton(line, d, morph, modifier) { actions.play(line.kind) }
        is StartItem.NewGame -> Pill(
            stringResource(R.string.new_game_short).uppercase(), modifier.then(content).width(d * 0.66f),
            height = 40.dp, size = 16.sp,
        ) { actions.newGame(line.kind) }
        StartItem.Settings -> Pill(
            stringResource(R.string.settings).uppercase(), modifier.then(content).width(d * 0.66f),
            height = 40.dp, size = 16.sp, onClick = openSettings,
        )
    }
}

/** A quiz like an app in the app list of the watch: round symbol on the left, the name beside it. */
@Composable
private fun QuizButton(line: StartItem.Quiz, d: Dp, morph: SurfaceTransformation, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalQuizColors.current
    val shape = RoundedCornerShape(50)
    val high = d * 0.22f
    val ground = colors.accent.copy(alpha = 0.24f).compositeOver(Color.Black)
    Box(
        modifier.width(d * 0.88f).height(high)
            // The tap before the transformation: behind it, taps did not arrive (03.12.2026).
            .clip(shape)
            .clickable(role = Role.Button, onClick = withTap(onClick))
            .graphicsLayer { with(morph) { applyContainerTransformation() } }
            .paint(morph.createContainerPainter(ColorPainter(ground), shape)),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.graphicsLayer { with(morph) { applyContentTransformation() } }.padding(start = high * 0.14f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(high * 0.72f).clip(CircleShape).background(Color.Black), contentAlignment = Alignment.Center) {
                QuizSymbol(line.kind, high * 0.36f, colors.accent)
            }
            Spacer(Modifier.width(10.dp))
            Label(line.name, 16.sp, colors.accent)
        }
    }
}
