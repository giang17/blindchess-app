package org.lcarsng.blindchess.probe

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.lcarsng.blindchess.core.speech.Heard
import org.lcarsng.blindchess.core.speech.Language
import org.lcarsng.blindchess.core.speech.Vocabulary
import org.lcarsng.blindchess.voice.AndroidListener
import org.lcarsng.blindchess.voice.ElapsedRealtimeClock
import org.lcarsng.blindchess.voice.TtsSpeaker
import org.lcarsng.blindchess.vosk.VOSK_MODEL_DE
import org.lcarsng.blindchess.vosk.VoskListener
import org.lcarsng.blindchess.vosk.VoskModel
import kotlin.time.Duration.Companion.seconds

/**
 * Mode `squares` (phase 5, knight quiz): how well squares like "e5" are recognized. The probe
 * says "Sag e5", the player repeats it, one JSON line `square` per answer with the target and
 * what was heard; nothing is evaluated here.
 *
 * Extras: `engine` vosk (default; grammar of the 64 squares in German, see [germanSquarePhrases])
 * or android (system recognizer, biased with the squares of `Vocabulary.squares`), `letters` for vosk: single (default, the
 * letters "a".."h" as words), spelled ("be", "zeh", "geh" ...), names (Anton, Berta ...) or both
 * (single letters and names),
 * `targets` comma separated (default [DEFAULT_TARGETS]), `timeout` seconds (8), `voskend`.
 * German only.
 */
internal class SquareProbe(
    private val context: Context,
    private val intent: Intent,
    private val scope: CoroutineScope,
    private val emit: (String, JSONObject) -> Unit,
    private val done: () -> Unit,
) {
    fun start() {
        val engine = intent.getStringExtra("engine") ?: "vosk"
        val targets = intent.getStringExtra("targets")?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
            ?: DEFAULT_TARGETS
        val timeout = intent.getIntExtra("timeout", 8).seconds
        val letters = intent.getStringExtra("letters") ?: "single"
        val phrases = germanSquarePhrases(letters)
        emit("squares_setup", JSONObject().put("engine", engine).put("letters", letters).put("targets", JSONArray(targets)).put("phrases", phrases.size))
        val speaker = TtsSpeaker(context, Language.GERMAN, trace = true)
        val vosk = if (engine == "vosk") {
            val end = intent.getFloatExtra("voskend", 0f).takeIf { it > 0f }
            // Extra `model`: a directory in files/ copied there with adb and run-as (the phone has no model
            // in its assets); without it the model of the watch app's assets.
            val source = intent.getStringExtra("model")?.let { VoskModel.at(java.io.File(context.filesDir, it)) }
                ?: VoskModel.fromAssets(context, VOSK_MODEL_DE)
            val model = mapOf(Language.GERMAN to source)
            if (end != null) VoskListener(model, ElapsedRealtimeClock, endSilence = end, trace = true)
            else VoskListener(model, ElapsedRealtimeClock, trace = true)
        } else {
            null
        }
        val android = if (vosk == null) AndroidListener(context, ElapsedRealtimeClock, trace = true) else null
        scope.launch {
            try {
                vosk?.load(Language.GERMAN)
                speaker.prepare()
                for (target in targets) {
                    speaker.speak("Sag $target.")
                    val asked = ElapsedRealtimeClock.nowMillis()
                    val heard = vosk?.listen(phrases, Language.GERMAN, timeout)
                        ?: android!!.listen(Vocabulary.squares(Language.GERMAN), timeout)
                    val line = JSONObject().put("target", target)
                    when (heard) {
                        is Heard.Speech -> line.put("texts", JSONArray(heard.candidates.map { it.text }))
                            .put("answerMs", heard.speechStartMillis?.let { it - asked } ?: JSONObject.NULL)
                        Heard.Silence -> line.put("silence", true)
                        is Heard.Failure -> line.put("failure", heard.message)
                    }
                    emit("square", line)
                    delay(400)   // a pause before the next prompt, nothing waits on it
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emit("squares_error", JSONObject().put("error", e.toString()))
            } finally {
                speaker.close()
                vosk?.close()
                android?.close()
                done()
            }
        }
    }

    companion object {
        /** Every letter with every rank, the letters on the same rank side by side (b/d/e/g). */
        val DEFAULT_TARGETS = listOf(
            "b3", "d3", "e3", "g3", "c5", "e5", "b2", "d7", "g4", "h6", "a8", "f1", "c2", "h8", "a4", "f7",
        )

        /**
         * Words for the files a to h in the model `vosk-model-small-de-0.15` (all in its word list,
         * read from `graph/Gr.fst` 02.12.2026). First run with several spellings ("geh", "hah",
         * "zeh" ...; "ef", "eff", "beh", "deh" are missing): 7 of 16 squares right, most heard as
         * "geh" or "hah".
         */
        private val LETTER_SETS = mapOf(
            "single" to "abcdefgh".map { listOf(it.toString()) },
            "spelled" to listOf(
                listOf("a", "ah"), listOf("be", "bee"), listOf("ce", "zeh", "tse"), listOf("de", "dee"),
                listOf("e", "eh"), listOf("f"), listOf("ge", "geh"), listOf("ha", "hah"),
            ),
            "names" to listOf("anton", "berta", "cäsar", "dora", "emil", "friedrich", "gustav", "heinrich").map { listOf(it) },
            // Both (user 02.12.2026): the letter or its name, e.g. "e fünf" or "Berta drei".
            "both" to "abcdefgh".toList().zip(listOf("anton", "berta", "cäsar", "dora", "emil", "friedrich", "gustav", "heinrich"))
                .map { (letter, name) -> listOf(letter.toString(), name) },
        )
        private val RANKS = listOf("eins", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht")

        fun germanSquarePhrases(letters: String = "single"): List<String> {
            val files = LETTER_SETS[letters] ?: LETTER_SETS.getValue("single")
            return files.flatMap { spellings -> spellings.flatMap { l -> (RANKS + "zwo").map { "$l $it" } } }
        }
    }
}
