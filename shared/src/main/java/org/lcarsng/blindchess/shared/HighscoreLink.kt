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
import org.lcarsng.blindchess.core.quiz.Highscores
import org.lcarsng.blindchess.core.quiz.QuizKind
import java.util.concurrent.TimeUnit

/**
 * The highscores of the phone and the watch, over the Wear OS Data Layer. Both apps have the same
 * applicationId and signature, otherwise they do not see each other.
 *
 * Each device keeps its best score per quiz in its DataStore and puts them into the DataItem
 * [PATH] of its own node, one int field per quiz ([Highscores.toFields]). The Data Layer brings it
 * to the other device, also later when they were apart. A device that gets a higher score of a
 * quiz keeps it ([StoredHighscores.keep]), so both show the higher one.
 *
 * App versions before the knight quiz know only the field `best`; it stays the square colour
 * quiz, so they keep exchanging that score and ignore the others.
 */
object HighscoreLink {
    const val PATH = "/highscore"
    private const val TIMEOUT_S = 15L

    /** Offers [highscores] to the other device. Does not wait: without a Data Layer it just fails. */
    fun publish(context: Context, highscores: Highscores) {
        runCatching {
            val request = PutDataMapRequest.create(PATH)
                .apply { highscores.toFields().forEach { (field, score) -> dataMap.putInt(field, score) } }
                .asPutDataRequest().setUrgent()
            Wearable.getDataClient(context).putDataItem(request)
        }
    }

    /** The highscores in a DataItem of [PATH]; null for any other item. */
    fun highscores(item: DataItem): Highscores? = runCatching {
        if (item.uri.path != PATH) return null
        val map = DataMapItem.fromDataItem(item).dataMap
        val fields = QuizKind.entries.map(Highscores::field).filter(map::containsKey)
        Highscores.fromFields(fields.associateWith { map.getInt(it) })
    }.getOrNull()

    /** The highest scores the Data Layer holds from any device; null if it does not answer. */
    suspend fun best(context: Context): Highscores? = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.Builder().scheme("wear").path(PATH).build()
            val buffer = Tasks.await(Wearable.getDataClient(context).getDataItems(uri), TIMEOUT_S, TimeUnit.SECONDS)
            try {
                buffer.mapNotNull { highscores(it) }.fold(Highscores.NONE, Highscores::max)
            } finally {
                buffer.release()
            }
        }.getOrNull()
    }
}

/**
 * New highscores from the other device, also while the app is closed. The system calls this on a
 * thread of its own, hence blocking.
 */
class HighscoreLinkService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        val best = events
            .filter { it.type == DataEvent.TYPE_CHANGED }
            .mapNotNull { HighscoreLink.highscores(it.dataItem) }
            .reduceOrNull(Highscores::max) ?: return
        runBlocking { StoredHighscores(this@HighscoreLinkService).keep(best) }
    }
}
