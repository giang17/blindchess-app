package org.lcarsng.blindchess.vosk

import android.content.Context
import android.content.res.AssetManager
import java.io.File

/** Directory name of the German model in the assets of the watch app and in `files/`. */
const val VOSK_MODEL_DE = "vosk-model-small-de-0.15"

/** Where a Vosk model lives. [directory] may block (copying); it is called off the main thread. */
fun interface VoskModel {
    fun directory(): File

    companion object {
        /** A model directory that is already on the device (copied there by adb, for measuring). */
        fun at(directory: File) = VoskModel { directory }

        /**
         * A model shipped in the assets of the app under [name] (the watch app downloads it at
         * build time). Vosk needs real files: the first use copies it to `files/[name]` (about
         * 90 MB), marked complete only at the end, so an interrupted copy starts again. Older
         * models (`files/vosk-model-*`) are removed then.
         */
        fun fromAssets(context: Context, name: String): VoskModel {
            val files = context.applicationContext.filesDir
            val assets = context.applicationContext.assets
            return VoskModel {
                val target = File(files, name)
                if (!File(target, COMPLETE).isFile) {
                    val partial = File(files, "$name.partial")
                    partial.deleteRecursively()
                    copy(assets, name, partial)
                    File(partial, COMPLETE).writeText(name)
                    files.listFiles { f -> f.name.startsWith("vosk-model-") && f.name != partial.name }
                        ?.forEach { it.deleteRecursively() }
                    check(partial.renameTo(target)) { "could not move the Vosk model to $target" }
                }
                target
            }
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
