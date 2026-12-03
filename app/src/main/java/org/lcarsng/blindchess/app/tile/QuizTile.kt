@file:SuppressLint("RestrictedApi")

package org.lcarsng.blindchess.app.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.remote.creation.compose.action.rememberPendingIntentAction
import androidx.compose.remote.creation.compose.layout.RemoteAlignment
import androidx.compose.remote.creation.compose.layout.RemoteArrangement
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteColumn
import androidx.compose.remote.creation.compose.layout.RemoteComposable
import androidx.compose.remote.creation.compose.layout.RemoteRow
import androidx.compose.remote.creation.compose.layout.RemoteText
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.background
import androidx.compose.remote.creation.compose.modifier.clickable
import androidx.compose.remote.creation.compose.modifier.clip
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.modifier.height
import androidx.compose.remote.creation.compose.modifier.width
import androidx.compose.remote.creation.compose.shapes.RemoteRoundedCornerShape
import androidx.compose.remote.creation.compose.state.RemoteColor
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rdp
import androidx.compose.remote.creation.compose.state.rs
import androidx.compose.remote.creation.compose.state.rsp
import androidx.compose.remote.creation.compose.text.RemoteFontWeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.glance.wear.AssociateWithGlanceWearWidget
import androidx.glance.wear.GlanceWearWidget
import androidx.glance.wear.GlanceWearWidgetService
import androidx.glance.wear.WearWidgetBrush
import androidx.glance.wear.WearWidgetData
import androidx.glance.wear.WearWidgetDocument
import androidx.glance.wear.color
import androidx.glance.wear.core.WearWidgetParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.lcarsng.blindchess.app.MainActivity
import org.lcarsng.blindchess.core.quiz.QuizKind
import org.lcarsng.blindchess.shared.LastQuizStore
import org.lcarsng.blindchess.shared.QuizColors
import org.lcarsng.blindchess.shared.StoredHighscores

/**
 * The tile: the highscore small on top and a large start, like the start screen of the app (user
 * 02.12.2026: variant A of the matrix 2026-12-02_uhr-kachel-varianten.png in the documentation
 * repository). It shows the quiz played last with its highscore (user 02.12.2026). A tap
 * anywhere opens the app and starts that quiz at once (or resumes a paused game of it), without
 * the start screen.
 *
 * Glance Wear with Remote Compose (alpha), as the tile of the Calendar Ring Clock: the app hands
 * over a document, the watch draws it in its own font. Wear OS 7 only (`@bool/quiz_tile_enabled`).
 */
class QuizTile : GlanceWearWidget() {

    override suspend fun provideWidgetData(context: Context, params: WearWidgetParams): WearWidgetData {
        val kind = LastQuizStore(context).quiz()
        val best = StoredHighscores(context).all()[kind]
        val colors = Colors.of(context)
        val name = when (kind) {
            QuizKind.POSITION -> org.lcarsng.blindchess.shared.R.string.quiz_square_colour
            QuizKind.KNIGHT -> org.lcarsng.blindchess.shared.R.string.quiz_knight
            QuizKind.MEMORY -> org.lcarsng.blindchess.shared.R.string.quiz_memory
            QuizKind.MOVES -> org.lcarsng.blindchess.shared.R.string.quiz_moves
        }
        val texts = Texts(
            highscore = context.getString(org.lcarsng.blindchess.shared.R.string.highscore).uppercase(),
            start = context.getString(org.lcarsng.blindchess.shared.R.string.start).uppercase(),
            quiz = context.getString(name).uppercase(),
        )
        return WearWidgetDocument(background = WearWidgetBrush.color(colors.ground)) {
            BigStart(kind, best, colors, texts)
        }
    }

    companion object {
        private const val TAG = "QuizTile"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        /** Draw again, e.g. after a new highscore; errors only to the log (alpha). */
        fun requestUpdate(context: Context) {
            val app = context.applicationContext
            scope.launch {
                try {
                    QuizTile().triggerUpdateAll(app)
                } catch (e: Exception) {
                    Log.w(TAG, "triggerUpdateAll", e)
                }
            }
        }
    }
}

@AssociateWithGlanceWearWidget(QuizTile::class)
class QuizTileService : GlanceWearWidgetService() {
    override val widget: GlanceWearWidget = QuizTile()
}

/** The colours of the watch app: black ground, accent of the wallpaper. */
private class Colors(val ground: RemoteColor, val accent: RemoteColor, val onAccent: RemoteColor, val text: RemoteColor, val dim: RemoteColor) {
    companion object {
        fun of(context: Context): Colors {
            val c = QuizColors.of(context, dark = true)
            return Colors(
                ground = 0xFF000000.toInt().rc,
                accent = c.accent.toArgb().rc,
                onAccent = c.onAccent.toArgb().rc,
                text = c.text.toArgb().rc,
                dim = c.dim.toArgb().rc,
            )
        }
    }
}

private class Texts(val highscore: String, val start: String, val quiz: String)

/** Opens the app and starts [kind]. */
@RemoteComposable
@Composable
private fun startAction(kind: QuizKind) = rememberPendingIntentAction { ctx ->
    PendingIntent.getActivity(
        ctx, 0,
        Intent(ctx, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_QUIZ, kind.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/** Highscore small on top, a large start. */
@RemoteComposable
@Composable
private fun BigStart(kind: QuizKind, best: Int, colors: Colors, texts: Texts) {
    RemoteColumn(
        modifier = RemoteModifier.fillMaxSize().clickable(startAction(kind)),
        verticalArrangement = RemoteArrangement.Center,
        horizontalAlignment = RemoteAlignment.CenterHorizontally,
    ) {
        RemoteText(texts.quiz.rs, color = colors.accent, fontSize = 12.rsp)
        RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically, horizontalArrangement = RemoteArrangement.spacedBy(6.rdp)) {
            RemoteText(texts.highscore.rs, color = colors.dim, fontSize = 12.rsp)
            RemoteText("$best".rs, color = colors.text, fontSize = 24.rsp, fontWeight = RemoteFontWeight.W600)
        }
        RemoteBox(modifier = RemoteModifier.height(8.rdp))
        RemoteBox(
            modifier = RemoteModifier.width(160.rdp).height(64.rdp).clip(RemoteRoundedCornerShape(50)).background(colors.accent),
            contentAlignment = RemoteAlignment.Center,
        ) { RemoteText(texts.start.rs, color = colors.onAccent, fontSize = 28.rsp, fontWeight = RemoteFontWeight.W700) }
    }
}
