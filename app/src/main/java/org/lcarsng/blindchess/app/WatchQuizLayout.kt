package org.lcarsng.blindchess.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * The status line on top, the middle (the square asked, the squares found) and the buttons below,
 * on a quiz screen of the watch. The status and the buttons sit at [statusBias] and [BUTTONS_BIAS]
 * as on the screen they were chosen on, the middle at [middleBias]; where that would bring it
 * closer than [GAP] to either of them, it moves into the room between them, and where it does not
 * fit there, it is drawn smaller to fit.
 *
 * Positions by bias grow with the screen, text in sp does not: on a smaller watch than the one the
 * screens were made on (the emulator's 227 and 192 dp against 256), or with a larger system font,
 * the line of squares found ran into the buttons (04.12.2026).
 */
@Composable
internal fun StatusMiddleButtons(
    statusBias: Float,
    middleBias: Float,
    status: @Composable () -> Unit,
    middle: @Composable () -> Unit,
    buttons: @Composable () -> Unit,
) {
    Layout(
        contents = listOf({ Box { status() } }, { Box { middle() } }, { Box { buttons() } }),
        modifier = Modifier.fillMaxSize(),
    ) { (s, m, b), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val statusPlaced = s.single().measure(loose)
        val middlePlaced = m.single().measure(loose)
        val buttonsPlaced = b.single().measure(loose)
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        fun at(bias: Float, h: Int) = ((height - h) / 2f * (1 + bias)).roundToInt()
        fun centred(w: Int) = (width - w) / 2

        val statusY = at(statusBias, statusPlaced.height)
        val buttonsY = at(BUTTONS_BIAS, buttonsPlaced.height)
        val gap = GAP.roundToPx()
        val top = statusY + statusPlaced.height + gap
        val bottom = buttonsY - gap
        val h = middlePlaced.height
        val room = (bottom - top).coerceAtLeast(1)
        val scale = if (h > room) room.toFloat() / h else 1f
        val middleY = if (scale < 1f) {
            top + (room - h) / 2
        } else {
            at(middleBias, h).coerceIn(top, bottom - h)
        }
        layout(width, height) {
            statusPlaced.place(centred(statusPlaced.width), statusY)
            buttonsPlaced.place(centred(buttonsPlaced.width), buttonsY)
            middlePlaced.placeWithLayer(centred(middlePlaced.width), middleY) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin.Center
            }
        }
    }
}

/** The least room between the middle and the status above it or the buttons below it. */
private val GAP = 6.dp
