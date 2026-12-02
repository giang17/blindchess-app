package org.lcarsng.blindchess.shared

import android.content.Context
import android.net.Uri
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * One highscore for the phone and the watch, over the Wear OS Data Layer. Both apps have the same
 * applicationId and signature, otherwise they do not see each other.
 *
 * Each device keeps its best score in its DataStore and puts it into the DataItem [PATH] of its own
 * node. The Data Layer brings it to the other device, also later when they were apart. A device
 * that gets a higher score keeps it ([StoredHighscores.keep]), so both show the higher one.
 */
object HighscoreLink {
    const val PATH = "/highscore"
    private const val BEST = "best"
    private const val TIMEOUT_S = 15L

    /** Offers [best] to the other device. Does not wait: without a Data Layer it just fails. */
    fun publish(context: Context, best: Int) {
        runCatching {
            val request = PutDataMapRequest.create(PATH).apply { dataMap.putInt(BEST, best) }
                .asPutDataRequest().setUrgent()
            Wearable.getDataClient(context).putDataItem(request)
        }
    }

    /** The best score in a DataItem of [PATH]; null for any other item. */
    fun best(item: DataItem): Int? = runCatching {
        if (item.uri.path != PATH) return null
        DataMapItem.fromDataItem(item).dataMap.getInt(BEST)
    }.getOrNull()

    /** The highest score the Data Layer holds from any device; null if it does not answer. */
    suspend fun best(context: Context): Int? = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.Builder().scheme("wear").path(PATH).build()
            val buffer = Tasks.await(Wearable.getDataClient(context).getDataItems(uri), TIMEOUT_S, TimeUnit.SECONDS)
            try {
                buffer.mapNotNull { best(it) }.maxOrNull() ?: 0
            } finally {
                buffer.release()
            }
        }.getOrNull()
    }
}

/**
 * A new highscore from the other device, also while the app is closed. The system calls this on a
 * thread of its own, hence blocking.
 */
class HighscoreLinkService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        val best = events
            .filter { it.type == DataEvent.TYPE_CHANGED }
            .mapNotNull { HighscoreLink.best(it.dataItem) }
            .maxOrNull() ?: return
        runBlocking { StoredHighscores(this@HighscoreLinkService).keep(best) }
    }
}
