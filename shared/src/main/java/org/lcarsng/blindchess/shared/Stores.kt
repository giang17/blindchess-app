package org.lcarsng.blindchess.shared

import android.content.Context
import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.lcarsng.blindchess.core.HighscoreStore
import org.lcarsng.blindchess.core.quiz.Highscores
import org.lcarsng.blindchess.core.quiz.QuizKind
import org.lcarsng.blindchess.core.speech.Language
import java.io.IOException
import java.util.Locale

/** A file that cannot be parsed is replaced by an empty one: else every start of the app would crash. */
private val Context.store by preferencesDataStore(
    "blindchess",
    corruptionHandler = ReplaceFileCorruptionHandler {
        Log.w(TAG, "store unreadable, starting with an empty one", it)
        emptyPreferences()
    },
)

private const val TAG = "BlindChessStore"

/**
 * What is stored. If the file cannot be read right now the flow gives the defaults and ends; the
 * file stays as it is, the next collector reads it again.
 */
private val Context.stored: Flow<Preferences>
    get() = store.data.catch {
        if (it !is IOException) throw it
        Log.w(TAG, "store not read", it)
        emit(emptyPreferences())
    }

/** Changes the store; false if it could not be written (disk full), which must not end a game. */
private suspend fun Context.change(edit: (MutablePreferences) -> Unit): Boolean = try {
    store.edit { edit(it) }
    true
} catch (e: IOException) {
    Log.w(TAG, "store not written", e)
    false
}

/**
 * The highscore of [kind]. The square colour quiz keeps `position_highscore`, the key of the
 * versions before the knight quiz, so its highscore stays.
 */
private fun highscoreKey(kind: QuizKind) = intPreferencesKey("${kind.id}_highscore")
private val LAST_QUIZ = stringPreferencesKey("last_quiz")
private val LISTEN = booleanPreferencesKey("listen")

/**
 * Settings of the quiz.
 *
 * @property listen listen for spoken answers; false: answers by button only
 */
data class Settings(val listen: Boolean = true) {
    /**
     * The language to play in, from the system (user 02.12.2026: no choice in the app): German on
     * a German system, else English.
     */
    fun languageFor(locale: Locale = Locale.getDefault()): Language =
        if (locale.language == "de") Language.GERMAN else Language.ENGLISH
}

class SettingsStore(private val context: Context) {
    val settings: Flow<Settings> = context.stored.map { prefs ->
        Settings(
            listen = prefs[LISTEN] ?: true,
        )
    }

    suspend fun setListen(listen: Boolean) {
        context.change { it[LISTEN] = listen }
    }
}

/**
 * The best score of each quiz, kept on the device and shared with the other device (phone or
 * watch) over [HighscoreLink]: the higher one of each quiz counts on both.
 */
class StoredHighscores(private val context: Context) {
    val all: Flow<Highscores> = context.stored.map(::read)

    suspend fun all(): Highscores = all.first()

    /** The store a session of [kind] compares with and saves to. */
    fun of(kind: QuizKind): HighscoreStore = object : HighscoreStore {
        override suspend fun best(): Int = all()[kind]

        override suspend fun save(score: Int) {
            keep(Highscores.of(kind to score))?.let { HighscoreLink.publish(context, it) }
        }
    }

    /**
     * Keeps the higher score of each quiz, stored or in [highscores]; returns all after that, null
     * if the store could not be written.
     */
    suspend fun keep(highscores: Highscores): Highscores? {
        var kept = Highscores.NONE
        val written = context.change { prefs ->
            kept = read(prefs).max(highscores)
            for (kind in QuizKind.entries) {
                if (kept[kind] > 0) prefs[highscoreKey(kind)] = kept[kind]
            }
        }
        return kept.takeIf { written }
    }

    /**
     * Takes over higher scores from the Data Layer and offers ours to the other device (at the
     * start). After the loss of the store this also brings back our own scores: the Data Layer
     * still holds what this device offered. So without its answer nothing is offered, or an
     * empty store would replace them.
     */
    suspend fun sync() {
        val known = HighscoreLink.best(context) ?: return
        keep(known)?.let { HighscoreLink.publish(context, it) }
    }

    private fun read(prefs: Preferences): Highscores =
        Highscores.of(*QuizKind.entries.map { it to (prefs[highscoreKey(it)] ?: 0) }.toTypedArray())
}

/** The quiz played last on this device: the tile starts it. The square colour quiz before any. */
class LastQuizStore(private val context: Context) {
    val quiz: Flow<QuizKind> = context.stored.map { QuizKind.of(it[LAST_QUIZ]) ?: QuizKind.POSITION }

    suspend fun quiz(): QuizKind = quiz.first()

    suspend fun set(kind: QuizKind) {
        context.change { it[LAST_QUIZ] = kind.id }
    }
}
