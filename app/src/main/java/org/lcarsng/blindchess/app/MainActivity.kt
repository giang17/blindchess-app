package org.lcarsng.blindchess.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import org.lcarsng.blindchess.R
import org.lcarsng.blindchess.core.Square
import org.lcarsng.blindchess.core.SquareColor

/** Placeholder screen (phase 0): proves that the watch app builds against :core. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Placeholder() } }
    }
}

@Composable
private fun Placeholder() {
    val square = Square.parse("e4")!!
    val color = stringResource(if (square.color == SquareColor.WHITE) R.string.white else R.string.black)
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.square_color, square.toString(), color))
    }
}
