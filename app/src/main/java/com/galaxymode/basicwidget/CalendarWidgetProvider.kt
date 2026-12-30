package com.galaxymode.basicwidget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar
import kotlin.math.roundToInt
import kotlin.math.sqrt

class CalendarWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        updateAll(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) updateWidget(context, manager, id)
        scheduleNextMidnightUpdate(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, manager, id, newOptions)
        updateWidget(context, manager, id)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelMidnightUpdate(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PREV_MONTH -> {
                try { CalendarWidgetRenderer.shiftMonth(context, -1) } catch (_: Throwable) {}
                updateAll(context)
            }
            ACTION_NEXT_MONTH -> {
                try { CalendarWidgetRenderer.shiftMonth(context, 1) } catch (_: Throwable) {}
                updateAll(context)
            }
            ACTION_RESET_MONTH -> {
                try { CalendarWidgetRenderer.resetToCurrentMonth(context) } catch (_: Throwable) {}
                updateAll(context)
            }
            ACTION_CALENDAR_MIDNIGHT,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_MY_PACKAGE_REPLACED -> updateAll(context)
        }
    }

    companion object {
        const val ACTION_PREV_MONTH = "com.galaxymode.basicwidget.ACTION_CALENDAR_PREV"
        const val ACTION_NEXT_MONTH = "com.galaxymode.basicwidget.ACTION_CALENDAR_NEXT"
        const val ACTION_RESET_MONTH = "com.galaxymode.basicwidget.ACTION_CALENDAR_RESET"
        const val ACTION_CALENDAR_MIDNIGHT = "com.galaxymode.basicwidget.ACTION_CALENDAR_MIDNIGHT"

        private const val REQUEST_CODE_OPEN_CALENDAR = 4601
        private const val REQUEST_CODE_PREV = 4602
        private const val REQUEST_CODE_NEXT = 4603
        private const val REQUEST_CODE_RESET = 4604
        private const val REQUEST_CODE_MIDNIGHT = 4605

        private const val MAX_CALENDAR_PIXELS = 95_000f
        private const val FALLBACK_CALENDAR_PIXELS = 42_000f

        fun hasActiveWidgets(context: Context): Boolean {
            return try {
                val manager = AppWidgetManager.getInstance(context)
                manager.getAppWidgetIds(
                    ComponentName(context, CalendarWidgetProvider::class.java)
                ).isNotEmpty()
            } catch (_: Throwable) {
                false
            }
        }

        fun buildOpenAppPendingIntent(context: Context): PendingIntent {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                putExtra("open_section", "calendar")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_CALENDAR,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildActionPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, CalendarWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun scheduleNextMidnightUpdate(context: Context) {
            if (!hasActiveWidgets(context)) {
                cancelMidnightUpdate(context)
                return
            }
            val nextMidnightMs = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 4)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pending = buildActionPendingIntent(context, ACTION_CALENDAR_MIDNIGHT, REQUEST_CODE_MIDNIGHT)
            try {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                        if (am.canScheduleExactAlarms()) {
                            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextMidnightMs, pending)
                        } else {
                            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextMidnightMs, pending)
                        }
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> {
                        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextMidnightMs, pending)
                    }
                    else -> {
                        am.setExact(AlarmManager.RTC_WAKEUP, nextMidnightMs, pending)
                    }
                }
            } catch (_: Throwable) {
                try {
                    am.set(AlarmManager.RTC_WAKEUP, nextMidnightMs, pending)
                } catch (_: Throwable) {
                }
            }
        }

        fun cancelMidnightUpdate(context: Context) {
            try {
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.cancel(buildActionPendingIntent(context, ACTION_CALENDAR_MIDNIGHT, REQUEST_CODE_MIDNIGHT))
            } catch (_: Throwable) {
            }
        }

        fun updateAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, CalendarWidgetProvider::class.java))
                if (ids.isEmpty()) {
                    cancelMidnightUpdate(context)
                    return
                }
                for (id in ids) updateWidget(context, manager, id)
                scheduleNextMidnightUpdate(context)
            } catch (_: Throwable) {
            }
        }

        private fun scaleToBudget(w: Int, h: Int, maxPixels: Float): Pair<Int, Int> {
            val pixels = w.toFloat() * h.toFloat()
            if (pixels <= maxPixels) return w to h
            val ratio = sqrt(maxPixels / pixels)
            return (w * ratio).roundToInt().coerceAtLeast(160) to
                (h * ratio).roundToInt().coerceAtLeast(120)
        }

        private fun bindTouchZones(context: Context, views: RemoteViews, cfg: CalendarWidgetConfig) {
            val openPending = buildOpenAppPendingIntent(context)
            views.setOnClickPendingIntent(
                R.id.calendar_prev_hit,
                buildActionPendingIntent(context, ACTION_PREV_MONTH, REQUEST_CODE_PREV)
            )
            views.setOnClickPendingIntent(
                R.id.calendar_next_hit,
                buildActionPendingIntent(context, ACTION_NEXT_MONTH, REQUEST_CODE_NEXT)
            )
            views.setOnClickPendingIntent(
                R.id.calendar_title_hit,
                if (cfg.monthOffset != 0) {
                    buildActionPendingIntent(context, ACTION_RESET_MONTH, REQUEST_CODE_RESET)
                } else {
                    openPending
                }
            )
            views.setOnClickPendingIntent(R.id.calendar_body_hit, openPending)
        }

        private fun pushRenderedBitmap(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            targetW: Int,
            targetH: Int,
            widthDp: Int,
            heightDp: Int,
            cfg: CalendarWidgetConfig
        ): Boolean {
            return try {
                val bitmap = CalendarWidgetRenderer.render(
                    context = context,
                    width = targetW,
                    height = targetH,
                    widthDp = widthDp.toFloat(),
                    heightDp = heightDp.toFloat(),
                    cfg = cfg
                )
                val views = RemoteViews(context.packageName, R.layout.calendar_widget_layout)
                views.setViewVisibility(R.id.calendar_widget_fallback, View.GONE)
                views.setViewVisibility(R.id.calendar_widget_image, View.VISIBLE)
                views.setImageViewBitmap(R.id.calendar_widget_image, bitmap)
                bindTouchZones(context, views, cfg)
                manager.updateAppWidget(id, views)
                true
            } catch (_: Throwable) {
                false
            }
        }

        private fun pushNativeFallback(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            cfg: CalendarWidgetConfig
        ) {
            try {
                val targetCal = CalendarWidgetRenderer.getTargetMonthCalendar(cfg.monthOffset)
                val views = RemoteViews(context.packageName, R.layout.calendar_widget_layout)
                views.setViewVisibility(R.id.calendar_widget_image, View.GONE)
                views.setViewVisibility(R.id.calendar_widget_fallback, View.VISIBLE)
                views.setTextViewText(R.id.calendar_fallback_title, CalendarWidgetRenderer.formatMonthTitle(targetCal))
                views.setTextViewText(R.id.calendar_fallback_sub, "Нажмите, чтобы открыть календарь")
                views.setTextColor(R.id.calendar_fallback_title, cfg.textColor)
                bindTouchZones(context, views, cfg)
                manager.updateAppWidget(id, views)
            } catch (_: Throwable) {
            }
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, id: Int) {
            val options = manager.getAppWidgetOptions(id)
            val density = context.resources.displayMetrics.density
            val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

            val rawW = if (isLandscape) {
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
            } else {
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            }
            val rawH = if (isLandscape) {
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            } else {
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            }
            val fallbackW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
            val fallbackH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)

            val widthDp = when {
                rawW > 0 -> rawW
                fallbackW > 0 -> fallbackW
                else -> 280
            }.coerceAtLeast(150)

            val heightDp = when {
                rawH > 0 -> rawH
                fallbackH > 0 -> fallbackH
                else -> 220
            }.coerceAtLeast(130)

            val baseW = (widthDp * density).roundToInt().coerceAtLeast(220)
            val baseH = (heightDp * density).roundToInt().coerceAtLeast(170)
            val cfg = CalendarWidgetRenderer.loadConfig(context)

            val (w1, h1) = scaleToBudget(baseW, baseH, MAX_CALENDAR_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w1, h1, widthDp, heightDp, cfg)) return

            val (w2, h2) = scaleToBudget(baseW, baseH, FALLBACK_CALENDAR_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w2, h2, widthDp, heightDp, cfg)) return

            pushNativeFallback(context, manager, id, cfg)
        }
    }
}
