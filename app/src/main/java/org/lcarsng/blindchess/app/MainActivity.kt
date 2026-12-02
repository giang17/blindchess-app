package org.lcarsng.blindchess.app

import android.app.Application
import android.content.pm.ApplicationInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.lcarsng.blindchess.shared.Game
import org.lcarsng.blindchess.shared.LocalQuizColors
import org.lcarsng.blindchess.shared.Phase
import org.lcarsng.blindchess.shared.QuizColors
import org.lcarsng.blindchess.shared.QuizView
import org.lcarsng.blindchess.shared.R
import org.lcarsng.blindchess.shared.Tone

/** Everything is wired by hand here; the app object lives as long as the process. */
class BlindChessWatchApp : Application() {
    val game by lazy { Game(this) }
}

/** The watch app. For now it shows layouts with made-up content for comparison (debug builds). */
class MainActivity : ComponentActivity() {

    private var wifi: ConnectivityManager.NetworkCallback? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val debug = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        // Design comparisons (debug builds): --es demo ask|wrong --es variant A|B|C
        val demo = intent.getStringExtra("demo") ?: "ask"
        val variant = intent.getStringExtra("variant") ?: "A"
        if (debug) {
            // Screenshots need adb, and adb to a watch needs Wi-Fi and a screen that stays on.
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            setTurnScreenOn(true)
            holdWifi()
        }
        setContent { Themed { DemoScreen(demo, variant) } }
    }

    override fun onDestroy() {
        wifi?.let { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it) }
        super.onDestroy()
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

/** The colours of the apps on a black ground, as watches have it. */
@Composable
private fun Themed(content: @Composable () -> Unit) {
    val colors = QuizColors.of(LocalContext.current, dark = true).copy(outer = Color.Black, card = Color(0xFF101010))
    CompositionLocalProvider(LocalQuizColors provides colors, content = content)
}

/** A layout variant with made-up content, for screenshots. */
@Composable
private fun DemoScreen(demo: String, variant: String) {
    val wrong = demo == "wrong"
    val view = QuizView(
        square = "e4", round = 2, rounds = 3,
        points = if (wrong) 20 else 25, mistakes = if (wrong) 2 else 1, maxMistakes = 3,
        phase = if (wrong) Phase.FEEDBACK else Phase.LISTENING,
        message = if (wrong) stringResource(R.string.wrong_is, "e4", stringResource(R.string.white)) else stringResource(R.string.listening),
        tone = if (wrong) Tone.BAD else Tone.NEUTRAL,
        listenLeft = if (wrong) 1f else 0.62f,
    )
    when (variant) {
        "B" -> WatchQuizB(view)
        "C" -> WatchQuizC(view)
        else -> WatchQuizA(view)
    }
}
