package org.lcarsng.blindchess.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import org.lcarsng.blindchess.shared.Label
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.Pill
import org.lcarsng.blindchess.shared.QuizEntry
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.StartPage
import org.lcarsng.blindchess.shared.StartPageActions
import org.lcarsng.blindchess.shared.toneColor

// --- Start: one large button per quiz, the one played last on top, highscore inside; the
// settings on a page of their own (user 02.12.2026: variant A of the matrix
// 2026-12-02_uhr-auswahl-varianten.png in the documentation repository). Since 03.12.2026 a
// scrolling list, so that more quizzes fit: towards the edge the buttons narrow and fade
// (Material 3 transformation; user 03.12.2026: variant B of the matrix
// 2026-12-03_uhr-start-liste-varianten.png, rejected: A, which only shrinks them). ------------

/** One line of the start list. */
private sealed interface StartItem {
    data class Note(val entry: QuizEntry) : StartItem
    data class Problem(val text: String) : StartItem
    data class Quiz(val entry: QuizEntry) : StartItem
    data class Buttons(val first: QuizEntry) : StartItem
}

/** The start: a button per quiz, under them "new" for a paused game and the settings. */
@Composable
fun WatchStart(
    page: StartPage,
    actions: StartPageActions = StartPageActions(),
    openSettings: () -> Unit = {},
) = Watch {
    val d = maxWidth
    val first = page.entries.first()
    val lines = buildList {
        // The game that just ended or is paused, above the buttons.
        if (first.note != null) add(StartItem.Note(first))
        page.problem?.let { add(StartItem.Problem(it)) }
        page.entries.forEach { add(StartItem.Quiz(it)) }
        add(StartItem.Buttons(first))
    }
    val spec = rememberTransformationSpec()
    TransformingLazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = d * 0.12f),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        lines.forEach { line ->
            item { StartLine(line, d, actions, openSettings, SurfaceTransformation(spec), Modifier.transformedHeight(this, spec)) }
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
    modifier: Modifier = Modifier,
) {
    val colors = LocalQuizColors.current
    // Text and small buttons follow the content transformation, the quiz buttons the container one.
    val content = Modifier.graphicsLayer { with(morph) { applyContentTransformation() } }
    when (line) {
        is StartItem.Note -> Label(line.entry.note!!.uppercase(), 11.sp, toneColor(line.entry.noteTone), modifier = modifier.then(content).width(d * 0.7f))
        is StartItem.Problem -> Label(line.text, 10.sp, colors.bad, modifier = modifier.then(content).width(d * 0.7f))
        is StartItem.Quiz -> {
            val shape = RoundedCornerShape(50)
            val surface = Modifier
                .graphicsLayer { with(morph) { applyContainerTransformation() } }
                .paint(morph.createContainerPainter(ColorPainter(colors.accent), shape))
                .clip(shape)
            Box(
                modifier.width(d * 0.8f).height(d * 0.24f).then(surface)
                    .clickable(role = Role.Button) { actions.play(line.entry.kind) },
                contentAlignment = Alignment.Center,
            ) {
                Column(content, horizontalAlignment = Alignment.CenterHorizontally) {
                    Label(line.entry.name.uppercase(), 24.sp, colors.onAccent, weight = FontWeight.SemiBold)
                    Label(
                        if (line.entry.resumable) stringResource(R.string.resume).uppercase()
                        else "${stringResource(R.string.highscore).uppercase()} ${line.entry.highscore}",
                        11.sp, colors.onAccent.copy(alpha = 0.75f),
                    )
                }
            }
        }
        is StartItem.Buttons -> Row(modifier.then(content), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (line.first.resumable) {
                Pill(stringResource(R.string.new_game_short).uppercase(), Modifier.width(d * 0.22f), height = 30.dp, size = 12.sp) { actions.newGame(line.first.kind) }
            }
            Pill(stringResource(R.string.settings).uppercase(), Modifier.width(d * 0.4f), height = 30.dp, size = 12.sp, onClick = openSettings)
        }
    }
}
