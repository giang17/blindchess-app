package org.lcarsng.blindchess.shared

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.lcarsng.blindchess.core.HighscoreStore
import org.lcarsng.blindchess.core.speech.Language
import java.util.Locale

private val Context.store by preferencesDataStore("blindchess")

private val HIGHSCORE = intPreferencesKey("position_highscore")
private val LANGUAGE = stringPreferencesKey("language")
private val LISTEN = booleanPreferencesKey("listen")

/**
 * Settings of the quiz.
 *
 * @property language language of questions and answers; null follows the system
 * @property listen listen for spoken answers; false: answers by button only
 */
data class Settings(val language: Language? = null, val listen: Boolean = true) {
    /** The language to play in: the chosen one, else German on a German system, else English. */
    fun languageFor(locale: Locale = Locale.getDefault()): Language =
        language ?: if (locale.language == "de") Language.GERMAN else Language.ENGLISH
}

class SettingsStore(private val context: Context) {
    val settings: Flow<Settings> = context.store.data.map { prefs ->
        Settings(
            language = Language.entries.firstOrNull { it.tag == prefs[LANGUAGE] },
            listen = prefs[LISTEN] ?: true,
        )
    }

    suspend fun setLanguage(language: Language?) {
        context.store.edit { if (language == null) it.remove(LANGUAGE) else it[LANGUAGE] = language.tag }
    }

    suspend fun setListen(listen: Boolean) {
        context.store.edit { it[LISTEN] = listen }
    }
}

/**
 * The best score of the position quiz, kept on the device and shared with the other device
 * (phone or watch) over [HighscoreLink]: the higher one counts on both.
 */
class StoredHighscores(private val context: Context) : HighscoreStore {
    val best: Flow<Int> = context.store.data.map { it[HIGHSCORE] ?: 0 }

    override suspend fun best(): Int = best.first()

    override suspend fun save(score: Int) {
        HighscoreLink.publish(context, keep(score))
    }

    /** Keeps the higher of the stored best and [score]; returns the best after that. */
    suspend fun keep(score: Int): Int {
        var kept = 0
        context.store.edit {
            kept = maxOf(it[HIGHSCORE] ?: 0, score)
            it[HIGHSCORE] = kept
        }
        return kept
    }

    /** Takes over a higher score of the other device and offers ours to it (at the start). */
    suspend fun sync() {
        val kept = keep(HighscoreLink.best(context) ?: 0)
        HighscoreLink.publish(context, kept)
    }
}
