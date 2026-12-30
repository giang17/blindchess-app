package org.lcarsng.blindchess.vosk

import android.content.Context
import android.content.res.AssetManager
import java.io.File

/** Directory name of the German model in the assets of the watch app and in `no_backup/`. */
const val VOSK_MODEL_DE = "vosk-model-small-de-0.15"

/** Where a Vosk model lives. [directory] may block (copying); it is called off the main thread. */
fun interface VoskModel {
    fun directory(): File

    companion object {
        /** A model directory that is already on the device (copied there by adb, for measuring). */
        fun at(directory: File) = VoskModel { directory }

        /**
         * A model shipped in the assets of the app under [name] (the watch app downloads it at
         * build time). Vosk needs real files: the first use copies it to `no_backup/[name]` (about
         * 90 MB), marked complete only at the end, so an interrupted copy starts again. Older
         * models (`vosk-model-*`) are removed then.
         *
         * Not in `files/`: Android backs that up, and an app with more than 25 MB there gets no
         * backup at all, so the highscores and settings were left out too. A complete model that
         * an earlier version of the app copied to `files/` is moved.
         */
        fun fromAssets(context: Context, name: String): VoskModel {
            val app = context.applicationContext
            val files = app.filesDir
            val noBackup = app.noBackupFilesDir
            val assets = app.assets
            return VoskModel {
                val target = File(noBackup, name)
                if (!isComplete(target)) {
                    target.deleteRecursively()
                    val earlier = File(files, name)
                    if (!isComplete(earlier) || !earlier.renameTo(target)) {
                        val partial = File(noBackup, "$name.partial")
                        partial.deleteRecursively()
                        copy(assets, name, partial)
                        File(partial, COMPLETE).writeText(name)
                        check(partial.renameTo(target)) { "could not move the Vosk model to $target" }
                    }
                    removeModels(files)
                    removeModels(noBackup, except = target)
                }
                target
            }
        }

        private fun isComplete(model: File) = File(model, COMPLETE).isFile

        private fun removeModels(directory: File, except: File? = null) {
            directory.listFiles { f -> f.name.startsWith("vosk-model-") && f != except }?.forEach { it.deleteRecursively() }
        }

        private const val COMPLETE = ".complete"

        private fun copy(assets: AssetManager, path: String, to: File) {
            val children = assets.list(path).orEmpty()
            if (children.isEmpty()) {
                to.parentFile?.mkdirs()
                assets.open(path).use { input -> to.outputStream().use { input.copyTo(it) } }
            } else {
                to.mkdirs()
                children.forEach { copy(assets, "$path/$it", File(to, it)) }
            }
        }
    }
}
