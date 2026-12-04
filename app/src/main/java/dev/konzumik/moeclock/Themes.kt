package dev.konzumik.moeclock

import android.content.Context
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Digit themes of Moe-Counter (github.com/journey-ad/Moe-Counter). Its MIT license excludes the themes: the
 * pictures belong to their authors, so none ship with the app. A theme is downloaded from the Moe-Counter repository
 * the first time it is shown, ten small files, and kept in filesDir/themes/<name>/.
 */
object Themes {
    const val DEFAULT_MAIN = "original-new"
    const val DEFAULT_ALT = "booru-lewd"

    private const val RAW = "https://raw.githubusercontent.com/journey-ad/Moe-Counter/master/assets/theme"

    /**
     * Theme → file extension, from the Moe-Counter repository tree (December 2026). Left out: gelbooru-h and
     * moebooru-h, the same characters undressed.
     */
    private val EXT: Map<String, String> = linkedMapOf(
        "original-new" to "gif", "booru-lewd" to "gif", "original-old" to "gif", "rule34" to "gif",
        "gelbooru" to "gif", "moebooru" to "gif", "green" to "gif", "asoul" to "gif", "cat-girls-yay" to "gif",
        "yuki-catboy" to "png", "miku" to "png", "yousa-ling" to "gif", "love-and-deepspace" to "png",
        "kasuterura-1" to "gif", "kasuterura-2" to "gif", "kasuterura-3" to "gif", "kasuterura-4" to "gif",
        "kyun" to "gif", "shimmie2" to "gif", "ai-1" to "png", "eva" to "png", "bully" to "png",
        "shimeji" to "png", "booru-ffsr" to "gif", "booru-helltaker" to "gif", "booru-huggboo" to "gif",
        "booru-jaypee" to "gif", "booru-koe" to "gif", "booru-lisu" to "gif", "booru-mjg" to "gif",
        "booru-mof" to "gif", "booru-nandroid" to "gif", "booru-qualityhentais" to "gif",
        "booru-r6gdrawfriends" to "gif", "booru-rfck" to "gif", "booru-smtg" to "gif", "booru-snyde" to "gif",
        "booru-the-collection" to "gif", "booru-touhoulat" to "gif", "booru-townofgravityfalls" to "gif",
        "booru-twifanartsfw" to "gif", "booru-ve" to "gif", "booru-vivi" to "gif", "booru-vp" to "gif",
        "booru-yuyuyui" to "gif", "capoo-1" to "png", "capoo-2" to "png", "food" to "gif", "minecraft" to "gif",
        "e621" to "gif", "3d-num" to "gif", "morden-num" to "gif", "normal-1" to "gif", "normal-2" to "gif",
        "nixietube-1" to "gif", "nixietube-2" to "gif", "sketch-1" to "png", "sketch-2" to "png",
    )

    /** Named after adult sites; the pictures are suggestive at most, but the badge says what the name implies. */
    private val ADULT = setOf("booru-lewd", "rule34", "booru-qualityhentais")

    val all: List<String> = EXT.keys.toList()

    fun exists(name: String) = name in EXT
    fun isAdult(name: String) = name in ADULT

    private fun dir(context: Context, name: String) = File(context.filesDir, "themes/$name")

    fun file(context: Context, name: String, digit: Int) = File(dir(context, name), "$digit.${EXT.getValue(name)}")

    fun isReady(context: Context, name: String) = File(dir(context, name), ".complete").exists()

    private val locks = ConcurrentHashMap<String, Any>()

    /**
     * Blocking: downloads the ten digits into a temporary folder and moves it into place, so a half-finished
     * download never looks like a theme. Safe to call from several threads at once.
     */
    fun download(context: Context, name: String): Boolean {
        val ext = EXT[name] ?: return false
        synchronized(locks.getOrPut(name) { Any() }) {
            if (isReady(context, name)) return true
            val tmp = File(context.filesDir, "themes/.$name.part")
            tmp.deleteRecursively()
            tmp.mkdirs()
            return try {
                for (d in 0..9) fetch("$RAW/$name/$d.$ext", File(tmp, "$d.$ext"))
                File(tmp, ".complete").createNewFile()
                val target = dir(context, name)
                target.deleteRecursively()
                tmp.renameTo(target)
            } catch (e: IOException) {
                tmp.deleteRecursively()
                false
            }
        }
    }

    private fun fetch(url: String, to: File) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode} for $url")
            c.inputStream.use { input -> to.outputStream().use { input.copyTo(it) } }
        } finally {
            c.disconnect()
        }
    }
}
