package org.lcarsng.blindchess.voice

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Keeps the trace lines in a file on the device, so a failure can be read after the fact: the
 * watch's logcat holds only about three minutes, and adb over Wi-Fi is often gone when it happens.
 * One line per trace with the wall-clock time in front; past [maxBytes] the file moves to
 * `<name>.1` (replacing the older one). Written on a thread of its own.
 *
 * Read on a debug build: `adb shell run-as <applicationId> cat files/voice-trace.log.1 files/voice-trace.log`.
 */
class TraceFile(private val file: File, private val maxBytes: Long = 512 * 1024) {

    private val writer = Executors.newSingleThreadExecutor()

    // Only used on the writer thread (SimpleDateFormat is not thread-safe).
    private val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT)

    fun write(line: String) {
        val now = System.currentTimeMillis()
        writer.execute {
            try {
                if (file.length() > maxBytes) file.renameTo(File(file.path + ".1"))
                file.appendText("${time.format(Date(now))} $line\n")
            } catch (e: IOException) {
                Log.w(VOICE_TAG, "trace file", e)
            }
        }
    }
}

/**
 * Traces the default network whenever it changes (lines of kind `network`): online recognition
 * needs it, and a watch moves between Wi-Fi and the phone's Bluetooth on its own.
 */
fun traceNetwork(context: Context) {
    val connectivity = context.getSystemService(ConnectivityManager::class.java)
    connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
        // Callbacks arrive on one thread; capabilities change often (bandwidth), the state rarely.
        private var last: String? = null

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = report(describeNetwork(caps))

        override fun onLost(network: Network) = report("none")

        private fun report(state: String) {
            if (state == last) return
            last = state
            trace("network", JSONObject().put("default", state))
        }
    })
}

/** Transports and state of a network, e.g. "BLUETOOTH validated"; "none" without one. */
fun describeNetwork(caps: NetworkCapabilities?): String {
    if (caps == null) return "none"
    val names = listOf(
        NetworkCapabilities.TRANSPORT_WIFI to "WIFI",
        NetworkCapabilities.TRANSPORT_BLUETOOTH to "BLUETOOTH",
        NetworkCapabilities.TRANSPORT_CELLULAR to "CELLULAR",
    ).filter { caps.hasTransport(it.first) }.map { it.second }
    val validated = if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) " validated" else " not validated"
    return names.joinToString("+").ifEmpty { "other" } + validated
}
