package dev.konzumik.moeclock

import android.content.Context

/** What a tap on the widget does. */
enum class TapAction { SWITCH, ALARMS, APP, NOTHING }

/** Widget background: none (digits over the wallpaper) or a card in the system's dynamic colours. */
enum class WidgetBackground { NONE, CARD }

/** Which digits the lock screen clock uses (the overlays of the Magisk module), as last applied from the app. */
enum class LockscreenFont { MAIN, ALT, OFF }

/**
 * All settings, one immutable snapshot. Two theme slots: [main] and [alt]; a tap on the widget switches between
 * them ([useAlt]). Stored in SharedPreferences, so they survive reboots and app updates.
 */
data class Settings(
    val main: String = Themes.DEFAULT_MAIN,
    val alt: String = Themes.DEFAULT_ALT,
    val useAlt: Boolean = false,
    val tap: TapAction = TapAction.SWITCH,
    val showDate: Boolean = true,
    val background: WidgetBackground = WidgetBackground.NONE,
    val lockscreen: LockscreenFont? = null,
) {
    val active: String get() = if (useAlt) alt else main

    fun save(context: Context) {
        prefs(context).edit()
            .putString(K_MAIN, main)
            .putString(K_ALT, alt)
            .putBoolean(K_USE_ALT, useAlt)
            .putString(K_TAP, tap.name)
            .putBoolean(K_DATE, showDate)
            .putString(K_BACKGROUND, background.name)
            .putString(K_LOCKSCREEN, lockscreen?.name)
            .apply()
    }

    companion object {
        private const val FILE = "moe"
        private const val K_MAIN = "main"
        private const val K_ALT = "alt"
        private const val K_USE_ALT = "lewd" // 0.1 had one switch, "lewd"; it is now "the alt slot is on"
        private const val K_TAP = "tap"
        private const val K_DATE = "date"
        private const val K_BACKGROUND = "background"
        private const val K_LOCKSCREEN = "lockscreen"

        private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

        fun load(context: Context): Settings {
            val p = prefs(context)
            val d = Settings()
            return Settings(
                main = p.getString(K_MAIN, null)?.takeIf(Themes::exists) ?: d.main,
                alt = p.getString(K_ALT, null)?.takeIf(Themes::exists) ?: d.alt,
                useAlt = p.getBoolean(K_USE_ALT, d.useAlt),
                tap = enumOr(p.getString(K_TAP, null), d.tap),
                showDate = p.getBoolean(K_DATE, d.showDate),
                background = enumOr(p.getString(K_BACKGROUND, null), d.background),
                lockscreen = p.getString(K_LOCKSCREEN, null)?.let { v -> LockscreenFont.entries.find { it.name == v } },
            )
        }

        /** The widget's tap: flip the slot. Synchronous commit: the widget redraws right after. */
        fun toggle(context: Context) {
            val p = prefs(context)
            p.edit().putBoolean(K_USE_ALT, !p.getBoolean(K_USE_ALT, false)).commit()
        }

        private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
            enumValues<E>().find { it.name == name } ?: fallback
    }
}
