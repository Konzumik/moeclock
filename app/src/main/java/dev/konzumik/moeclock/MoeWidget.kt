package dev.konzumik.moeclock

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar

/**
 * Clock widget. Launchers ignore app fonts in widgets, so the time is pictures: one ImageView per digit, or a
 * ViewFlipper of frames for animated themes (the only animation widgets allow). Redrawn at the start of every
 * minute by a non-waking RTC alarm: while the phone sleeps it waits and fires when the screen comes on.
 */
class MoeWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refreshAll(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        refreshAll(context)

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(tick(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_SWITCH -> {
                Settings.toggle(context)
                refreshAll(context)
            }
            ACTION_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_LOCALE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> refreshAll(context)
            else -> super.onReceive(context, intent)
        }
    }

    companion object {
        const val ACTION_SWITCH = "dev.konzumik.moeclock.TOGGLE" // same action as 0.1, adb scripts keep working
        const val ACTION_TICK = "dev.konzumik.moeclock.TICK"

        private val SLOTS = intArrayOf(R.id.d0, R.id.d1, R.id.d2, R.id.d3)

        fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, MoeWidget::class.java))

        fun refreshAll(context: Context) {
            val ids = ids(context)
            if (ids.isEmpty()) return
            val settings = Settings.load(context)
            val theme = Digits.load(context, settings.active)
            val views = if (theme != null) clock(context, settings, theme, now(context)) else {
                DownloadJob.schedule(context)
                placeholder(context, settings)
            }
            AppWidgetManager.getInstance(context).updateAppWidget(ids, views)
            schedule(context)
        }

        private fun now(context: Context): String =
            DateFormat.format(if (DateFormat.is24HourFormat(context)) "HHmm" else "hhmm", System.currentTimeMillis())
                .toString()

        private fun tick(context: Context) = PendingIntent.getBroadcast(
            context, 1, Intent(context, MoeWidget::class.java).setAction(ACTION_TICK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        private fun schedule(context: Context) {
            val next = Calendar.getInstance().apply {
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); add(Calendar.MINUTE, 1)
            }.timeInMillis
            val alarms = context.getSystemService(AlarmManager::class.java)
            // before Android 12 exact alarms need no permission
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) alarms.setExact(AlarmManager.RTC, next, tick(context))
            else alarms.setWindow(AlarmManager.RTC, next, 5_000, tick(context))
        }

        /** The clock. Also used for the widget picker's preview (Android 15+), with [time] fixed. */
        fun clock(context: Context, s: Settings, theme: Digits.Theme, time: String, preview: Boolean = false): RemoteViews {
            val animated = theme.animated && !preview
            val frames = Digits.forWidget(theme, time)
            val views = RemoteViews(context.packageName, if (animated) R.layout.moe_widget else R.layout.moe_widget_static)
            frames.positions.forEachIndexed { i, digit ->
                if (!animated) views.setImageViewBitmap(SLOTS[i], digit[0].bitmap)
                else {
                    views.removeAllViews(SLOTS[i])
                    // a frame of N×100 ms is repeated N times; RemoteViews sends a repeated Bitmap only once
                    for (frame in digit) {
                        val child = RemoteViews(context.packageName, R.layout.moe_frame)
                        child.setImageViewBitmap(R.id.frame, frame.bitmap)
                        repeat(maxOf(1, frame.ms / Digits.STEP_MS)) { views.addView(SLOTS[i], child) }
                    }
                }
            }
            views.setImageViewBitmap(R.id.colon, frames.colon)
            views.setContentDescription(R.id.digits, spoken(time))
            style(context, views, s)
            if (!preview) views.setOnClickPendingIntent(android.R.id.background, tapIntent(context, s.tap))
            return views
        }

        /** Before the digits are downloaded: the time in the system font and a hint; a tap opens the app. */
        private fun placeholder(context: Context, s: Settings): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.moe_widget_empty)
            style(context, views, s)
            views.setOnClickPendingIntent(android.R.id.background, tapIntent(context, TapAction.APP))
            return views
        }

        private fun style(context: Context, views: RemoteViews, s: Settings) {
            val card = s.background == WidgetBackground.CARD
            views.setViewVisibility(R.id.date_wall, if (s.showDate && !card) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.date_card, if (s.showDate && card) View.VISIBLE else View.GONE)
            if (card) {
                views.setInt(android.R.id.background, "setBackgroundResource", R.drawable.widget_card)
                val pad = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 12f, context.resources.displayMetrics).toInt()
                views.setViewPadding(android.R.id.background, pad, pad, pad, pad)
            } else {
                views.setInt(android.R.id.background, "setBackgroundResource", 0)
                views.setViewPadding(android.R.id.background, 0, 0, 0, 0)
            }
        }

        private fun spoken(time: String) = "${time.substring(0, 2).trimStart('0').ifEmpty { "0" }}:${time.substring(2)}"

        private fun tapIntent(context: Context, tap: TapAction): PendingIntent? = when (tap) {
            TapAction.SWITCH -> PendingIntent.getBroadcast(
                context, 0, Intent(context, MoeWidget::class.java).setAction(ACTION_SWITCH),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            TapAction.ALARMS -> PendingIntent.getActivity(
                context, 2, Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            TapAction.APP -> PendingIntent.getActivity(
                context, 3, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            TapAction.NOTHING -> null
        }

        /**
         * Android 15+: show the real digits in the widget picker instead of the generic preview layout. The system
         * rate-limits this call, so it runs only when the main theme changes or finishes downloading.
         */
        fun updatePickerPreview(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
            val s = Settings.load(context)
            val theme = Digits.load(context, s.main, animate = false) ?: return
            runCatching {
                AppWidgetManager.getInstance(context).setWidgetPreview(
                    ComponentName(context, MoeWidget::class.java),
                    AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                    clock(context, s.copy(useAlt = false), theme, "1234", preview = true),
                )
            }
        }
    }
}
