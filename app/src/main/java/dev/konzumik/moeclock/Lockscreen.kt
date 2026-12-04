package dev.konzumik.moeclock

import android.content.Context
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Lock screen and AOD clock digits, through the optional Magisk module (see README). On Evolution X the lock screen
 * clock font is an overlay of the category below that names a system font family; the module adds two families made
 * from Moe-Counter digits and an overlay for each. Switching needs root: the overlay, SystemUI's own record of the
 * applied overlays, the default clock face (the font only applies to it) and a SystemUI restart, which is when it
 * reads the clock font.
 */
object Lockscreen {
    private const val CATEGORY = "android.theme.customization.lockscreen_clock_font"
    const val PKG_MAIN = "com.android.theme.lockscreen_clock_font.moecounter"
    const val PKG_ALT = "com.android.theme.lockscreen_clock_font.moecounterlewd"
    private const val OVERLAYS = "theme_customization_overlay_packages"
    private const val CLOCK = "lock_screen_custom_clock_face"

    /** Labels of the module's two overlays (they name the digits the module was built from), or null without it. */
    fun module(context: Context): Pair<String, String>? {
        val pm = context.packageManager
        fun label(pkg: String) = runCatching { pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString() }.getOrNull()
        return (label(PKG_MAIN) ?: return null) to (label(PKG_ALT) ?: return null)
    }

    class RootException(message: String) : Exception(message)

    /** Blocking. Magisk asks for root the first time. */
    fun apply(font: LockscreenFont) {
        val marker = "--moe--"
        val current = su("settings get secure $OVERLAYS; echo $marker; settings get secure $CLOCK").split(marker)
        val overlays = parse(current.getOrNull(0))
        val clock = parse(current.getOrNull(1))
        val now = System.currentTimeMillis()
        val script = StringBuilder()
        when (font) {
            LockscreenFont.OFF -> {
                overlays.remove(CATEGORY)
                script.append("cmd overlay disable $PKG_MAIN; cmd overlay disable $PKG_ALT; ")
            }
            else -> {
                val pkg = if (font == LockscreenFont.MAIN) PKG_MAIN else PKG_ALT
                overlays.put(CATEGORY, pkg)
                script.append("cmd overlay enable-exclusive --category $pkg && ")
                if (clock.optString("clockId", "DEFAULT") != "DEFAULT") {
                    clock.put("clockId", "DEFAULT")
                    script.append("settings put secure $CLOCK ${quote(clock)} && ")
                }
            }
        }
        overlays.put("_applied_timestamp", now)
        script.append("settings put secure $OVERLAYS ${quote(overlays)} && kill \$(pidof com.android.systemui)")
        su(script.toString())
    }

    private fun parse(value: String?): JSONObject =
        value?.trim()?.takeIf { it.startsWith("{") }?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()

    private fun quote(json: JSONObject): String {
        val s = json.toString()
        require('\'' !in s) { "unexpected quote in $s" }
        return "'$s'"
    }

    private fun su(script: String): String {
        val process = try {
            ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
        } catch (e: java.io.IOException) {
            throw RootException("no su")
        }
        val out = process.inputStream.bufferedReader().readText()
        if (!process.waitFor(60, TimeUnit.SECONDS)) {
            process.destroy()
            throw RootException("timeout")
        }
        if (process.exitValue() != 0) throw RootException(out.trim().ifEmpty { "exit ${process.exitValue()}" })
        return out
    }
}
