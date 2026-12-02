package org.lcarsng.blindchess.shared

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.lcarsng.blindchess.core.HighscoreStore
import org.lcarsng.blindchess.core.quiz.Highscores
import org.lcarsng.blindchess.core.quiz.QuizKind
import org.lcarsng.blindchess.core.speech.Language
import java.util.Locale

private val Context.store by preferencesDataStore("blindchess")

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
    val settings: Flow<Settings> = context.store.data.map { prefs ->
        Settings(
            listen = prefs[LISTEN] ?: true,
        )
    }

    suspend fun setListen(listen: Boolean) {
        context.store.edit { it[LISTEN] = listen }
    }
}

/**
 * The best score of each quiz, kept on the device and shared with the other device (phone or
 * watch) over [HighscoreLink]: the higher one of each quiz counts on both.
 */
class StoredHighscores(private val context: Context) {
    val all: Flow<Highscores> = context.store.data.map(::read)

    suspend fun all(): Highscores = all.first()

    /** The store a session of [kind] compares with and saves to. */
    fun of(kind: QuizKind): HighscoreStore = object : HighscoreStore {
        override suspend fun best(): Int = all()[kind]

        override suspend fun save(score: Int) {
            HighscoreLink.publish(context, keep(Highscores.of(kind to score)))
        }
    }

    /** Keeps the higher score of each quiz, stored or in [highscores]; returns all after that. */
    suspend fun keep(highscores: Highscores): Highscores {
        var kept = Highscores.NONE
        context.store.edit { prefs ->
            kept = read(prefs).max(highscores)
            for (kind in QuizKind.entries) {
                if (kept[kind] > 0) prefs[highscoreKey(kind)] = kept[kind]
            }
        }
        return kept
    }

    /** Takes over higher scores of the other device and offers ours to it (at the start). */
    suspend fun sync() {
        val kept = keep(HighscoreLink.best(context) ?: Highscores.NONE)
        HighscoreLink.publish(context, kept)
    }

    private fun read(prefs: Preferences): Highscores =
        Highscores.of(*QuizKind.entries.map { it to (prefs[highscoreKey(it)] ?: 0) }.toTypedArray())
}

/** The quiz played last on this device: the tile starts it. The square colour quiz before any. */
class LastQuizStore(private val context: Context) {
    val quiz: Flow<QuizKind> = context.store.data.map { QuizKind.of(it[LAST_QUIZ]) ?: QuizKind.POSITION }

    suspend fun quiz(): QuizKind = quiz.first()

    suspend fun set(kind: QuizKind) {
        context.store.edit { it[LAST_QUIZ] = kind.id }
    }
}
