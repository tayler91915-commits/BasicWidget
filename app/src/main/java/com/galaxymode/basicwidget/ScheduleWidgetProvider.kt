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
import android.widget.RemoteViews
import java.util.Calendar
import kotlin.math.roundToInt
import kotlin.math.sqrt

class ScheduleWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        updateAll(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) updateWidget(context, manager, id)
        scheduleNextUpdate(context)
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
        cancelScheduledUpdate(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_DAY_TICK,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_MY_PACKAGE_REPLACED -> updateAll(context)
        }
    }

    companion object {
        const val ACTION_DAY_TICK = "com.galaxymode.basicwidget.ACTION_SCHEDULE_DAY_TICK"
        private const val REQUEST_CODE_OPEN_SCHEDULE = 4204
        private const val REQUEST_CODE_SCHEDULE_ALARM = 4205
        private const val MAX_SCHEDULE_PIXELS = 95_000f       // ~380 КБ — безопасно для Binder и One UI
        private const val FALLBACK_SCHEDULE_PIXELS = 42_000f  // ~168 КБ — резервный рендер

        fun hasActiveWidgets(context: Context): Boolean {
            return try {
                val manager = AppWidgetManager.getInstance(context)
                manager.getAppWidgetIds(
                    ComponentName(context, ScheduleWidgetProvider::class.java)
                ).isNotEmpty()
            } catch (_: Throwable) {
                false
            }
        }

        fun buildOpenAppPendingIntent(context: Context): PendingIntent {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                putExtra("open_section", "schedule")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_SCHEDULE,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildAlarmPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, ScheduleWidgetProvider::class.java).apply {
                action = ACTION_DAY_TICK
            }
            return PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_SCHEDULE_ALARM,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun scheduleNextUpdate(context: Context) {
            if (!hasActiveWidgets(context)) {
                cancelScheduledUpdate(context)
                return
            }
            val now = Calendar.getInstance()
            val nowMs = now.timeInMillis

            val nextMidnightMs = Calendar.getInstance().apply {
                timeInMillis = nowMs
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 2)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val cfg = ScheduleWidgetRenderer.loadConfig(context)
            val nextTransitionMs = ScheduleWidgetRenderer.getNextHighlightTransitionMs(cfg, now)
            val triggerAtMs = if (nextTransitionMs != null && nextTransitionMs > nowMs && nextTransitionMs < nextMidnightMs) {
                nextTransitionMs
            } else {
                nextMidnightMs
            }.coerceAtLeast(nowMs + 2_000L)

            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pending = buildAlarmPendingIntent(context)
            try {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                        if (am.canScheduleExactAlarms()) {
                            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
                        } else {
                            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
                        }
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> {
                        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
                    }
                    else -> {
                        am.setExact(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
                    }
                }
            } catch (_: Throwable) {
                try {
                    am.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
                } catch (_: Throwable) {
                }
            }
        }

        fun cancelScheduledUpdate(context: Context) {
            try {
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.cancel(buildAlarmPendingIntent(context))
            } catch (_: Throwable) {
            }
        }

        fun updateAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, ScheduleWidgetProvider::class.java))
                if (ids.isEmpty()) {
                    cancelScheduledUpdate(context)
                    return
                }
                for (id in ids) updateWidget(context, manager, id)
                scheduleNextUpdate(context)
            } catch (_: Throwable) {
            }
        }

        private fun scaleToBudget(w: Int, h: Int, maxPixels: Float): Pair<Int, Int> {
            val pixels = w.toFloat() * h.toFloat()
            if (pixels <= maxPixels) return w to h
            val ratio = sqrt(maxPixels / pixels)
            return (w * ratio).roundToInt().coerceAtLeast(160) to
                (h * ratio).roundToInt().coerceAtLeast(100)
        }

        private fun pushRenderedBitmap(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            targetW: Int,
            targetH: Int,
            widthDp: Int,
            density: Float,
            cfg: ScheduleWidgetConfig,
            dayIndex: Int
        ): Boolean {
            return try {
                val radiusScale = targetW.toFloat() / (widthDp * density).coerceAtLeast(1f)
                val bitmap = ScheduleWidgetRenderer.render(
                    context = context,
                    width = targetW,
                    height = targetH,
                    cfg = cfg,
                    radiusScale = radiusScale,
                    dayIndex = dayIndex
                )
                val views = RemoteViews(context.packageName, R.layout.schedule_widget_layout)
                views.setImageViewBitmap(R.id.schedule_widget_image, bitmap)
                views.setOnClickPendingIntent(R.id.schedule_widget_image, buildOpenAppPendingIntent(context))
                manager.updateAppWidget(id, views)
                true
            } catch (_: Throwable) {
                false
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
            }.coerceAtLeast(120)

            val heightDp = when {
                rawH > 0 -> rawH
                fallbackH > 0 -> fallbackH
                else -> 200
            }.coerceAtLeast(90)

            val baseW = (widthDp * density).roundToInt().coerceAtLeast(200)
            val baseH = (heightDp * density).roundToInt().coerceAtLeast(140)
            val cfg = ScheduleWidgetRenderer.loadConfig(context)
            val todayIndex = ScheduleWidgetRenderer.getCurrentDayIndex()

            val (w1, h1) = scaleToBudget(baseW, baseH, MAX_SCHEDULE_PIXELS)
            val ok = pushRenderedBitmap(context, manager, id, w1, h1, widthDp, density, cfg, todayIndex)
            if (!ok) {
                val (w2, h2) = scaleToBudget(baseW, baseH, FALLBACK_SCHEDULE_PIXELS)
                pushRenderedBitmap(context, manager, id, w2, h2, widthDp, density, cfg, todayIndex)
            }
        }
    }
}
